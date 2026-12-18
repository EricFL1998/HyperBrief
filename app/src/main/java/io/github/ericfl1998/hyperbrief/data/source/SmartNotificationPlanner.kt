package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.BriefingData
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.FlightCard
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.data.model.TrainCard

internal data class SmartReminder(
    val key: String,
    val triggerAt: Long,
    val validUntil: Long,
    val payload: FocusNotificationPayload
)

internal object SmartNotificationPlanner {
    const val DEPARTURE_LEAD_MS = 10 * 60_000L
    const val EVENT_LEAD_MS = 15 * 60_000L
    const val DUE_WINDOW_MS = 60 * 60_000L

    fun reminders(data: BriefingData, now: Long): List<SmartReminder> {
        val result = mutableListOf<SmartReminder>()
        val targetedCommutes = data.cards.filterIsInstance<CommuteCard>().filter { it.targetId.isNotBlank() }
        data.cards.forEach { card ->
            when (card) {
                is MeetingCard -> if (card.startTime > now) {
                    meetingReminder(card, targetedCommutes.firstOrNull { it.targetId == card.id })?.let(result::add)
                }
                is TrainCard -> if (card.depTime > now) {
                    travelReminder(
                        id = card.id,
                        code = card.trainNo,
                        depTime = card.depTime,
                        from = card.fromStation,
                        to = card.toStation,
                        leaveByTime = card.leaveByTime,
                        commuteMinutes = card.commuteMinutes,
                        trafficCondition = card.trafficCondition,
                        extra = listOfNotNull(
                            card.checkInGate.takeIf { it.isNotBlank() }?.let { "检票口 $it" },
                            card.waitingRoom.takeIf { it.isNotBlank() }?.let { "候车室 $it" },
                            card.seat.takeIf { it.isNotBlank() }?.let { "座位 $it" }
                        ),
                        isFlight = false,
                        commute = targetedCommutes.firstOrNull { it.targetId == card.id }
                    )?.let(result::add)
                }
                is FlightCard -> if (card.depTime > now) {
                    travelReminder(
                        id = card.id,
                        code = card.flightNo,
                        depTime = card.depTime,
                        from = card.depAirport,
                        to = card.arrAirport,
                        leaveByTime = card.leaveByTime,
                        commuteMinutes = card.commuteMinutes,
                        trafficCondition = card.trafficCondition,
                        extra = listOfNotNull(
                            card.boardingGate.takeIf { it.isNotBlank() }?.let { "登机口 $it" },
                            card.counter.takeIf { it.isNotBlank() }?.let { "值机 $it" },
                            card.seat.takeIf { it.isNotBlank() }?.let { "座位 $it" }
                        ),
                        isFlight = true,
                        commute = targetedCommutes.firstOrNull { it.targetId == card.id }
                    )?.let(result::add)
                }
                else -> Unit
            }
        }
        return result.sortedBy { it.triggerAt }
    }

    fun dueReminder(data: BriefingData, now: Long, deliveredKeys: Set<String>): SmartReminder? =
        reminders(data, now)
            .filter { it.key !in deliveredKeys && now >= it.triggerAt && now <= it.validUntil }
            .minByOrNull { it.triggerAt }

    fun nextReminder(data: BriefingData, now: Long, deliveredKeys: Set<String>): SmartReminder? =
        reminders(data, now)
            .filter { it.key !in deliveredKeys && now <= it.validUntil }
            .minByOrNull { it.triggerAt }

    private fun meetingReminder(card: MeetingCard, commute: CommuteCard?): SmartReminder? {
        val key = "meeting:${card.id}:${card.startTime}"
        if (card.leaveByTime > 0L) {
            val triggerAt = card.leaveByTime - DEPARTURE_LEAD_MS
            val validUntil = minOf(card.startTime, triggerAt + DUE_WINDOW_MS)
            val purpose = commute?.purpose?.takeIf { it.isNotBlank() }
                ?: card.location.takeIf { it.isNotBlank() }?.let { "前往${it.take(16)}" }
                ?: card.title.take(18)
            val journey = listOfNotNull(
                commute?.data?.routeName?.takeIf { it.isNotBlank() },
                card.trafficCondition.takeIf { it.isNotBlank() }?.let { "路况$it" },
                card.commuteMinutes.takeIf { it > 0 }?.let { "约 $it 分钟" }
            ).joinToString("，")
            val summary = buildString {
                append("建议 ${formatClock(card.leaveByTime)} 从家里出发，${formatClock(card.startTime)} 开始「${card.title.take(20)}」")
                if (journey.isNotBlank()) append("，$journey")
            }
            val detail = if (card.location.isNotBlank()) "$summary，地点：${card.location.take(50)}" else summary
            return SmartReminder(
                key = key,
                triggerAt = triggerAt,
                validUntil = validUntil,
                payload = FocusNotificationPayload("该出发了 · $purpose", summary, "智能提醒", detail)
            )
        }
        val triggerAt = card.startTime - EVENT_LEAD_MS
        val validUntil = minOf(card.startTime, triggerAt + DUE_WINDOW_MS)
        val summary = buildString {
            append("${formatClock(card.startTime)} 开始")
            if (card.location.isNotBlank()) append("，地点：${card.location.take(36)}")
        }
        return SmartReminder(
            key = key,
            triggerAt = triggerAt,
            validUntil = validUntil,
            payload = FocusNotificationPayload(
                "日程提醒 · ${card.title.take(20)}",
                summary,
                "智能提醒",
                "$summary，记得提前安排。"
            )
        )
    }

    private fun travelReminder(
        id: String,
        code: String,
        depTime: Long,
        from: String,
        to: String,
        leaveByTime: Long,
        commuteMinutes: Int,
        trafficCondition: String,
        extra: List<String>,
        isFlight: Boolean,
        commute: CommuteCard?
    ): SmartReminder? {
        val route = listOf(from.trim(), to.trim()).filter { it.isNotBlank() }.joinToString("→")
        val key = "travel:$id:$depTime"
        if (leaveByTime > 0L) {
            val triggerAt = leaveByTime - DEPARTURE_LEAD_MS
            val validUntil = minOf(depTime, triggerAt + DUE_WINDOW_MS)
            val purpose = commute?.purpose?.takeIf { it.isNotBlank() }
                ?: "前往${from.ifBlank { if (isFlight) "机场" else "车站" }.take(16)}"
            val journey = listOfNotNull(
                commute?.data?.routeName?.takeIf { it.isNotBlank() },
                trafficCondition.takeIf { it.isNotBlank() }?.let { "路况$it" },
                commuteMinutes.takeIf { it > 0 }?.let { "约 $it 分钟" }
            ).joinToString("，")
            val summary = buildString {
                append("建议 ${formatClock(leaveByTime)} 从家里出发，${formatClock(depTime)} ${if (isFlight) "起飞" else "发车"} $code")
                if (route.isNotBlank()) append(" $route")
                if (journey.isNotBlank()) append("，$journey")
            }
            val detail = buildString {
                append(summary)
                if (extra.isNotEmpty()) append("，${extra.joinToString("，")}")
            }
            return SmartReminder(
                key = key,
                triggerAt = triggerAt,
                validUntil = validUntil,
                payload = FocusNotificationPayload("该出发了 · $purpose", summary, "智能提醒", detail)
            )
        }
        val prepMinutes = if (isFlight) TravelDepartureAdvisor.FLIGHT_ARRIVE_BEFORE_MINUTES else TravelDepartureAdvisor.TRAIN_ARRIVE_BEFORE_MINUTES
        val triggerAt = depTime - (prepMinutes + 10) * 60_000L
        val validUntil = minOf(depTime, triggerAt + DUE_WINDOW_MS)
        val summary = buildString {
            append("${formatClock(depTime)} ${if (isFlight) "起飞" else "发车"}")
            if (route.isNotBlank()) append(" $route")
            append("，请提前前往${if (isFlight) "机场" else "车站"}。")
        }
        return SmartReminder(
            key = key,
            triggerAt = triggerAt,
            validUntil = validUntil,
            payload = FocusNotificationPayload("出行提醒 · $code", summary, "智能提醒", summary)
        )
    }
}
