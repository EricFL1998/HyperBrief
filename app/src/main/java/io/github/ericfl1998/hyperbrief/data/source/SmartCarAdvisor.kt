package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarData
import kotlin.math.roundToInt

enum class CarCondition { CRITICAL, WARNING, CHARGING, NORMAL }

enum class CarFocus { BATTERY, RANGE, TEMPERATURE, TIRE, CHARGING, NORMAL }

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
 * 根据车辆当前状态生成智能结论：低电量、低续航、充电中、车内温度异常、胎压偏低等。
 */
object SmartCarAdvisor {
    private const val CRITICAL_BATTERY = 10
    private const val LOW_BATTERY = 20
    private const val CRITICAL_FUEL = 10
    private const val LOW_FUEL = 20
    private const val LOW_RANGE_KM = 40
    private const val HIGH_INSIDE_TEMP = 45.0
    private const val LOW_INSIDE_TEMP = -10.0

    fun assess(data: CarData, provider: CarProvider = CarProvider.XIAOMI): CarAssessment {
        val battery = data.batteryPercent
        val fuel = data.fuelPercent
        val charging = battery != null && data.chargeState?.let { it > 0 } == true
        val energy = battery ?: fuel
        val energyLabel = if (battery != null) "电量" else "油量"
        val range = data.remainingRangeKm ?: data.realRangeKm
        val appName = provider.displayName
        val tireWarnings = TirePressureParser.lowWarnings(data.toTirePressureReading())
        val tireAlerts = tireWarnings.map { it.describe() }
        val tempAlerts = mutableListOf<String>()
        val model = data.model.trim()
        val rangeText = range?.let { "剩余续航 $it 公里" }

        val inside = data.insideTempC
        if (inside != null) {
            when {
                inside >= HIGH_INSIDE_TEMP -> tempAlerts += "车内温度 ${inside.roundToInt()}℃，上车前先通风降温"
                inside <= LOW_INSIDE_TEMP -> tempAlerts += "车内温度 ${inside.roundToInt()}℃，注意保暖和预热"
            }
        }
        val alerts = (tireAlerts + tempAlerts).toMutableList()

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
            fuel != null && fuel <= CRITICAL_FUEL -> {
                condition = CarCondition.CRITICAL
                focus = CarFocus.BATTERY
                badge = "油量告急"
                headline = "油量仅剩 $fuel%，请尽快加油"
                suggestion = listOfNotNull(rangeText, "尽快寻找加油站，避免途中燃油耗尽").joinToString("，")
            }
            fuel != null && fuel <= LOW_FUEL -> {
                condition = CarCondition.WARNING
                focus = CarFocus.BATTERY
                badge = "油量偏低"
                headline = "油量 $fuel%，建议尽快加油"
                suggestion = listOfNotNull(rangeText, "建议顺路安排加油").joinToString("，")
            }
            range != null && range <= LOW_RANGE_KM -> {
                condition = CarCondition.WARNING
                focus = CarFocus.RANGE
                badge = "续航偏低"
                headline = "剩余续航仅 $range 公里"
                suggestion = "建议尽快充电或规划补能路线"
            }
            tireWarnings.isNotEmpty() -> {
                val critical = tireWarnings.any { it.critical }
                condition = if (critical) CarCondition.CRITICAL else CarCondition.WARNING
                focus = CarFocus.TIRE
                badge = if (critical) "胎压告急" else "胎压异常"
                headline = tireWarnings.first().describe()
                suggestion = listOfNotNull(
                    if (critical) "请立即停车检查轮胎并补气" else "尽快检查轮胎并补气",
                    energy?.let { "当前${energyLabel} $it%" }
                ).joinToString("，")
            }
            else -> {
                condition = CarCondition.NORMAL
                focus = CarFocus.NORMAL
                badge = "状态良好"
                headline = listOfNotNull(
                    energy?.let { "${energyLabel} $it%" },
                    rangeText,
                ).joinToString(" · ").ifBlank { "车辆已同步" }
                suggestion = listOfNotNull(
                    data.totalMileageKm?.let { "累计行驶 ${it.roundToInt()} 公里" },
                    "点击打开${appName}查看详情",
                ).joinToString("，")
            }
        }

        val primaryTempAlert = tempAlerts.firstOrNull()
        if (primaryTempAlert != null && condition == CarCondition.NORMAL) {
            condition = CarCondition.WARNING
            focus = CarFocus.TEMPERATURE
            badge = "温度提醒"
            headline = primaryTempAlert
            suggestion = listOfNotNull(
                energy?.let { "当前${energyLabel} $it%" },
                rangeText,
                "点击打开${appName}查看详情",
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

    fun spoken(data: CarData, provider: CarProvider = CarProvider.XIAOMI): String? {
        val assessment = assess(data, provider)
        val model = data.model.trim().takeIf { it.isNotBlank() }?.let { "$it " }.orEmpty()
        val battery = data.batteryPercent
        val fuel = data.fuelPercent
        val energy = battery ?: fuel
        val energyLabel = if (battery != null) "电量" else "油量"
        val range = data.remainingRangeKm ?: data.realRangeKm
        val rangePart = range?.let { "，剩余续航 $it 公里" }.orEmpty()
        val tireWarnings = TirePressureParser.lowWarnings(data.toTirePressureReading())
        val tirePart = tireWarnings.firstOrNull()?.let { "；${it.positionLabel}轮胎压${if (it.critical) "严重偏低" else "偏低"} ${formatBar(it.kpa)}" }.orEmpty()
        return when (assessment.condition) {
            CarCondition.CRITICAL -> when {
                assessment.focus == CarFocus.TIRE ->
                    "${model}${assessment.headline}。"
                battery != null -> "${model}电量仅剩 $battery%$rangePart$tirePart，请尽快充电。"
                else -> "${model}油量仅剩 $fuel%$rangePart$tirePart，请尽快加油。"
            }
            CarCondition.WARNING -> when {
                assessment.focus == CarFocus.TIRE -> "${model}${assessment.headline}。"
                battery != null && battery <= LOW_BATTERY -> "${model}电量 $battery%$rangePart$tirePart，建议尽快充电。"
                battery == null && fuel != null && fuel <= LOW_FUEL -> "${model}油量 $fuel%$rangePart$tirePart，建议尽快加油。"
                range != null && range <= LOW_RANGE_KM -> "${model}剩余续航仅 $range 公里$tirePart，建议尽快补能。"
                else -> "${model}${assessment.headline.removePrefix("· ")}$tirePart。"
            }
            CarCondition.CHARGING -> "${model}正在充电，当前电量 ${battery ?: "--"}%$rangePart$tirePart。"
            CarCondition.NORMAL -> {
                val parts = listOfNotNull(
                    energy?.let { "${energyLabel} $it%" },
                    range?.let { "剩余续航 $it 公里" }
                )
                if (parts.isEmpty()) null else "${model}${parts.joinToString("，")}。"
            }
        }
    }
}
