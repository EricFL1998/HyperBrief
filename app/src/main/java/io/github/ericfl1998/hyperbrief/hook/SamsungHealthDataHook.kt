package io.github.ericfl1998.hyperbrief.hook

import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

internal object SamsungHealthDataHook {
    fun hook(classLoader: ClassLoader) {
        hookModel(classLoader, "com.samsung.android.app.shealth.tracker.dailyactivity.widget.DaWidgetData", ::activityFields)
        hookModel(classLoader, "com.samsung.android.app.shealth.tracker.sleepWidget.SleepHomeWidgetData", ::sleepFields)
        hookModel(classLoader, "com.samsung.android.app.shealth.sleep.data.DailySleepItem", ::dailySleepFields)
        val ratio = XposedHelpers.findClassIfExists("com.samsung.android.app.shealth.sleep.data.SleepStageRatioData", classLoader)
        if (ratio != null) XposedBridge.hookAllConstructors(ratio, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.hasThrowable() || param.args.size != 2) return
                runCatching {
                    val item = param.args[1] ?: return
                    val wake = number(item, "getWakeUpTime")?.toLong() ?: return
                    if (wake <= 0 || Instant.ofEpochMilli(wake).atZone(ZoneId.systemDefault()).toLocalDate() != LocalDate.now()) return
                    val minutes = number(item, "getSleepDuration")?.toLong()?.div(60_000)?.toInt() ?: return
                    val fields = mutableListOf("sleep_widget_hour_value=${minutes / 60}", "sleep_widget_min_value=${minutes % 60}")
                    number(item, "getScore")?.toInt()?.takeIf { it in 1..100 }?.let { fields.add("sleep_widget_score=$it") }
                    fields.addAll(ratioFields(param.thisObject, minutes))
                    if (fields.any { it.startsWith("sleep_widget_deep_minutes=") }) HealthWidgetBridge.push(fields, HealthProvider.SAMSUNG.key)
                }.onFailure { XposedBridge.log("[HyperBrief-Hook] Samsung sleep stages failed: ${it.message}") }
            }
        })
        try {
            XposedHelpers.findAndHookMethod(
                "com.samsung.android.app.shealth.dailyactivity.data.DailyActivityViewData", classLoader,
                "getMotionData", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (param.hasThrowable()) return
                        runCatching { HealthWidgetBridge.push(activityViewFields(param.thisObject), HealthProvider.SAMSUNG.key) }
                            .onFailure { XposedBridge.log("[HyperBrief-Hook] Samsung activity view read failed: ${it.message}") }
                    }
                }
            )
            XposedBridge.log("[HyperBrief-Hook] Samsung daily activity view hooked")
        } catch (failure: Throwable) {
            XposedBridge.log("[HyperBrief-Hook] Samsung daily activity view unavailable: ${failure.message}")
        }
    }

    private fun hookModel(classLoader: ClassLoader, name: String, read: (Any) -> List<String>) {
        try {
            val model = XposedHelpers.findClass(name, classLoader)
            XposedBridge.hookAllConstructors(model, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.hasThrowable()) return
                    try {
                        HealthWidgetBridge.push(read(param.thisObject), HealthProvider.SAMSUNG.key)
                    } catch (failure: Throwable) {
                        XposedBridge.log("[HyperBrief-Hook] Samsung widget model read failed: ${failure.message}")
                    }
                }
            })
            XposedBridge.log("[HyperBrief-Hook] Samsung widget model hooked: ${model.simpleName}")
        } catch (failure: Throwable) {
            XposedBridge.log("[HyperBrief-Hook] Samsung widget model unavailable: ${failure.message}")
        }
    }

    private fun activityFields(model: Any): List<String> {
        val day = number(model, "getTimeInMillis")?.toLong() ?: return emptyList()
        if (day <= 0 || Instant.ofEpochMilli(day).atZone(ZoneId.systemDefault()).toLocalDate() != LocalDate.now()) return emptyList()
        val fields = mutableListOf<String>()
        val targetType = XposedHelpers.callMethod(model, "getMovementTargetType") as? Enum<*>
        if (targetType?.name == "STEPS") {
            number(model, "getMotionData")?.toInt()?.takeIf { it >= 0 }?.let { fields.add("da_widget_steps=$it") }
            number(model, "getMotionTarget")?.toInt()?.takeIf { it > 0 }?.let { fields.add("da_widget_steps_target=$it") }
        }
        number(model, "getActiveMinute")?.toInt()?.takeIf { it >= 0 }?.let { fields.add("da_widget_active_time=$it") }
        number(model, "getTimeTargetMinutes")?.toInt()?.takeIf { it > 0 }?.let { fields.add("da_widget_active_time_target=$it") }
        number(model, "getCalorieData")?.toFloat()?.takeIf { it.isFinite() && it >= 0f }?.roundToInt()?.let { fields.add("da_widget_calorie=$it") }
        number(model, "getCalorieTarget")?.toInt()?.takeIf { it > 0 }?.let { fields.add("da_widget_calorie_target=$it") }
        return fields
    }

    private fun activityViewFields(model: Any): List<String> {
        val day = number(model, "getDayTime")?.toLong() ?: return emptyList()
        if (day <= 0 || Instant.ofEpochMilli(day).atZone(ZoneId.systemDefault()).toLocalDate() != LocalDate.now()) return emptyList()
        val targets = XposedHelpers.callMethod(model, "getTargetDataMap") as? Map<*, *> ?: return emptyList()
        val fields = mutableListOf<String>()
        val stepData = targets.entries.firstOrNull { (it.key as? Enum<*>)?.name == "STEPS" }?.value
        if (stepData != null) {
            number(stepData, "getValue")?.toInt()?.takeIf { it >= 0 }?.let { fields.add("da_widget_steps=$it") }
            number(stepData, "getTarget")?.toInt()?.takeIf { it > 0 }?.let { fields.add("da_widget_steps_target=$it") }
        }
        val active = targets.entries.firstOrNull { (it.key as? Enum<*>)?.name == "ACTIVE_TIME" }?.value
        if (active != null) {
            number(model, "getActiveMinute")?.toInt()?.takeIf { it >= 0 }?.let { fields.add("da_widget_active_time=$it") }
            number(model, "getTimeTargetMinutes")?.toInt()?.takeIf { it > 0 }?.let { fields.add("da_widget_active_time_target=$it") }
        }
        val calories = targets.entries.firstOrNull { (it.key as? Enum<*>)?.name == "ACTIVE_CALORIES" }?.value
        if (calories != null) {
            number(model, "getCalorieData")?.toFloat()?.takeIf { it.isFinite() && it >= 0f }?.roundToInt()?.let { fields.add("da_widget_calorie=$it") }
            number(model, "getCalorieTarget")?.toInt()?.takeIf { it > 0 }?.let { fields.add("da_widget_calorie_target=$it") }
        }
        return fields
    }

    private fun sleepFields(model: Any): List<String> {
        val daily = XposedHelpers.callMethod(model, "getDailySleepItem") ?: return emptyList()
        return dailySleepFields(daily)
    }

    private fun dailySleepFields(daily: Any): List<String> {
        val date = XposedHelpers.callMethod(daily, "getDate") as? LocalDate ?: return emptyList()
        if (date != LocalDate.now()) return emptyList()
        val fields = mutableListOf<String>()
        val minutes = number(daily, "getMainSleepDuration")?.toLong()?.div(60_000)?.toInt()
        if (minutes != null && minutes > 0) {
            fields.add("sleep_widget_hour_value=${minutes / 60}")
            fields.add("sleep_widget_min_value=${minutes % 60}")
        }
        number(daily, "getSleepScore")?.toInt()?.takeIf { it in 1..100 }?.let { fields.add("sleep_widget_score=$it") }
        if (minutes != null && minutes > 0) {
            runCatching {
                val items = XposedHelpers.callMethod(daily, "getMainSleepItemList") as? List<*> ?: emptyList<Any>()
                val ratioClass = XposedHelpers.findClass("com.samsung.android.app.shealth.sleep.data.SleepStageRatioData", daily.javaClass.classLoader)
                val totals = LongArray(4)
                var found = false
                for (item in items.filterNotNull()) {
                    val factors = XposedHelpers.callMethod(item, "getScoreFactors") ?: continue
                    val ratio = XposedHelpers.newInstance(ratioClass, factors, item)
                    val stages = stageMillis(ratio)
                    if (stages.take(3).sum() > 0 && stages.all { it >= 0 }) {
                        stages.forEachIndexed { index, value -> totals[index] += value }
                        found = true
                    }
                }
                if (found) fields.addAll(stageFields(totals, minutes))
            }
        }
        return fields
    }

    private fun ratioFields(ratio: Any, minutes: Int): List<String> = stageFields(stageMillis(ratio), minutes)

    private fun stageMillis(ratio: Any): LongArray = listOf("getDeep", "getLight", "getRem", "getWake").map { number(ratio, it)?.toLong() ?: -1L }.toLongArray()

    private fun stageFields(values: LongArray, minutes: Int): List<String> {
        if (values.any { it < 0 } || values.take(3).sum() <= 0 || values.take(3).sum() / 60_000 > minutes + 5) return emptyList()
        return listOf("deep", "light", "rem", "awake").mapIndexed { index, name -> "sleep_widget_${name}_minutes=${values[index] / 60_000}" }
    }

    private fun number(model: Any, method: String): Number? = XposedHelpers.callMethod(model, method) as? Number
}
