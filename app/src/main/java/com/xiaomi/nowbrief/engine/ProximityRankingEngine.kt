package com.xiaomi.nowbrief.engine

import com.xiaomi.nowbrief.data.model.BriefingCard
import com.xiaomi.nowbrief.data.model.CommuteCard
import com.xiaomi.nowbrief.data.model.FlightCard
import com.xiaomi.nowbrief.data.model.MeetingCard
import com.xiaomi.nowbrief.data.model.MijiaCard
import com.xiaomi.nowbrief.data.model.MusicCard
import com.xiaomi.nowbrief.data.model.NewsCard
import com.xiaomi.nowbrief.data.model.RainbowCard
import com.xiaomi.nowbrief.data.model.SleepCard
import com.xiaomi.nowbrief.data.model.TrainCard
import com.xiaomi.nowbrief.data.model.WeatherCard

class ProximityRankingEngine {

    fun rankCards(cards: List<BriefingCard>, nowMillis: Long): List<BriefingCard> {
        return Companion.rankCards(cards, nowMillis)
    }

    fun calculateScore(card: BriefingCard, nowMillis: Long): Double {
        return Companion.calculateScore(card, nowMillis)
    }

    companion object {
        fun rankCards(cards: List<BriefingCard>, nowMillis: Long): List<BriefingCard> {
            return cards.sortedByDescending { calculateScore(it, nowMillis) }
        }

        fun calculateScore(card: BriefingCard, nowMillis: Long): Double {
            val targetTime = when (card) {
                is MeetingCard -> card.startTime
                is TrainCard -> card.depTime
                is FlightCard -> card.depTime
                else -> null
            }

            if (targetTime == null) {
                return getStaticCardScore(card)
            }

            val deltaMinutes = (targetTime - nowMillis) / 60000.0

            return when {
                // 临近2小时以内：极高紧迫度（900 ~ 1020），越近得分越高
                deltaMinutes in 0.0..120.0 -> {
                    900.0 + (120.0 - deltaMinutes)
                }
                // 即将发生但超过2小时：随距离平滑衰减，保持在基准卡片与过期卡片之上（500 ~ 900）
                deltaMinutes > 120.0 -> {
                    500.0 + (400.0 / (1.0 + (deltaMinutes - 120.0) / 60.0))
                }
                // 刚刚开始或进行中（负30分钟以内）：维持活跃关注度（750 ~ 810）
                deltaMinutes >= -30.0 -> {
                    750.0 + (deltaMinutes + 30.0) * 2.0
                }
                // 已结束/过期超过30分钟：大幅降权（<= 100），排在常规卡片之后
                else -> {
                    val overdueMinutes = -deltaMinutes - 30.0
                    val score = 100.0 / (1.0 + overdueMinutes / 30.0)
                    score.coerceAtLeast(0.0)
                }
            }
        }

        private fun getStaticCardScore(card: BriefingCard): Double {
            return when (card) {
                is CommuteCard -> 450.0
                is WeatherCard -> 400.0
                is MijiaCard -> 380.0
                is RainbowCard -> 350.0
                is SleepCard -> 340.0
                is MusicCard -> 320.0
                is NewsCard -> 300.0
                else -> 350.0
            }
        }
    }
}
