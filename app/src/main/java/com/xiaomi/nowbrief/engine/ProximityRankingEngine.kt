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
            val (startTime, endTime) = when (card) {
                is MeetingCard -> Pair(card.startTime, card.endTime)
                is TrainCard -> Pair(card.depTime, card.arrTime)
                is FlightCard -> Pair(card.depTime, card.arrTime)
                else -> Pair(null, null)
            }

            if (startTime == null) {
                return getStaticCardScore(card)
            }

            val deltaMinutes = (startTime - nowMillis) / 60000.0

            return when {
                // 1. 临近 2 小时（120分钟）以内即将开始：极高紧迫度（900 ~ 1020），越近得分越高
                deltaMinutes in 0.0..120.0 -> {
                    900.0 + (120.0 - deltaMinutes)
                }

                // 2. 即将发生但超过 2 小时：随时间距离平滑衰减
                // 当天后续日程（2~10小时）保持在 500 ~ 900；
                // 远期日程（>12小时或数天后）平滑衰减至 200 ~ 400，不会挤占晨间天气(400)与通勤(450)等当日基准卡片
                deltaMinutes > 120.0 -> {
                    val decay = 700.0 / (1.0 + (deltaMinutes - 120.0) / 240.0)
                    200.0 + decay
                }

                // 3. 正在进行中的日程：
                // 对于 MeetingCard，以 startTime..endTime 为准；在会议期间平滑保持在 900 ~ 980
                card is MeetingCard && nowMillis < endTime!! -> {
                    val totalDuration = (endTime - startTime).coerceAtLeast(60000L).toDouble()
                    val progress = ((nowMillis - startTime).toDouble() / totalDuration).coerceIn(0.0, 1.0)
                    980.0 - progress * 80.0
                }

                // 4. 事件已过开始时间但处于缓冲区（30分钟以内）：
                // 从 900 平滑过渡到 750（消除 ΔT=0 处的突变悬崖）
                deltaMinutes >= -30.0 -> {
                    750.0 + (deltaMinutes + 30.0) * 5.0
                }

                // 5. 已结束/过期超过 30 分钟：大幅降权（<= 100），排在常规卡片之后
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
