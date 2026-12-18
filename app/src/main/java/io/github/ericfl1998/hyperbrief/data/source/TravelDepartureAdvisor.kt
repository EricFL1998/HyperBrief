package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CommuteData
import kotlin.math.roundToInt

internal data class TravelDepartureAdvice(
    val leaveByTime: Long,
    val commuteMinutes: Int = 0,
    val trafficBufferMinutes: Int = 0,
    val trafficCondition: String = ""
)

/**
 * 结合高德通勤耗时与实时路况，反推从当前位置出发的建议时间。
 * 先按进站/值机预留时间计算最晚到达时刻，再扣除驾车耗时与路况缓冲。
 */
internal object TravelDepartureAdvisor {
    const val TRAIN_ARRIVE_BEFORE_MINUTES = 25
    const val FLIGHT_ARRIVE_BEFORE_MINUTES = 120
    const val EVENT_ARRIVE_BEFORE_MINUTES = 5

    fun advise(depTime: Long, isFlight: Boolean, commutes: List<CommuteData>): TravelDepartureAdvice? =
        adviseWithPrep(
            depTime,
            if (isFlight) FLIGHT_ARRIVE_BEFORE_MINUTES else TRAIN_ARRIVE_BEFORE_MINUTES,
            commutes
        )

    fun adviseForEvent(
        startTime: Long,
        commutes: List<CommuteData>,
        arriveBeforeMinutes: Int = EVENT_ARRIVE_BEFORE_MINUTES
    ): TravelDepartureAdvice? = adviseWithPrep(startTime, arriveBeforeMinutes, commutes)

    private fun adviseWithPrep(targetTime: Long, prepMinutes: Int, commutes: List<CommuteData>): TravelDepartureAdvice? {
        if (targetTime <= 0L) return null
        val commute = commutes.firstOrNull { it.durationMinutes > 0 } ?: return null
        val arriveByTime = targetTime - prepMinutes * 60_000L
        val buffer = trafficBufferMinutes(commute.condition, commute.durationMinutes)
        val leaveByTime = arriveByTime - (commute.durationMinutes + buffer) * 60_000L
        return TravelDepartureAdvice(
            leaveByTime = leaveByTime,
            commuteMinutes = commute.durationMinutes,
            trafficBufferMinutes = buffer,
            trafficCondition = commute.condition.trim()
        )
    }

    fun trafficBufferMinutes(condition: String, durationMinutes: Int): Int = when {
        condition.contains("拥堵") -> maxOf(15, (durationMinutes * 0.25).roundToInt())
        condition.contains("缓行") -> maxOf(8, (durationMinutes * 0.15).roundToInt())
        else -> maxOf(3, (durationMinutes * 0.10).roundToInt())
    }
}
