package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarData
import kotlin.math.roundToInt

enum class CarCondition { CRITICAL, WARNING, CHARGING, NORMAL }

enum class CarFocus { BATTERY, RANGE, TEMPERATURE, CHARGING, NORMAL }

data class CarAssessment(
    val condition: CarCondition,
    val focus: CarFocus,
    val badge: String,
    val headline: String,
    val suggestion: String,
    val alerts: List<String>,
) {
    val isAlert: Boolean get() = condition == CarCondition.CRITICAL || condition == CarCondition.WARNING
    val urgent: Boolean get() = condition == CarCondition.CRITICAL
}

/**
 * 根据车辆当前状态生成智能结论：低电量、低续航、充电中、车内温度异常等。
 */
object SmartCarAdvisor {
    private const val CRITICAL_BATTERY = 10
    private const val LOW_BATTERY = 20
    private const val LOW_RANGE_KM = 40
    private const val HIGH_INSIDE_TEMP = 45.0
    private const val LOW_INSIDE_TEMP = -10.0

    fun assess(data: CarData): CarAssessment {
        val charging = data.chargeState?.let { it > 0 } == true
        val battery = data.batteryPercent
        val range = data.remainingRangeKm ?: data.realRangeKm
        val alerts = mutableListOf<String>()
        val model = data.model.trim()
        val rangeText = range?.let { "剩余续航 $it 公里" }

        val inside = data.insideTempC
        if (inside != null) {
            when {
                inside >= HIGH_INSIDE_TEMP -> alerts += "车内温度 ${inside.roundToInt()}℃，上车前先通风降温"
                inside <= LOW_INSIDE_TEMP -> alerts += "车内温度 ${inside.roundToInt()}℃，注意保暖和预热"
            }
        }

        var condition: CarCondition
        var focus: CarFocus
        var badge: String
        var headline: String
        var suggestion: String

        when {
            charging -> {
                condition = CarCondition.CHARGING
                focus = CarFocus.CHARGING
                badge = "充电中"
                headline = battery?.let { "正在充电 · $it%" } ?: "正在充电"
                suggestion = listOfNotNull(rangeText, "点击查看充电进度").joinToString("，")
            }
            battery != null && battery <= CRITICAL_BATTERY -> {
                condition = CarCondition.CRITICAL
                focus = CarFocus.BATTERY
                badge = "电量告急"
                headline = "电量仅剩 $battery%，请立即充电"
                suggestion = listOfNotNull(rangeText, "尽快寻找充电桩，避免途中电量耗尽").joinToString("，")
            }
            battery != null && battery <= LOW_BATTERY -> {
                condition = CarCondition.WARNING
                focus = CarFocus.BATTERY
                badge = "电量偏低"
                headline = "电量 $battery%，建议尽快充电"
                suggestion = listOfNotNull(rangeText, "建议今天安排充电").joinToString("，")
            }
            range != null && range <= LOW_RANGE_KM -> {
                condition = CarCondition.WARNING
                focus = CarFocus.RANGE
                badge = "续航偏低"
                headline = "剩余续航仅 $range 公里"
                suggestion = "建议尽快充电或规划补能路线"
            }
            else -> {
                condition = CarCondition.NORMAL
                focus = CarFocus.NORMAL
                badge = "状态良好"
                headline = listOfNotNull(
                    battery?.let { "电量 $it%" },
                    rangeText,
                ).joinToString(" · ").ifBlank { "车辆已同步" }
                suggestion = listOfNotNull(
                    data.totalMileageKm?.let { "累计行驶 ${it.roundToInt()} 公里" },
                    "点击打开小米汽车查看详情",
                ).joinToString("，")
            }
        }

        val primaryAlert = alerts.firstOrNull()
        if (primaryAlert != null && condition == CarCondition.NORMAL) {
            condition = CarCondition.WARNING
            focus = CarFocus.TEMPERATURE
            badge = "温度提醒"
            headline = primaryAlert
            suggestion = listOfNotNull(
                battery?.let { "当前电量 $it%" },
                rangeText,
                "点击打开小米汽车查看详情",
            ).joinToString("，")
        }

        return CarAssessment(
            condition = condition,
            focus = focus,
            badge = badge,
            headline = headline,
            suggestion = suggestion,
            alerts = alerts,
        )
    }

    fun spoken(data: CarData): String? {
        val assessment = assess(data)
        val model = data.model.trim().takeIf { it.isNotBlank() }?.let { "$it " }.orEmpty()
        val battery = data.batteryPercent
        val range = data.remainingRangeKm ?: data.realRangeKm
        val rangePart = range?.let { "，剩余续航 $it 公里" }.orEmpty()
        return when (assessment.condition) {
            CarCondition.CRITICAL -> "${model}电量仅剩 $battery%$rangePart，请尽快充电。"
            CarCondition.WARNING -> when {
                battery != null && battery <= LOW_BATTERY -> "${model}电量 $battery%$rangePart，建议尽快充电。"
                range != null && range <= LOW_RANGE_KM -> "${model}剩余续航仅 $range 公里，建议尽快补能。"
                else -> "${model}${assessment.headline.removePrefix("· ")}。"
            }
            CarCondition.CHARGING -> "${model}正在充电，当前电量 ${battery ?: "--"}%$rangePart。"
            CarCondition.NORMAL -> {
                val parts = listOfNotNull(
                    battery?.let { "电量 $it%" },
                    range?.let { "剩余续航 $it 公里" }
                )
                if (parts.isEmpty()) null else "${model}${parts.joinToString("，")}。"
            }
        }
    }
}
