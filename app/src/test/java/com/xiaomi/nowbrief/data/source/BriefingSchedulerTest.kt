package com.xiaomi.nowbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class BriefingSchedulerTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun `设定时间晚于当前时间时安排在今天`() {
        // 2024-11-05 06:00:00 +08:00
        val now = java.time.LocalDateTime.of(2024, 11, 5, 6, 0)
            .atZone(zone).toInstant().toEpochMilli()

        val trigger = BriefingScheduler.nextTriggerAt("07:00", now, zone)
        val expected = java.time.LocalDateTime.of(2024, 11, 5, 7, 0)
            .atZone(zone).toInstant().toEpochMilli()
        assertEquals(expected, trigger)
    }

    @Test
    fun `设定时间已过时顺延到明天`() {
        val now = java.time.LocalDateTime.of(2024, 11, 5, 8, 0)
            .atZone(zone).toInstant().toEpochMilli()

        val trigger = BriefingScheduler.nextTriggerAt("07:00", now, zone)
        val expected = java.time.LocalDateTime.of(2024, 11, 6, 7, 0)
            .atZone(zone).toInstant().toEpochMilli()
        assertEquals(expected, trigger)
    }

    @Test
    fun `非法时间字符串返回 null 而不是崩溃`() {
        assertNull(BriefingScheduler.nextTriggerAt("25:00", 0L, zone))
        assertNull(BriefingScheduler.nextTriggerAt("07:99", 0L, zone))
        assertNull(BriefingScheduler.nextTriggerAt("oops", 0L, zone))
    }

    @Test
    fun `时段解析支持合法值并拒绝越界值`() {
        assertEquals(7 * 60, BriefingPreferences.parseTimeOrDefault("07:00", -1))
        assertEquals(17 * 60 + 30, BriefingPreferences.parseTimeOrDefault("17:30", -1))
        assertEquals(-1, BriefingPreferences.parseTimeOrDefault("24:00", -1))
        assertEquals(-1, BriefingPreferences.parseTimeOrDefault("bad", -1))
    }

    @Test
    fun `醒来时间可以推导晨间简报时间`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val wake = java.time.LocalDateTime.of(2024, 11, 5, 6, 40).atZone(zone).toInstant().toEpochMilli()
        val now = java.time.LocalDateTime.of(2024, 11, 5, 8, 0).atZone(zone).toInstant().toEpochMilli()

        assertEquals("06:55", BedtimeProvider.suggestMorning(wake, now, "07:00", zone))
    }

    @Test
    fun `非今天的醒来时间或异常时段回退到默认时间`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val yesterdayWake = java.time.LocalDateTime.of(2024, 11, 4, 6, 40).atZone(zone).toInstant().toEpochMilli()
        val now = java.time.LocalDateTime.of(2024, 11, 5, 8, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals("07:00", BedtimeProvider.suggestMorning(yesterdayWake, now, "07:00", zone))

        val afternoonWake = java.time.LocalDateTime.of(2024, 11, 5, 13, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals("07:00", BedtimeProvider.suggestMorning(afternoonWake, now, "07:00", zone))
        assertEquals("07:00", BedtimeProvider.suggestMorning(0L, now, "07:00", zone))
    }

    @Test
    fun `音色预设映射到不同的语速与音高`() {
        val jasmine = SpeechVoiceProfiles.of("茉莉")
        val sweet = SpeechVoiceProfiles.of("甜美女声")
        val teen = SpeechVoiceProfiles.of("青涩少年")

        assertTrue(sweet.pitch > jasmine.pitch)
        assertTrue(teen.pitch < jasmine.pitch)
        assertEquals(1.0f, SpeechVoiceProfiles.of("未知音色").rate, 0.001f)
    }
}
