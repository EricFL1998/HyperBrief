package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val CLOCK_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

internal fun formatClock(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(CLOCK_FORMAT)

internal object BriefingPriority {
    const val URGENT_LEAD_MS = 30 * 60_000L

    /**
     * 快要出发的出行/日程：对应通勤卡排第一，目标卡紧随其后，其余保持原顺序。
     */
    /**
     * LLM 已决定最终顺序时直接采用；只有没有模型结果时才使用确定性兜底排序。
     */
    fun finalize(aiCards: List<BriefingCard>?, fallbackCards: List<BriefingCard>, now: Long): List<BriefingCard> =
        aiCards ?: prioritize(fallbackCards, now)

    fun prioritize(cards: List<BriefingCard>, now: Long): List<BriefingCard> {
        val urgent = cards.filterIsInstance<CommuteCard>()
            .filter {
                it.targetId.isNotBlank() && it.leaveByTime > 0L && it.targetTime > now &&
                    now >= it.leaveByTime - URGENT_LEAD_MS
            }
            .sortedWith(compareBy<CommuteCard> { it.targetTime }.thenBy { it.leaveByTime })
        if (urgent.isEmpty()) return cards
        val result = mutableListOf<BriefingCard>()
        val used = mutableSetOf<String>()
        urgent.forEach { commute ->
            if (used.add(commute.id)) result.add(commute)
            cards.firstOrNull { it.id == commute.targetId && it.id !in used }?.let {
                used.add(it.id)
                result.add(it)
            }
        }
        cards.forEach { if (used.add(it.id)) result.add(it) }
        return result
    }
}
