package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.*
import kotlin.math.roundToInt

/**
 * 根据车内外温度与即将用车的场景，判断是否适合提前开启空调。
 * 冬天偏冷时建议制热预热，夏天偏热时建议制冷预冷。
 */
object CarClimateAdvisor {
    const val HEAT_TARGET_C = 22
    const val COOL_TARGET_C = 24
    private const val COLD_OUTSIDE_C = 10
    private const val COLD_INSIDE_C = 20
    private const val HOT_OUTSIDE_C = 30
    private const val HOT_INSIDE_C = 26

    fun opportunity(data: CarData, ambientTempC: Int?, needsCarSoon: Boolean): CarClimateRequest? {
        if (!needsCarSoon) return null
        val outside = data.outsideTempC?.roundToInt() ?: ambientTempC ?: return null
        val inside = data.insideTempC?.roundToInt()
        return when {
            outside <= COLD_OUTSIDE_C && (inside == null || inside <= COLD_INSIDE_C) ->
                request(CarClimateMode.HEAT, outside, inside)
            outside >= HOT_OUTSIDE_C && (inside == null || inside >= HOT_INSIDE_C) ->
                request(CarClimateMode.COOL, outside, inside)
            else -> null
        }
    }

    fun fromMode(data: CarData, ambientTempC: Int?, mode: CarClimateMode?): CarClimateRequest? {
        mode ?: return null
        val outside = data.outsideTempC?.roundToInt() ?: ambientTempC
        val inside = data.insideTempC?.roundToInt()
        return request(mode, outside, inside)
    }

    fun parseMode(raw: String?): CarClimateMode? = when (raw?.trim()?.lowercase()) {
        "heat", "heating", "preheat", "warm", "制热", "预热", "暖风" -> CarClimateMode.HEAT
        "cool", "cooling", "precool", "cold", "制冷", "预冷", "冷风" -> CarClimateMode.COOL
        else -> null
    }

    fun needsCarSoon(cards: List<BriefingCard>, now: Long): Boolean = cards.any { card ->
        when (card) {
            is CommuteCard -> JourneyClassifier.requiresDriving(card) && (
                (card.leaveByTime > 0L && card.leaveByTime - now in -5 * 60_000L..90 * 60_000L) ||
                    (card.targetTime > 0L && card.targetTime - now in 0L..2 * 60 * 60_000L)
                )
            is MeetingCard -> JourneyClassifier.requiresDriving(card) && card.startTime - now in 0L..2 * 60 * 60_000L
            // 纯火车/航班出行不等于需要开车；只有存在驾车前往车站/机场的 CommuteCard 时才建议车控。
            is TrainCard, is FlightCard -> false
            else -> false
        }
    }

    fun applyFallback(cards: List<BriefingCard>, now: Long): List<BriefingCard> {
        val needsCar = needsCarSoon(cards, now)
        if (!needsCar) return cards
        return cards.map { card ->
            if (card is CarCard && card.climate == null) {
                val request = opportunity(card.data, card.ambientTempC, needsCarSoon = true)
                if (request != null) card.copy(climate = request) else card
            } else {
                card
            }
        }
    }

    private fun request(mode: CarClimateMode, outside: Int?, inside: Int?): CarClimateRequest {
        val target = if (mode == CarClimateMode.HEAT) HEAT_TARGET_C else COOL_TARGET_C
        val temps = buildList {
            outside?.let { add("车外 ${it}℃") }
            inside?.let { add("车内 ${it}℃") }
        }
        val reason = when (mode) {
            CarClimateMode.HEAT -> buildString {
                append("冬季车内外温度偏低")
                if (temps.isNotEmpty()) append("（${temps.joinToString("，")}）")
                append("，建议提前开启制热预热")
            }
            CarClimateMode.COOL -> buildString {
                append("夏季车内外温度偏高")
                if (temps.isNotEmpty()) append("（${temps.joinToString("，")}）")
                append("，建议提前开启空调制冷")
            }
        }
        return CarClimateRequest(
            mode = mode,
            targetTempC = target,
            reason = reason,
            outsideTempC = outside,
            insideTempC = inside,
        )
    }
}
