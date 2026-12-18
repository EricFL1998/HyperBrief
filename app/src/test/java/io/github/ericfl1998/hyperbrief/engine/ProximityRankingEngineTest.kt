package io.github.ericfl1998.hyperbrief.engine

import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.FlightCard
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.data.model.TrainCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import io.github.ericfl1998.hyperbrief.data.model.SleepCard
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProximityRankingEngineTest {
    private val engine = ProximityRankingEngine()

    @Test
    fun `早晨08点45分，距离09点30分会议仅45分，距离14点30分高铁5小时，会议必须排在高铁前面`() {
        val now = 1730767500000L // 08:45
        val meeting = MeetingCard(id = "m1", title = "架构会", startTime = 1730770200000L) // 09:30 (+45m)
        val train = TrainCard(id = "t1", trainNo = "G1234", depTime = 1730788200000L) // 14:30 (+345m)

        val ranked = engine.rankCards(listOf(train, meeting), now)
        assertEquals("m1", ranked[0].id) // 会议第一
        assertEquals("t1", ranked[1].id) // 高铁第二
    }

    @Test
    fun `中午12点30分，早会已结束，距离14点30分高铁仅2小时，高铁必须跃升至第一位`() {
        val now = 1730781000000L // 12:30
        val meeting = MeetingCard(id = "m1", title = "架构会", startTime = 1730770200000L) // 09:30 (已过3小时)
        val train = TrainCard(id = "t1", trainNo = "G1234", depTime = 1730788200000L) // 14:30 (+120m)

        val ranked = engine.rankCards(listOf(meeting, train), now)
        assertEquals("t1", ranked[0].id) // 高铁跃升第一
    }

    @Test
    fun `2小时内临近航班优先级高于远期会议`() {
        val now = 1000000000000L
        val flight = FlightCard(id = "f1", flightNo = "MU5101", depTime = now + 60 * 60 * 1000L) // +60m
        val farMeeting = MeetingCard(id = "m2", title = "远期规划会", startTime = now + 300 * 60 * 1000L) // +300m

        val ranked = engine.rankCards(listOf(farMeeting, flight), now)
        assertEquals("f1", ranked[0].id)
        assertEquals("m2", ranked[1].id)
    }

    @Test
    fun `同在2小时内的两起事件，更近的事件绝对排在更前面`() {
        val now = 1000000000000L
        val flight = FlightCard(id = "f1", flightNo = "MU5101", depTime = now + 30 * 60 * 1000L) // +30m
        val train = TrainCard(id = "t1", trainNo = "G1234", depTime = now + 60 * 60 * 1000L) // +60m

        val ranked = engine.rankCards(listOf(train, flight), now)
        assertEquals("f1", ranked[0].id)
        assertEquals("t1", ranked[1].id)
    }

    @Test
    fun `过期超过30分钟的事件严重降权，排在基础静态卡片之后`() {
        val now = 1000000000000L
        val expiredTrain = TrainCard(id = "t_old", trainNo = "G9999", depTime = now - 60 * 60 * 1000L) // -60m
        val weather = WeatherCard(id = "weather")

        val ranked = engine.rankCards(listOf(expiredTrain, weather), now)
        assertEquals("weather", ranked[0].id)
        assertEquals("t_old", ranked[1].id)
    }

    @Test
    fun `进行中事件（负30分钟以内）维持较高权重排在远期与静态卡片之前`() {
        val now = 1000000000000L
        val ongoingMeeting = MeetingCard(id = "m_ongoing", title = "正在进行的会议", startTime = now - 15 * 60 * 1000L) // -15m
        val weather = WeatherCard(id = "weather")
        val expiredFlight = FlightCard(id = "f_exp", flightNo = "CA001", depTime = now - 90 * 60 * 1000L) // -90m

        val ranked = engine.rankCards(listOf(expiredFlight, weather, ongoingMeeting), now)
        assertEquals("m_ongoing", ranked[0].id)
        assertEquals("weather", ranked[1].id)
        assertEquals("f_exp", ranked[2].id)
    }

    @Test
    fun `混合卡片动态重排顺序验证`() {
        val now = 1000000000000L
        val imminentMeeting = MeetingCard(id = "m_imm", title = "15分钟后会议", startTime = now + 15 * 60 * 1000L) // +15m
        val commute = CommuteCard(id = "commute")
        val weather = WeatherCard(id = "weather")
        val expiredTrain = TrainCard(id = "t_exp", trainNo = "G001", depTime = now - 120 * 60 * 1000L) // -120m

        val ranked = engine.rankCards(listOf(expiredTrain, weather, commute, imminentMeeting), now)
        assertEquals("m_imm", ranked[0].id)
        assertEquals("commute", ranked[1].id)
        assertEquals("weather", ranked[2].id)
        assertEquals("t_exp", ranked[3].id)
    }

    @Test
    fun `分数相同时保持稳定排序`() {
        val now = 1000000000000L
        val w1 = WeatherCard(id = "w1")
        val w2 = WeatherCard(id = "w2")

        val ranked1 = engine.rankCards(listOf(w1, w2), now)
        assertEquals("w1", ranked1[0].id)
        assertEquals("w2", ranked1[1].id)

        val ranked2 = engine.rankCards(listOf(w2, w1), now)
        assertEquals("w2", ranked2[0].id)
        assertEquals("w1", ranked2[1].id)
    }

    @Test
    fun `远隔数天的远期日程衰减至当日通勤与天气之下`() {
        val now = 1000000000000L
        val farMeeting = MeetingCard(id = "far", title = "三天后的评审会", startTime = now + 72 * 60 * 60 * 1000L)
        val commute = CommuteCard(id = "commute")
        val weather = WeatherCard(id = "weather")

        val ranked = engine.rankCards(listOf(farMeeting, commute, weather), now)
        assertEquals("commute", ranked[0].id)
        assertEquals("weather", ranked[1].id)
        assertEquals("far", ranked[2].id)
    }

    @Test
    fun `会议虽已开始但未结束时应保持高优先级而非被判为过期`() {
        val now = 1000000000000L
        // 09:00 开始，10:30 结束；当前时间为 09:35（已开始 35 分钟但仍在进行中）
        val ongoingMeeting = MeetingCard(
            id = "m_running",
            title = "进行中的长会",
            startTime = now - 35 * 60 * 1000L,
            endTime = now + 55 * 60 * 1000L
        )
        val weather = WeatherCard(id = "weather")

        val ranked = engine.rankCards(listOf(weather, ongoingMeeting), now)
        assertEquals("进行中的会议必须保持置前", "m_running", ranked[0].id)
        assertTrue(engine.calculateScore(ongoingMeeting, now) > 900.0)
    }

    @Test
    fun `事件开始的瞬间得分应平滑过渡不存在断崖突变`() {
        val now = 1000000000000L
        val atStart = MeetingCard(id = "m0", title = "刚开始的会议", startTime = now, endTime = now + 60 * 60 * 1000L)
        val justBefore = MeetingCard(id = "m1", title = "即将开始的会议", startTime = now + 60 * 1000L, endTime = now + 61 * 60 * 1000L)

        val scoreAtStart = engine.calculateScore(atStart, now)
        val scoreJustBefore = engine.calculateScore(justBefore, now)

        assertTrue("开始前 1 分钟与刚开始的得分差应小于 60 分", Math.abs(scoreAtStart - scoreJustBefore) < 60.0)
    }

    @Test
    fun `三星兴趣权重会提升对应卡片的排序分数`() {
        val now = 1000000000000L
        val weather = WeatherCard(id = "weather")
        val base = engine.calculateScore(weather, now, TimeSlot.MORNING, emptyMap())
        val boosted = engine.calculateScore(weather, now, TimeSlot.MORNING, mapOf("weather" to 1.0))
        assertTrue("兴趣分应提升卡片得分", boosted > base)
    }

    @Test
    fun `情景相关性让睡眠卡在晨间得分高于午后`() {
        val now = 1000000000000L
        val sleep = SleepCard(id = "sleep")
        val morning = engine.calculateScore(sleep, now, TimeSlot.MORNING, emptyMap())
        val afternoon = engine.calculateScore(sleep, now, TimeSlot.AFTERNOON, emptyMap())
        assertTrue("晨间睡眠相关性应高于午后", morning > afternoon)
    }

    @Test
    fun `三星分组多样性不会破坏明显的高分排序`() {
        val now = 1000000000000L
        val meeting = MeetingCard(id = "m1", title = "即将开始", startTime = now + 10 * 60 * 1000L)
        val train = TrainCard(id = "t1", trainNo = "G1", depTime = now + 50 * 60 * 1000L)
        val weather = WeatherCard(id = "weather")

        val ranked = engine.rankCards(listOf(weather, train, meeting), now, TimeSlot.MORNING)
        assertEquals("m1", ranked[0].id)
        assertEquals("t1", ranked[1].id)
        assertEquals("weather", ranked[2].id)
    }
}
