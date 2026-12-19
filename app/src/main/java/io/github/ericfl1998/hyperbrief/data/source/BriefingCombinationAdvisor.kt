package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarCard
import java.time.Instant
import java.time.ZoneId

/**
 * 把多条独立信号组合成更智能的场景提示，例如：
 * 回家 + 待取快递、回家 + 车辆低电量、出门 + 坏天气、压力高 + 晚间居家等。
 */
internal object BriefingCombinationAdvisor {
    fun build(cards: List<io.github.ericfl1998.hyperbrief.data.model.BriefingCard>, situation: BriefingSituation, now: Long): List<String> {
        val result = mutableListOf<String>()
        val car = cards.filterIsInstance<CarCard>().firstOrNull()?.data
        val carAssessment = car?.let(SmartCarAdvisor::assess)
        val charging = car?.chargeState?.let { it > 0 } == true
        val carLow = carAssessment?.let { it.condition == CarCondition.CRITICAL || it.condition == CarCondition.WARNING } == true
        val batteryText = car?.batteryPercent?.let { "电量 $it%" }.orEmpty()
        val rangeText = (car?.remainingRangeKm ?: car?.realRangeKm)?.let { "续航 $it 公里" }.orEmpty()
        val carStateText = listOfNotNull(
            batteryText.takeIf { it.isNotBlank() },
            rangeText.takeIf { it.isNotBlank() },
            if (charging) "正在充电" else null
        ).joinToString("，")
        val homeContext = situation.atHome || situation.homeReason.isNotBlank()
        val localHour = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour

        if (homeContext && situation.pendingParcels > 0) {
            val arrived = if (situation.arrivedParcels > 0) {
                "其中 ${situation.arrivedParcels} 个已到驿站/快递柜"
            } else {
                "均仍在路上/运输中"
            }
            result += "回家/居家 + 待取快递 ${situation.pendingParcels} 个（$arrived）：把快递卡提前，播报自然提醒取件；只有明确已到才能说已到可取。"
        }
        if (homeContext && car != null && carLow && !charging) {
            result += "回家/居家 + 车辆状态偏低（$carStateText）：把车辆卡提前，提醒到家后尽快充电或补能。"
        }
        if (homeContext && car != null && charging) {
            result += "回家/居家 + 车辆正在充电（$carStateText）：车辆卡按正常充电信息展示，不必重复制造电量焦虑。"
        }
        if (situation.leavingSoon && car != null && carLow && !charging) {
            result += "即将出发 + 车辆状态偏低（$carStateText）：优先展示车辆卡，提醒出发前充电或确认续航。"
        }
        if (situation.leavingSoon && car != null && car.insideTempC != null && car.outsideTempC != null) {
            val cold = (car.outsideTempC <= 10 && car.insideTempC <= 20)
            val hot = (car.outsideTempC >= 30 && car.insideTempC >= 26)
            if (cold || hot) {
                result += "即将出发 + 车内外温差明显（车外 ${car.outsideTempC.toInt()}℃，车内 ${car.insideTempC.toInt()}℃）：结合上方出行方式判断是否提前开空调，纯飞机/火车出行且无驾车路段时不要建议车控。"
            }
        }
        if (situation.leavingSoon && situation.weatherBad) {
            result += "即将出门 + 天气风险：天气卡与对应出行卡一起靠前，播报同时带出天气和出发时间。"
        }
        if (situation.atHome && situation.weatherBad) {
            result += "居家 + 天气风险：天气变化仍需保留在简报中，但不必压过已到快递或低电量车辆提醒。"
        }
        if (situation.stressHigh && (situation.atHome || localHour >= BriefingDecisionPolicy.EVENING_HOUR || localHour < BriefingDecisionPolicy.MORNING_FIRST_HOUR)) {
            result += "健康压力偏高 + 居家/晚间：音乐和新闻优先舒缓、积极、放松的内容，避免紧张负面题材。"
        }
        if (situation.leavingSoon && situation.pendingParcels > 0 && situation.arrivedParcels > 0) {
            result += "即将出门 + 有已到驿站的快递：在出门前提醒顺路取件，快递卡适当靠前。"
        }
        val workout = situation.latestWorkout?.takeIf { it.hasData }
        if (workout != null) {
            val sinceEnd = now - workout.endTime
            val name = workout.displayName.ifBlank { "运动" }
            val duration = workout.durationMinutes
            if (sinceEnd in 0L..3L * 60 * 60_000L) {
                val minutes = (sinceEnd / 60_000L).coerceAtLeast(0L)
                result += "最近刚运动完（${minutes} 分钟前结束 $name ${duration} 分钟）：仅作为分析背景，可让音乐/新闻更偏向舒缓、降低高强度活动推荐；不要生成运动卡片，也不要在摘要或播报中直接提到这次运动。"
            } else if (sameLocalDate(workout.endTime, now)) {
                result += "今天已经运动过（${name} ${duration} 分钟）：仅用于调整内容取向和避免重复鼓励高强度训练，不要直接播报或展示运动数据。"
            } else if (sinceEnd in 0L..7L * 24 * 60 * 60_000L) {
                val days = (sinceEnd / (24L * 60 * 60_000L)).coerceAtLeast(1L)
                result += "最近一次运动在 $days 天前（${name} ${duration} 分钟）：仅作分析背景，不要编造今天运动，也不要直接在摘要或播报中展示。"
            }
        }
        return result
    }

    private fun sameLocalDate(first: Long, second: Long): Boolean {
        val zone = ZoneId.systemDefault()
        return Instant.ofEpochMilli(first).atZone(zone).toLocalDate() == Instant.ofEpochMilli(second).atZone(zone).toLocalDate()
    }
}
