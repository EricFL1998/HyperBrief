package io.github.ericfl1998.hyperbrief.hook

import android.database.Cursor
import io.github.ericfl1998.hyperbrief.data.source.HealthCursorFields
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * OPPO / 一加健康（com.heytap.health）真实数据适配：
 * - DayStepData：当天步数
 * - StepStatData：步数统计
 * - SleepDataStat：最近一夜睡眠时长、分期与评分
 */
internal object OppoHealthDataHook {
    fun hook(classLoader: ClassLoader) {
        hookDaySteps(classLoader)
        hookStepStats(classLoader)
        hookSleep(classLoader)
        hookSportProvider(classLoader)
        hookWorkoutModels(classLoader)
        Lx.log("[HyperBrief-Hook] OPPO Health data models hooked")
    }

    private fun hookWorkoutModels(classLoader: ClassLoader) {
        WorkoutHookSupport.hookModelCandidates(
            classLoader,
            HealthProvider.OPPO,
            listOf(
                "com.heytap.databaseengine.model.SportData",
                "com.heytap.databaseengine.model.SportDataStat",
                "com.heytap.databaseengine.model.SportRecord",
                "com.heytap.databaseengine.model.ExerciseData",
                "com.heytap.health.sport.model.SportData",
                "com.heytap.health.sport.model.SportRecordData",
                "com.heytap.health.sport.model.ExerciseData"
            )
        )
    }

    private fun hookSportProvider(classLoader: ClassLoader) {
        val clazz = Lx.findClass("com.heytap.health.core.provider.SportHealthProvider", classLoader) ?: return
        try {
            Lx.hookAfterAllMethods(clazz, "query") { chain, result ->
                val cursor = result as? Cursor ?: return@hookAfterAllMethods
                val uri = chain.args.firstOrNull()?.toString().orEmpty()
                runCatching {
                    val values = cursorRow(cursor)
                    if (values.isEmpty()) return@runCatching
                    val lowered = uri.lowercase()
                    val workout = if (!lowered.contains("sleep") && (isWorkoutUri(lowered) || looksLikeWorkout(values))) {
                        HealthCursorFields.workoutFromValues(values, HealthProvider.OPPO)
                    } else null
                    if (workout != null) {
                        HealthWidgetBridge.pushWorkout(workout, HealthProvider.OPPO.key)
                        return@runCatching
                    }
                    val fields = if (lowered.contains("sleep") || lowered.contains("sleepgrad")) {
                        HealthCursorFields.fromOppoSleep(values)
                    } else {
                        HealthCursorFields.fromOppoActivity(values)
                    }
                    if (fields.isNotEmpty()) HealthWidgetBridge.push(fields, HealthProvider.OPPO.key)
                }.onFailure { Lx.log("[HyperBrief-Hook] OPPO provider query failed: ${it.message}") }
            }
            Lx.log("[HyperBrief-Hook] OPPO SportHealthProvider query hooked")
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] OPPO SportHealthProvider query unavailable: ${t.message}")
        }
    }

    private fun isWorkoutUri(uri: String): Boolean {
        if (uri.contains("step") || uri.contains("sleep")) return false
        return listOf(
            "exercise", "workout", "sport_record", "sportrecord", "sport_history",
            "sporthistory", "running", "walking", "riding", "cycling", "swimming", "training"
        ).any { uri.contains(it) }
    }

    private fun looksLikeWorkout(values: Map<String, String>): Boolean {
        val keys = values.keys.map { it.lowercase() }.toSet()
        val hasStart = keys.any {
            it in setOf(
                "start_time", "starttime", "start_timestamp", "starttimestamp",
                "begin_time", "begintime", "sport_start_time", "exercise_start_time"
            )
        }
        val hasDuration = keys.any {
            it in setOf(
                "duration", "end_time", "endtime", "sport_duration", "exercise_duration",
                "total_duration", "totalduration"
            )
        }
        return hasStart && hasDuration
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

    private fun hookDaySteps(classLoader: ClassLoader) {
        val clazz = Lx.findClass("com.heytap.health.sport.model.DayStepData", classLoader) ?: return
        Lx.hookAfterAllConstructors(clazz) { chain, _ ->
            runCatching { publishSteps(chain.thisObject) }
                .onFailure { Lx.log("[HyperBrief-Hook] OPPO DayStepData failed: ${it.message}") }
        }
    }

    private fun hookStepStats(classLoader: ClassLoader) {
        val clazz = Lx.findClass("com.heytap.health.sport.StepProviderUtils.StepStatData", classLoader)
            ?: return
        hookAfter(clazz, "setStep") { publishSteps(it) }
        hookAfter(clazz, "setDate") { publishSteps(it) }
    }

    private fun hookSleep(classLoader: ClassLoader) {
        val clazz = Lx.findClass("com.heytap.databaseengine.model.SleepDataStat", classLoader) ?: return
        listOf("setSleepOut", "setFallAsleep", "setTotalSleepTime", "setTotalDeepSleepTime", "setTotalLightlySleepTime", "setTotalRemTime", "setSettleScore", "setSleepScore", "setCheckedSleepScore", "setDate")
            .forEach { method -> hookAfter(clazz, method) { publishSleep(it) } }
    }

    private fun hookAfter(clazz: Class<*>, method: String, read: (Any) -> Unit) {
        try {
            Lx.hookAfterAllMethods(clazz, method) { chain, _ ->
                runCatching { read(chain.thisObject) }
                    .onFailure { Lx.log("[HyperBrief-Hook] OPPO $method failed: ${it.message}") }
            }
        } catch (_: Throwable) {
        }
    }

    private fun publishSteps(model: Any) {
        val date = runCatching { Lx.callMethod(model, "getDate") }.getOrNull()
        if (!isToday(date)) return
        val step = number(model, "getStep") ?: return
        if (step <= 0) return
        HealthWidgetBridge.push(listOf("da_widget_steps=$step"), HealthProvider.OPPO.key)
    }

    private fun publishSleep(model: Any) {
        val totalRaw = numberLong(model, "getTotalSleepTime") ?: return
        val total = normalizeMinutes(totalRaw)
        if (total <= 0) return
        val dateValue = number(model, "getDate")
        val sleepOut = numberLong(model, "getSleepOut") ?: 0L
        val today = LocalDate.now()
        val dateToday = when {
            dateValue != null -> dateValue == today.year * 10000 + today.monthValue * 100 + today.dayOfMonth
            sleepOut > 0 -> Instant.ofEpochMilli(if (sleepOut < 100_000_000_000L) sleepOut * 1000 else sleepOut)
                .atZone(ZoneId.systemDefault()).toLocalDate() == today
            else -> true
        }
        if (!dateToday) return
        val deep = normalizeMinutes(numberLong(model, "getTotalDeepSleepTime") ?: 0L)
        val light = normalizeMinutes(numberLong(model, "getTotalLightlySleepTime") ?: 0L)
        val rem = normalizeMinutes(numberLong(model, "getTotalRemTime") ?: 0L)
        val awake = normalizeMinutes(numberLong(model, "getTotalWakeUpTime") ?: 0L)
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
        val score = (number(model, "getSleepScore") ?: number(model, "getCheckedSleepScore"))?.takeIf { it in 1..100 }
        if (score != null) fields += "sleep_widget_score=$score"
        HealthWidgetBridge.push(fields, HealthProvider.OPPO.key)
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

    private fun isToday(date: Any?): Boolean = when (date) {
        null -> false
        is LocalDate -> date == LocalDate.now()
        is String -> date.trim() == LocalDate.now().toString() ||
            date.trim().replace("-", "").replace("/", "") == LocalDate.now().toString().replace("-", "")
        is Number -> date.toLong() == LocalDate.now().toEpochDay() ||
            date.toInt() == LocalDate.now().year * 10000 + LocalDate.now().monthValue * 100 + LocalDate.now().dayOfMonth
        else -> false
    }

    private fun number(model: Any, method: String): Int? =
        runCatching { (Lx.callMethod(model, method) as? Number)?.toInt() }.getOrNull()

    private fun numberLong(model: Any, method: String): Long? =
        runCatching { (Lx.callMethod(model, method) as? Number)?.toLong() }.getOrNull()
}
