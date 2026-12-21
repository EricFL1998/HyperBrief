package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.DestinationWeatherCard
import io.github.ericfl1998.hyperbrief.data.model.FlightCard
import io.github.ericfl1998.hyperbrief.data.model.SleepCard
import io.github.ericfl1998.hyperbrief.data.model.TrainCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherAlertCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

internal fun formatClock(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(CLOCK_FORMAT)

internal object BriefingPriority {
    const val URGENT_LEAD_MS = BriefingDecisionPolicy.URGENT_LEAVE_MINUTES * 60_000L

    /**
     * 快要出发的出行/日程：对应通勤卡排第一，目标卡紧随其后，其余保持原顺序。
     */
    /**
     * LLM 已决定最终顺序时直接采用；只有没有模型结果时才使用确定性兜底排序。
     */
    fun finalize(aiCards: List<BriefingCard>?, fallbackCards: List<BriefingCard>, now: Long): List<BriefingCard> =
        deferFarTravel(aiCards ?: prioritize(fallbackCards, now), now)

    private fun deferFarTravel(cards: List<BriefingCard>, now: Long): List<BriefingCard> {
        val far = cards.filter { isFarTravel(it, now) }
        if (far.isEmpty() || far.size == cards.size) return cards
        return cards.filterNot { isFarTravel(it, now) } + far
    }

    private fun isFarTravel(card: BriefingCard, now: Long): Boolean = when (card) {
        is TrainCard -> card.depTime - now > FAR_TRAVEL_THRESHOLD_MS
        is FlightCard -> card.depTime - now > FAR_TRAVEL_THRESHOLD_MS
        is DestinationWeatherCard -> card.travelTime - now > FAR_TRAVEL_THRESHOLD_MS
        else -> false
    }

    private const val FAR_TRAVEL_THRESHOLD_MS = 3 * 24 * 60 * 60 * 1000L

    fun prioritize(cards: List<BriefingCard>, now: Long): List<BriefingCard> {
        val morningOrdered = morningOrder(cards, now)
        val urgent = morningOrdered.filterIsInstance<CommuteCard>()
            .filter {
                it.targetId.isNotBlank() && it.leaveByTime > 0L && it.targetTime > now &&
                    now >= it.leaveByTime - URGENT_LEAD_MS
            }
            .sortedWith(compareBy<CommuteCard> { it.targetTime }.thenBy { it.leaveByTime })
        if (urgent.isEmpty()) return morningOrdered
        val result = mutableListOf<BriefingCard>()
        val used = mutableSetOf<String>()
        urgent.forEach { commute ->
            if (used.add(commute.id)) result.add(commute)
            morningOrdered.firstOrNull { it.id == commute.targetId && it.id !in used }?.let {
                used.add(it.id)
                result.add(it)
            }
        }
        morningOrdered.forEach { if (used.add(it.id)) result.add(it) }
        return result
    }

    /**
     * 早起优先：睡眠 → 天气 → 工作日去单位通勤 → 其余保持原顺序。
     */
    private fun morningOrder(cards: List<BriefingCard>, now: Long): List<BriefingCard> {
        val local = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        if (local.hour !in BriefingDecisionPolicy.MORNING_FIRST_HOUR..BriefingDecisionPolicy.MORNING_LAST_HOUR) return cards
        val workday = local.dayOfWeek != DayOfWeek.SATURDAY && local.dayOfWeek != DayOfWeek.SUNDAY
        val result = mutableListOf<BriefingCard>()
        val used = mutableSetOf<String>()
        cards.filterIsInstance<WeatherAlertCard>().firstOrNull()?.let {
            if (used.add(it.id)) result.add(it)
        }
        cards.filterIsInstance<SleepCard>().firstOrNull()?.let {
            if (used.add(it.id)) result.add(it)
        }
        cards.filterIsInstance<WeatherCard>().firstOrNull()?.let {
            if (used.add(it.id)) result.add(it)
        }
        if (workday) {
            cards.filterIsInstance<CommuteCard>().firstOrNull { it.isWorkCommute(workdayMorning = true) }?.let {
                if (used.add(it.id)) result.add(it)
            }
        }
        cards.forEach { if (used.add(it.id)) result.add(it) }
        return result
    }
}
