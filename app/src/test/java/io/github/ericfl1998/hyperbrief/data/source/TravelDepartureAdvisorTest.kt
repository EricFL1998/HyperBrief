package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CommuteData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TravelDepartureAdvisorTest {

    private val dep = 1797672360000L

    @Test
    fun `没有地图通勤数据时不生成出发建议`() {
        assertNull(TravelDepartureAdvisor.advise(dep, isFlight = false, commutes = emptyList()))
        assertNull(TravelDepartureAdvisor.advise(dep, isFlight = true, commutes = emptyList()))
        assertNull(TravelDepartureAdvisor.advise(0L, isFlight = false, commutes = emptyList()))
    }

    @Test
    fun `结合高德通勤耗时和缓行路况计算从当前位置出发时间`() {
        val advice = TravelDepartureAdvisor.advise(
            dep, isFlight = false,
            commutes = listOf(CommuteData(durationMinutes = 28, routeName = "家 → 公司", condition = "缓行"))
        )!!
        assertEquals(28, advice.commuteMinutes)
        assertEquals(8, advice.trafficBufferMinutes)
        assertEquals(dep - (25 + 28 + 8) * 60_000L, advice.leaveByTime)
    }

    @Test
    fun `有地点的日程根据地图通勤时间计算建议出发时间`() {
        val start = 1797677400000L
        val advice = TravelDepartureAdvisor.adviseForEvent(
            start,
            listOf(CommuteData(durationMinutes = 28, condition = "缓行"))
        )!!
        assertEquals(start - (5 + 28 + 8) * 60_000L, advice.leaveByTime)
        assertEquals(28, advice.commuteMinutes)
    }

    @Test
    fun `航班预留更多值机时间且拥堵路况增加缓冲`() {
        val smooth = TravelDepartureAdvisor.advise(
            dep, isFlight = true,
            commutes = listOf(CommuteData(durationMinutes = 35, condition = "畅通"))
        )!!
        val jam = TravelDepartureAdvisor.advise(
            dep, isFlight = true,
            commutes = listOf(CommuteData(durationMinutes = 35, condition = "拥堵"))
        )!!
        assertEquals(15, jam.trafficBufferMinutes)
        assertTrue(jam.leaveByTime < smooth.leaveByTime)
        assertEquals(dep - (120 + 35 + 15) * 60_000L, jam.leaveByTime)
    }
}
