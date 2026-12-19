package io.github.ericfl1998.hyperbrief.engine

import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.CarCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.DestinationWeatherCard
import io.github.ericfl1998.hyperbrief.data.model.ExpressCard
import io.github.ericfl1998.hyperbrief.data.model.FlightCard
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.data.model.MijiaAbnormalCard
import io.github.ericfl1998.hyperbrief.data.model.MijiaCard
import io.github.ericfl1998.hyperbrief.data.model.MusicCard
import io.github.ericfl1998.hyperbrief.data.model.NewsCard
import io.github.ericfl1998.hyperbrief.data.model.RainbowCard
import io.github.ericfl1998.hyperbrief.data.model.SleepCard
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import io.github.ericfl1998.hyperbrief.data.model.TrainCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherAlertCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import io.github.ericfl1998.hyperbrief.data.source.CarCondition
import io.github.ericfl1998.hyperbrief.data.source.SmartCarAdvisor
import io.github.ericfl1998.hyperbrief.data.source.StressRecommendation
import kotlin.math.abs
import kotlin.math.min

/**
 * 结合三星 Now brief 的推荐思路：
 * - RuleBaseRankingScorer 的加权模型：优先级 0.5 + 时间窗口 0.25 + 当前场景 0.25 + 兴趣 0.25
 * - 事件型卡片（日程/行程/航班）命中时额外乘 1.5
 * - 按类别分组，在分数接近时避免相邻卡片属于同一类别
 * 同时保留原有的临近时间平滑衰减，保证过期与远期事件不会挤占当日卡片。
 */
class ProximityRankingEngine {

    fun rankCards(cards: List<BriefingCard>, nowMillis: Long): List<BriefingCard> {
        return Companion.rankCards(cards, nowMillis)
    }

    fun rankCards(
        cards: List<BriefingCard>,
        nowMillis: Long,
        timeSlot: TimeSlot?,
        interestRates: Map<String, Double> = emptyMap(),
        stressLevel: Int? = null,
    ): List<BriefingCard> {
        return Companion.rankCards(cards, nowMillis, timeSlot, interestRates, stressLevel)
    }

    fun calculateScore(card: BriefingCard, nowMillis: Long): Double {
        return Companion.calculateScore(card, nowMillis)
    }

    fun calculateScore(
        card: BriefingCard,
        nowMillis: Long,
        timeSlot: TimeSlot?,
        interestRates: Map<String, Double> = emptyMap(),
        stressLevel: Int? = null,
    ): Double {
        return Companion.calculateScore(card, nowMillis, timeSlot, interestRates, stressLevel)
    }

    companion object {
        // Samsung RuleBaseRankingScorer 权重
        private const val WEIGHT_PRIORITY = 0.5
        private const val WEIGHT_TIME_WINDOW = 0.25
        private const val WEIGHT_CONTEXT = 0.25
        private const val WEIGHT_INTEREST = 0.25
        private const val EVENT_MATCH_MULTIPLIER = 1.5
        private const val SAMUSNG_SCORE_BLEND = 110.0
        private const val DIVERSITY_SCORE_WINDOW = 35.0

        fun rankCards(
            cards: List<BriefingCard>,
            nowMillis: Long,
            timeSlot: TimeSlot? = null,
            interestRates: Map<String, Double> = emptyMap(),
            stressLevel: Int? = null,
        ): List<BriefingCard> {
            val slot = timeSlot ?: TimeSlotManager().getTimeSlot(nowMillis)
            val scored = cards.mapIndexed { index, card ->
                ScoredCard(
                    card = card,
                    score = calculateScore(card, nowMillis, slot, interestRates, stressLevel),
                    index = index,
                    group = categoryGroup(card),
                )
            }.sortedWith(
                compareByDescending<ScoredCard> { it.score }
                    .thenBy { it.index }
            )
            return diversify(scored).map { it.card }
        }

        fun calculateScore(card: BriefingCard, nowMillis: Long): Double {
            return calculateScore(card, nowMillis, null, emptyMap())
        }

        fun calculateScore(
            card: BriefingCard,
            nowMillis: Long,
            timeSlot: TimeSlot?,
            interestRates: Map<String, Double> = emptyMap(),
            stressLevel: Int? = null,
        ): Double {
            val slot = timeSlot ?: TimeSlotManager().getTimeSlot(nowMillis)
            val base = baseProximityScore(card, nowMillis)
            val samsung = samsungInspiredScore(card, nowMillis, slot, interestRates, stressLevel)
            return base + samsung * SAMUSNG_SCORE_BLEND
        }

        private fun samsungInspiredScore(
            card: BriefingCard,
            nowMillis: Long,
            slot: TimeSlot,
            interestRates: Map<String, Double>,
            stressLevel: Int? = null,
        ): Double {
            val priority = priorityOf(card) + stressBoost(card, stressLevel)
            val timeWindow = timeWindowRelevance(card, nowMillis, slot)
            val context = contextRelevance(card, slot)
            val interest = interestRates[interestKey(card)]?.coerceIn(0.0, 1.0) ?: 0.0
            val eventMultiplier = if (isEventCard(card)) EVENT_MATCH_MULTIPLIER else 1.0
            return (
                WEIGHT_PRIORITY * priority +
                    WEIGHT_TIME_WINDOW * timeWindow +
                    WEIGHT_CONTEXT * context +
                    WEIGHT_INTEREST * interest
                ) * eventMultiplier
        }

        private fun stressBoost(card: BriefingCard, stressLevel: Int?): Double {
            if (!StressRecommendation.isHigh(stressLevel)) return 0.0
            return when (card) {
                is MusicCard, is NewsCard -> 0.12
                else -> 0.0
            }
        }

        private fun baseProximityScore(card: BriefingCard, nowMillis: Long): Double {
            val (startTime, endTime) = when (card) {
                is MeetingCard -> Pair(card.startTime, card.endTime)
                is TrainCard -> Pair(card.depTime, card.arrTime)
                is FlightCard -> Pair(card.depTime, card.arrTime)
                is DestinationWeatherCard -> Pair(card.travelTime, card.travelTime)
                else -> Pair(null, null)
            }

            if (startTime == null) {
                return staticBaseScore(card)
            }

            val deltaMinutes = (startTime - nowMillis) / 60000.0

            return when {
                card is MeetingCard && nowMillis >= startTime && nowMillis < endTime!! -> {
                    val totalDuration = (endTime - startTime).coerceAtLeast(60000L).toDouble()
                    val progress = ((nowMillis - startTime).toDouble() / totalDuration).coerceIn(0.0, 1.0)
                    980.0 - progress * 80.0
                }

                deltaMinutes > 120.0 -> {
                    val decay = 700.0 / (1.0 + (deltaMinutes - 120.0) / 240.0)
                    200.0 + decay
                }

                deltaMinutes >= -30.0 -> {
                    900.0 + 100.0 * (1.0 - abs(deltaMinutes) / 120.0)
                }

                else -> {
                    val overdueMinutes = if (card is MeetingCard && endTime != null && nowMillis >= endTime) {
                        (nowMillis - endTime) / 60000.0
                    } else {
                        -deltaMinutes - 30.0
                    }
                    val score = 100.0 / (1.0 + overdueMinutes / 30.0)
                    score.coerceAtLeast(0.0)
                }
            }
        }

        private fun staticBaseScore(card: BriefingCard): Double {
            return when (card) {
                is CommuteCard -> 450.0
                is WeatherCard -> 400.0
                is WeatherAlertCard -> 580.0
                is DestinationWeatherCard -> 390.0
                is MijiaCard -> 380.0
                is MijiaAbnormalCard -> 540.0
                is RainbowCard -> 350.0
                is SleepCard -> 340.0
                is MusicCard -> 320.0
                is NewsCard -> 300.0
                is ExpressCard -> 370.0
                is CarCard -> when (SmartCarAdvisor.assess(card.data, card.provider).condition) {
                    CarCondition.CRITICAL -> 560.0
                    CarCondition.WARNING -> 470.0
                    else -> 360.0
                }
                else -> 350.0
            }
        }

        private fun priorityOf(card: BriefingCard): Double = when (card) {
            is TrainCard, is FlightCard -> 0.95
            is MeetingCard -> 0.90
            is CommuteCard -> 0.82
            is WeatherCard -> 0.75
            is WeatherAlertCard -> 0.95
            is DestinationWeatherCard -> 0.84
            is ExpressCard -> 0.68
            is CarCard -> when (SmartCarAdvisor.assess(card.data, card.provider).condition) {
                CarCondition.CRITICAL -> 0.92
                CarCondition.WARNING -> 0.78
                CarCondition.CHARGING -> 0.62
                CarCondition.NORMAL -> 0.58
            }
            is MijiaCard -> 0.66
            is MijiaAbnormalCard -> 0.88
            is SleepCard -> 0.62
            is MusicCard -> 0.56
            is NewsCard -> 0.50
            is RainbowCard -> 0.46
        }

        private fun timeWindowRelevance(card: BriefingCard, nowMillis: Long, slot: TimeSlot): Double {
            val eventStart = when (card) {
                is MeetingCard -> card.startTime
                is TrainCard -> card.depTime
                is FlightCard -> card.depTime
                is DestinationWeatherCard -> card.travelTime
                else -> null
            }
            if (eventStart != null) {
                val deltaMinutes = (eventStart - nowMillis) / 60000.0
                if (card is MeetingCard && nowMillis >= card.startTime && nowMillis < card.endTime) {
                    return 1.0
                }
                return when {
                    deltaMinutes in -30.0..120.0 -> 1.0 - min(abs(deltaMinutes), 120.0) / 120.0 * 0.45
                    deltaMinutes > 120.0 -> maxOf(0.15, 0.55 / (1.0 + (deltaMinutes - 120.0) / 240.0))
                    else -> 0.0
                }
            }
            return when (card) {
                is CommuteCard -> when (slot) {
                    TimeSlot.MORNING -> 1.0
                    TimeSlot.AFTERNOON -> 0.65
                    TimeSlot.NIGHT -> 0.15
                }
                is WeatherCard -> when (slot) {
                    TimeSlot.MORNING, TimeSlot.AFTERNOON -> 1.0
                    TimeSlot.NIGHT -> 0.4
                }
                is WeatherAlertCard -> 1.0
                is SleepCard -> when (slot) {
                    TimeSlot.MORNING -> 1.0
                    TimeSlot.AFTERNOON -> 0.2
                    TimeSlot.NIGHT -> 0.7
                }
                is MusicCard -> when (slot) {
                    TimeSlot.MORNING -> 0.9
                    TimeSlot.AFTERNOON -> 0.35
                    TimeSlot.NIGHT -> 0.85
                }
                is NewsCard -> when (slot) {
                    TimeSlot.MORNING -> 0.8
                    TimeSlot.AFTERNOON -> 0.7
                    TimeSlot.NIGHT -> 0.6
                }
                is MijiaCard -> when (slot) {
                    TimeSlot.MORNING -> 0.7
                    TimeSlot.AFTERNOON -> 0.55
                    TimeSlot.NIGHT -> 0.8
                }
                is MijiaAbnormalCard -> 0.95
                is RainbowCard -> when (slot) {
                    TimeSlot.MORNING -> 0.45
                    TimeSlot.AFTERNOON -> 0.85
                    TimeSlot.NIGHT -> 0.65
                }
                is ExpressCard -> when (slot) {
                    TimeSlot.MORNING -> 0.7
                    TimeSlot.AFTERNOON -> 0.75
                    TimeSlot.NIGHT -> 0.5
                }
                is CarCard -> when (slot) {
                    TimeSlot.MORNING -> 0.65
                    TimeSlot.AFTERNOON -> 0.6
                    TimeSlot.NIGHT -> 0.55
                }
                else -> 0.5
            }
        }

        private fun contextRelevance(card: BriefingCard, slot: TimeSlot): Double {
            return when (slot) {
                TimeSlot.MORNING -> when (card) {
                    is SleepCard, is WeatherCard, is WeatherAlertCard, is CommuteCard, is MeetingCard,
                    is TrainCard, is FlightCard, is DestinationWeatherCard -> 1.0
                    is NewsCard -> 0.8
                    is MusicCard -> 0.75
                    is MijiaCard -> 0.7
                    is MijiaAbnormalCard -> 0.95
                    is ExpressCard -> 0.65
                    is CarCard -> 0.6
                    is RainbowCard -> 0.55
                }
                TimeSlot.AFTERNOON -> when (card) {
                    is CommuteCard, is MeetingCard, is TrainCard, is FlightCard, is DestinationWeatherCard, is NewsCard -> 1.0
                    is WeatherCard -> 0.85
                    is WeatherAlertCard -> 1.0
                    is RainbowCard -> 0.8
                    is MijiaCard -> 0.75
                    is MijiaAbnormalCard -> 0.95
                    is ExpressCard -> 0.75
                    is CarCard -> 0.6
                    is MusicCard -> 0.7
                    is SleepCard -> 0.35
                }
                TimeSlot.NIGHT -> when (card) {
                    is SleepCard, is MusicCard -> 1.0
                    is MijiaCard -> 0.85
                    is MijiaAbnormalCard -> 0.95
                    is ExpressCard -> 0.55
                    is NewsCard -> 0.8
                    is MeetingCard, is TrainCard, is FlightCard -> 0.75
                    is DestinationWeatherCard -> 0.85
                    is RainbowCard -> 0.7
                    is WeatherCard -> 0.6
                    is WeatherAlertCard -> 1.0
                    is CarCard -> 0.55
                    is CommuteCard -> 0.35
                }
            }
        }

        private fun isEventCard(card: BriefingCard): Boolean =
            card is MeetingCard || card is TrainCard || card is FlightCard || card is DestinationWeatherCard

        private fun interestKey(card: BriefingCard): String = when (card) {
            is MeetingCard -> "meeting"
            is TrainCard, is FlightCard -> "travel"
            is CommuteCard -> "commute"
            is WeatherCard -> "weather"
            is WeatherAlertCard -> "weather"
            is DestinationWeatherCard -> "travel"
            is SleepCard -> "sleep"
            is MijiaCard -> "mijia"
            is MijiaAbnormalCard -> "mijia"
            is MusicCard -> "music"
            is NewsCard -> "news"
            is ExpressCard -> "express"
            is CarCard -> "car"
            is RainbowCard -> "activity"
        }

        private fun categoryGroup(card: BriefingCard): String = when (card) {
            is MeetingCard, is TrainCard, is FlightCard -> "schedule"
            is SleepCard, is RainbowCard -> "wellness"
            is WeatherCard -> "weather"
            is WeatherAlertCard -> "weather"
            is DestinationWeatherCard -> "travel"
            is CommuteCard -> "commute"
            is MijiaCard -> "home"
            is MijiaAbnormalCard -> "home"
            is ExpressCard -> "home"
            is CarCard -> "car"
            is MusicCard, is NewsCard -> "media"
        }

        private fun diversify(items: List<ScoredCard>): List<ScoredCard> {
            val result = items.toMutableList()
            var index = 1
            while (index < result.size) {
                if (result[index].group == result[index - 1].group) {
                    val swapIndex = (index + 1 until result.size).firstOrNull { candidate ->
                        result[candidate].group != result[index].group &&
                            result[index - 1].score - result[candidate].score <= DIVERSITY_SCORE_WINDOW
                    }
                    if (swapIndex != null) {
                        val moved = result.removeAt(swapIndex)
                        result.add(index, moved)
                    }
                }
                index++
            }
            return result
        }

        private data class ScoredCard(
            val card: BriefingCard,
            val score: Double,
            val index: Int,
            val group: String,
        )
    }
}
