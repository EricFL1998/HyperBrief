package io.github.ericfl1998.hyperbrief.hook

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 从小米运动健康的日压力报告中读取最新压力值，回传给简报用于音乐 / 新闻推荐调节。
 */
internal object XiaomiStressDataHook {
    fun hook(loader: ClassLoader) {
        val report = Lx.findClass("com.xiaomi.fit.fitness.export.data.aggregation.DailyStressReport", loader)
        if (report != null) {
            Lx.hookAfterAllMethods(report, "getAvgStress") { chain, result ->
                runCatching {
                    publish(chain.thisObject, (result as? Number)?.toInt(), "getTime")
                }
            }
            Lx.hookAfterAllMethods(report, "getLatestStressRecord") { chain, result ->
                runCatching {
                    val item = result ?: return@runCatching
                    val stress = (Lx.callMethod(item, "getStress") as? Number)?.toInt()
                    publish(chain.thisObject, stress, "getTime")
                }
            }
        }
        val item = Lx.findClass("com.xiaomi.fit.fitness.export.data.item.StressItem", loader)
        if (item != null) {
            Lx.hookAfterAllMethods(item, "getStress") { chain, result ->
                runCatching {
                    val stress = (result as? Number)?.toInt()
                    val rawTime = (Lx.callMethod(chain.thisObject, "getTime") as? Number)?.toLong() ?: 0L
                    publishValue(stress, rawTime)
                }
            }
        }
        Lx.log("[HyperBrief-Hook] Xiaomi stress models installed")
    }

    private fun publish(report: Any, stress: Int?, timeMethod: String) {
        val rawTime = (Lx.callMethod(report, timeMethod) as? Number)?.toLong() ?: 0L
        publishValue(stress, rawTime)
    }

    private fun publishValue(stress: Int?, rawTime: Long) {
        val value = stress?.takeIf { it in 1..100 } ?: return
        val time = when {
            rawTime <= 0L -> System.currentTimeMillis()
            rawTime < 100_000_000_000L -> rawTime * 1000L
            else -> rawTime
        }
        if (Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate() != LocalDate.now()) return
        HealthWidgetBridge.push(listOf("stress_widget_level=$value"))
    }
}
