package io.github.ericfl1998.hyperbrief.hook

import android.database.Cursor
import io.github.ericfl1998.hyperbrief.data.source.HealthCursorFields
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * vivo 健康（com.vivo.health）真实数据适配：
 * - MainOverviewDTO：今日步数、目标步数、活动热量与睡眠概览
 * - SleepDailyData：睡眠时长、深睡/浅睡/REM/清醒分期与评分
 */
internal object VivoHealthDataHook {
    fun hook(classLoader: ClassLoader) {
        hookOverview(classLoader)
        hookSleepDaily(classLoader)
        hookWorkoutModels(classLoader)
        hookActivityCursor(
            classLoader,
            "com.vivo.health.widget.dailyActivity.logic.fetcher.DailyActDataMMKVProvider",
            listOf("b")
        ) { cursor -> HealthCursorFields.fromVivoDaily(cursorRow(cursor)) }
        hookActivityCursor(
            classLoader,
            "com.vivo.health.widget.dailyActivity.logic.DailyActDataProvider",
            listOf("b")
        ) { cursor -> HealthCursorFields.fromVivoDaily(cursorRow(cursor)) }
        hookActivityCursor(
            classLoader,
            "com.vivo.health.widget.sleep.logic.HealthWidgetProvider",
            listOf("e", "f", "h")
        ) { cursor -> HealthCursorFields.fromVivoSleep(cursorRow(cursor)) }
        Lx.log("[HyperBrief-Hook] vivo Health data models hooked")
    }

    private fun hookWorkoutModels(classLoader: ClassLoader) {
        WorkoutHookSupport.hookModelCandidates(
            classLoader,
            HealthProvider.VIVO,
            listOf(
                "com.vivo.health.physical.business.sport.model.SportRecordData",
                "com.vivo.health.physical.business.sport.model.SportData",
                "com.vivo.health.physical.business.sport.model.SportDetailData",
                "com.vivo.health.physical.business.sport.model.SportRecordBean",
                "com.vivo.health.physical.business.exercise.model.ExerciseData",
                "com.vivo.health.physical.business.exercise.model.ExerciseRecordData",
                "com.vivo.health.physical.business.sport.data.SportRecordData",
                "com.vivo.health.main.api.model.SportDTO"
            )
        )
    }

    private fun hookActivityCursor(
        classLoader: ClassLoader,
        className: String,
        methods: List<String>,
        extract: (Cursor) -> List<String>
    ) {
        val clazz = Lx.findClass(className, classLoader) ?: return
        methods.forEach { method ->
            try {
                Lx.hookAfterAllMethods(clazz, method) { _, result ->
                    val cursor = result as? Cursor ?: return@hookAfterAllMethods
                    runCatching {
                        val fields = extract(cursor)
                        if (fields.isNotEmpty()) {
                            HealthWidgetBridge.push(fields, HealthProvider.VIVO.key)
                        }
                    }.onFailure { Lx.log("[HyperBrief-Hook] vivo cursor $method failed: ${it.message}") }
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun cursorRow(cursor: Cursor): Map<String, String> {
        if (!runCatching { cursor.moveToFirst() }.getOrDefault(false)) return emptyMap()
        val result = mutableMapOf<String, String>()
        for (i in 0 until cursor.columnCount) {
            val name = runCatching { cursor.getColumnName(i) }.getOrNull() ?: continue
            val value = runCatching { cursor.getString(i) }.getOrNull() ?: continue
            if (value.isNotBlank()) result[name] = value
        }
        return result
    }

    private fun hookOverview(classLoader: ClassLoader) {
        val clazz = Lx.findClass("com.vivo.health.main.api.model.MainOverviewDTO", classLoader) ?: return
        listOf("setStep", "setTargetStep", "setTotalCal", "setTotalMile", "setSleep").forEach { method ->
            try {
                Lx.hookAfterAllMethods(clazz, method) { chain, _ ->
                    runCatching { publishOverview(chain.thisObject) }
                        .onFailure { Lx.log("[HyperBrief-Hook] vivo overview $method failed: ${it.message}") }
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun hookSleepDaily(classLoader: ClassLoader) {
        val clazz = Lx.findClass("com.vivo.health.physical.business.sleep.model.SleepDailyData", classLoader) ?: return
        Lx.hookAfterAllConstructors(clazz) { chain, _ ->
            runCatching { publishSleepDaily(chain.thisObject) }
                .onFailure { Lx.log("[HyperBrief-Hook] vivo SleepDailyData failed: ${it.message}") }
        }
    }

    private fun publishOverview(model: Any) {
        val step = int(model, "getStep")
        val target = int(model, "getTargetStep")
        val calorie = float(model, "getTotalCal")?.let { it.takeIf { v -> v.isFinite() && v >= 0f }?.roundToInt() }
        val sleepBean = runCatching { Lx.callMethod(model, "getSleep") }.getOrNull()
        val sleepScore = sleepBean?.let { int(it, "getScore") }
        val sleepTimeRaw = sleepBean?.let { long(it, "getTime") } ?: 0L
        val sleepMinutes = normalizeMinutes(sleepTimeRaw)
        val fields = mutableListOf<String>()
        if (step != null && step >= 0) fields += "da_widget_steps=${step}"
        if (target != null && target > 0) fields += "da_widget_steps_target=${target}"
        if (calorie != null && calorie > 0) fields += "da_widget_calorie=$calorie"
        if (sleepMinutes > 0) {
            fields += "sleep_widget_hour_value=${sleepMinutes / 60}"
            fields += "sleep_widget_min_value=${sleepMinutes % 60}"
        }
        if (sleepScore != null && sleepScore in 1..100) fields += "sleep_widget_score=$sleepScore"
        if (fields.isNotEmpty()) HealthWidgetBridge.push(fields, HealthProvider.VIVO.key)
    }

    private fun publishSleepDaily(model: Any) {
        val totalRaw = long(model, "getTotalDuration") ?: return
        val total = normalizeMinutes(totalRaw)
        if (total <= 0) return
        val dateText = runCatching { Lx.callMethod(model, "getDate") as? String }.getOrNull().orEmpty()
        val timestamp = long(model, "getTimestamp") ?: 0L
        val exitTime = long(model, "getExitTime") ?: 0L
        val today = LocalDate.now()
        val dateToday = when {
            dateText.isNotBlank() -> dateText.contains(today.toString()) ||
                dateText.replace("-", "").contains(today.toString().replace("-", ""))
            timestamp > 0 -> epochDate(timestamp) == today
            exitTime > 0 -> epochDate(exitTime) == today
            else -> true
        }
        if (!dateToday) return
        val deep = normalizeMinutes(long(model, "getDeepSleepDuration") ?: 0L)
        val light = normalizeMinutes(long(model, "getLightSleepDuration") ?: 0L)
        val rem = normalizeMinutes(long(model, "getRapidEyeMovementDuration") ?: 0L)
        val awake = normalizeMinutes(long(model, "getAwakeDuration") ?: 0L)
        val fields = mutableListOf(
            "sleep_widget_hour_value=${total / 60}",
            "sleep_widget_min_value=${total % 60}",
        )
        if (deep + light + rem > 0 && deep + light + rem <= total + 10) {
            fields += listOf(
                "sleep_widget_deep_minutes=$deep",
                "sleep_widget_light_minutes=$light",
                "sleep_widget_rem_minutes=$rem",
                "sleep_widget_awake_minutes=$awake",
            )
        }
        val score = (int(model, "getScore") ?: int(model, "getFullDayScore"))?.takeIf { it in 1..100 }
        if (score != null) fields += "sleep_widget_score=$score"
        HealthWidgetBridge.push(fields, HealthProvider.VIVO.key)
    }

    private fun normalizeMinutes(value: Long): Int {
        if (value <= 0) return 0
        return when {
            value >= 3_600_000L -> (value / 60_000L).toInt()
            value >= 3_600L -> (value / 60L).toInt()
            value <= 1_440L -> value.toInt()
            else -> (value / 60L).toInt()
        }
    }

    private fun epochDate(millis: Long): LocalDate {
        val normalized = if (millis < 100_000_000_000L) millis * 1000 else millis
        return Instant.ofEpochMilli(normalized).atZone(ZoneId.systemDefault()).toLocalDate()
    }

    private fun int(model: Any, method: String): Int? =
        runCatching { (Lx.callMethod(model, method) as? Number)?.toInt() }.getOrNull()

    private fun long(model: Any, method: String): Long? =
        runCatching { (Lx.callMethod(model, method) as? Number)?.toLong() }.getOrNull()

    private fun float(model: Any, method: String): Float? =
        runCatching { (Lx.callMethod(model, method) as? Number)?.toFloat() }.getOrNull()
}
