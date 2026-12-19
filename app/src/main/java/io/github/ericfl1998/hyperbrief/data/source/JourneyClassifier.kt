package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.FlightCard
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.data.model.TrainCard

/**
 * 出行方式分类：驾车出行和乘飞机/火车出行的准备时间、优先级和提醒内容不同。
 */
internal enum class JourneyMode(val label: String) {
    DRIVE_COMMUTE("驾车通勤"),
    DRIVE_TO_EVENT("驾车前往日程"),
    DRIVE_TO_STATION("驾车前往车站/机场"),
    TRAIN("火车"),
    FLIGHT("航班")
}

internal object JourneyClassifier {
    private val STATION_KEYWORDS = listOf("机场", "车站", "火车站", "高铁站", "航站楼", "T2", "T3")

    fun of(card: BriefingCard): JourneyMode? = when (card) {
        is CommuteCard -> classifyCommute(card)
        is MeetingCard -> if (card.location.isNotBlank() || card.leaveByTime > 0L) JourneyMode.DRIVE_TO_EVENT else null
        is TrainCard -> JourneyMode.TRAIN
        is FlightCard -> JourneyMode.FLIGHT
        else -> null
    }

    fun isDriving(mode: JourneyMode?): Boolean =
        mode == JourneyMode.DRIVE_COMMUTE || mode == JourneyMode.DRIVE_TO_EVENT || mode == JourneyMode.DRIVE_TO_STATION

    fun requiresDriving(card: BriefingCard): Boolean = when (card) {
        is CommuteCard -> card.targetId.isNotBlank() && isDriving(classifyCommute(card))
        is MeetingCard -> isDriving(of(card))
        is TrainCard, is FlightCard -> false
        else -> false
    }

    fun prepMinutes(mode: JourneyMode): Int = when (mode) {
        JourneyMode.TRAIN -> TravelDepartureAdvisor.TRAIN_ARRIVE_BEFORE_MINUTES
        JourneyMode.FLIGHT -> TravelDepartureAdvisor.FLIGHT_ARRIVE_BEFORE_MINUTES
        JourneyMode.DRIVE_TO_EVENT -> TravelDepartureAdvisor.EVENT_ARRIVE_BEFORE_MINUTES
        JourneyMode.DRIVE_COMMUTE, JourneyMode.DRIVE_TO_STATION -> 0
    }

    fun prepLabel(mode: JourneyMode): String? = when (mode) {
        JourneyMode.TRAIN -> "建议至少提前 ${prepMinutes(mode)} 分钟到站"
        JourneyMode.FLIGHT -> "建议至少提前 ${prepMinutes(mode)} 分钟到机场"
        JourneyMode.DRIVE_TO_EVENT -> "按实时路况预留驾车时间"
        JourneyMode.DRIVE_COMMUTE -> null
        JourneyMode.DRIVE_TO_STATION -> "驾车到站/机场，需预留停车和进站时间"
    }

    private fun classifyCommute(card: CommuteCard): JourneyMode {
        val text = "${card.purpose} ${card.data.routeName} ${card.data.suggestion}"
        return when {
            card.targetId.startsWith("meeting_") -> JourneyMode.DRIVE_TO_EVENT
            card.targetId.startsWith("train_") || card.targetId.startsWith("flight_") ||
                STATION_KEYWORDS.any { text.contains(it, ignoreCase = true) } -> JourneyMode.DRIVE_TO_STATION
            else -> JourneyMode.DRIVE_COMMUTE
        }
    }
}
