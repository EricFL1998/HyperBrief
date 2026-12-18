package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingData
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteData
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import io.github.ericfl1998.hyperbrief.data.model.TrainCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class SmartNotificationPlannerTest {
    private val zone = ZoneId.systemDefault()
    private fun at(hour: Int, minute: Int): Long =
        LocalDateTime.of(2026, 12, 19, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `日程有地图出发建议时在出发前十分钟提醒并包含从家里出发`() {
        val start = at(18, 50)
        val leaveBy = at(18, 10)
        val commute = CommuteCard(
            id = "commute_meeting_m",
            data = CommuteData(durationMinutes = 28, routeName = "家 → 万象影城", condition = "缓行"),
            purpose = "前往万象影城",
            targetId = "m",
            targetTime = start,
            leaveByTime = leaveBy
        )
        val data = BriefingData(
            timeSlot = TimeSlot.AFTERNOON,
            cards = listOf(
                MeetingCard("m", "观看复仇者联盟5", start, start + 3600_000L, "万象影城", leaveByTime = leaveBy, commuteMinutes = 28, trafficCondition = "缓行"),
                commute
            )
        )
        val reminder = SmartNotificationPlanner.reminders(data, at(16, 0)).single()
        assertEquals(leaveBy - SmartNotificationPlanner.DEPARTURE_LEAD_MS, reminder.triggerAt)
        assertTrue(reminder.payload.title.contains("该出发了"))
        assertTrue(reminder.payload.title.contains("万象影城"))
        assertTrue(reminder.payload.summary.contains("从家里出发"))
        assertTrue(reminder.payload.summary.contains("路况缓行"))
        assertTrue(reminder.payload.summary.contains("观看复仇者联盟5"))
    }

    @Test
    fun `没有出发路线时在日程开始前十五分钟提醒`() {
        val start = at(15, 0)
        val data = BriefingData(
            timeSlot = TimeSlot.AFTERNOON,
            cards = listOf(MeetingCard("m", "产品评审会", start, start + 3600_000L, "5 号楼"))
        )
        val reminder = SmartNotificationPlanner.reminders(data, at(13, 0)).single()
        assertEquals(start - SmartNotificationPlanner.EVENT_LEAD_MS, reminder.triggerAt)
        assertEquals("日程提醒 · 产品评审会", reminder.payload.title)
        assertTrue(reminder.payload.summary.contains("15:00 开始"))
        assertTrue(reminder.payload.summary.contains("5 号楼"))
    }

    @Test
    fun `火车有出发建议时提前十分钟提醒并突出从家里出发`() {
        val dep = at(17, 26)
        val leaveBy = at(16, 25)
        val data = BriefingData(
            cards = listOf(
                TrainCard(
                    id = "t", trainNo = "TEST", depTime = dep,
                    fromStation = "奉化", toStation = "上海",
                    leaveByTime = leaveBy, commuteMinutes = 28, trafficCondition = "缓行"
                ),
                CommuteCard(
                    id = "commute_travel_TEST", data = CommuteData(28, "家 → 奉化站", "缓行"),
                    purpose = "前往奉化站", targetId = "t", targetTime = dep, leaveByTime = leaveBy
                )
            )
        )
        val reminder = SmartNotificationPlanner.reminders(data, at(15, 0)).single()
        assertEquals(leaveBy - SmartNotificationPlanner.DEPARTURE_LEAD_MS, reminder.triggerAt)
        assertEquals("该出发了 · 前往奉化站", reminder.payload.title)
        assertTrue(reminder.payload.summary.contains("从家里出发"))
        assertTrue(reminder.payload.summary.contains("TEST"))
    }

    @Test
    fun `到期提醒只返回一次并按到期窗口过滤`() {
        val start = at(15, 0)
        val data = BriefingData(
            cards = listOf(MeetingCard("m", "产品评审会", start, start + 3600_000L))
        )
        val trigger = start - SmartNotificationPlanner.EVENT_LEAD_MS
        assertNotNull(SmartNotificationPlanner.dueReminder(data, trigger, emptySet()))
        val reminder = SmartNotificationPlanner.dueReminder(data, trigger, emptySet())!!
        assertNull(SmartNotificationPlanner.dueReminder(data, trigger, setOf(reminder.key)))
        assertNull(SmartNotificationPlanner.dueReminder(data, start + 120_000L, emptySet()))
    }
}

class BriefingPriorityTest {
    @Test
    fun `快要出发时把目标通勤卡排第一目标出行卡排第二`() {
        val now = 1_000_000_000L
        val leaveBy = now + 5 * 60_000L
        val targetTime = now + 40 * 60_000L
        val weather = io.github.ericfl1998.hyperbrief.data.model.WeatherCard()
        val train = TrainCard(
            id = "train_TEST", trainNo = "TEST", depTime = targetTime,
            leaveByTime = leaveBy
        )
        val commute = CommuteCard(
            id = "commute_train_TEST", data = CommuteData(20, "家 → 奉化站", "畅通"),
            purpose = "前往奉化站", targetId = "train_TEST", targetTime = targetTime, leaveByTime = leaveBy
        )
        val ordered = BriefingPriority.prioritize(listOf(weather, train, commute), now)
        assertEquals(listOf(commute.id, train.id, weather.id), ordered.map { it.id })
    }

    @Test
    fun `距离出发还早时不强行调整顺序`() {
        val now = 1_000_000_000L
        val leaveBy = now + 3 * 60 * 60_000L
        val targetTime = now + 4 * 60 * 60_000L
        val train = TrainCard(id = "train_TEST", trainNo = "TEST", depTime = targetTime, leaveByTime = leaveBy)
        val commute = CommuteCard(
            id = "commute_train_TEST", data = CommuteData(20, "家 → 奉化站", "畅通"),
            targetId = "train_TEST", targetTime = targetTime, leaveByTime = leaveBy
        )
        val ordered = BriefingPriority.prioritize(listOf(train, commute), now)
        assertEquals(listOf(train.id, commute.id), ordered.map { it.id })
    }
}
