package io.github.ericfl1998.hyperbrief.hook

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal object XiaomiSleepDataHook {
    fun hook(loader: ClassLoader) {
        val clazz = XposedHelpers.findClassIfExists("com.xiaomi.fit.fitness.export.data.aggregation.AllDaySleepReport", loader)
        if (clazz != null) XposedBridge.hookAllMethods(clazz, "getTotalDuration", object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.hasThrowable()) return
                runCatching { publish(param.thisObject, (param.result as? Number)?.toInt() ?: 0, "getTime", "getAwakeDuration", true) }
            }
        })
        val holder = XposedHelpers.findClassIfExists("com.xiaomi.fitness.health.todayhealth.ui.holder.LongSleepHolder", loader)
        if (holder != null) XposedBridge.hookAllMethods(holder, "updateChartTitle", object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.hasThrowable()) return
                runCatching {
                    val report = param.args.firstOrNull { it?.javaClass?.name == "com.xiaomi.fit.fitness.export.data.item.SleepSegmentReport" } ?: return
                    publish(report, number(report, "getSleepDuration"), "getWakeupTime", "getWakeDuration", false)
                }
            }
        })
        XposedBridge.log("[HyperBrief-Hook] Xiaomi sleep stage models installed")
    }

    private fun publish(report: Any, total: Int, dateMethod: String, awakeMethod: String, hasScore: Boolean) {
        val rawTime = (XposedHelpers.callMethod(report, dateMethod) as? Number)?.toLong() ?: return
        val time = if (rawTime in 1..99_999_999_999L) rawTime * 1000 else rawTime
        if (time <= 0 || Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate() != LocalDate.now()) return
        val deep = number(report, "getDeepDuration")
        val light = number(report, "getLightDuration")
        val rem = number(report, "getRemDuration")
        val awake = number(report, awakeMethod)
        if (total <= 0 || deep + light + rem <= 0 || deep + light + rem > total + 5) return
        val fields = mutableListOf("sleep_widget_hour_value=${total / 60}", "sleep_widget_min_value=${total % 60}",
            "sleep_widget_deep_minutes=$deep", "sleep_widget_light_minutes=$light", "sleep_widget_rem_minutes=$rem", "sleep_widget_awake_minutes=$awake")
        if (hasScore) number(report, "getScore").takeIf { it in 1..100 }?.let { fields.add("sleep_widget_score=$it") }
        HealthWidgetBridge.push(fields)
    }

    private fun number(report: Any, method: String): Int = (XposedHelpers.callMethod(report, method) as? Number)?.toInt()?.coerceAtLeast(0) ?: 0
}
