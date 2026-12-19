package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.MusicCard
import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import io.github.ericfl1998.hyperbrief.data.model.WorkoutRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class WorkoutDataTest {

    @Test
    fun `parses xiaomi sport report row`() {
        val value = """{"calories":437,"distance":7721,"duration":4589,"end_time":1796301029,"sport_type":1,"start_time":1796296402,"steps":10038,"avg_hrm":145}"""
        val record = parseWorkoutValue("outdoor_running", value, rowTime = 1796296402)
        assertNotNull(record)
        requireNotNull(record)
        assertEquals("户外跑步", record.displayName)
        assertEquals(1796296402000L, record.startTime)
        assertEquals(1796301029000L, record.endTime)
        assertEquals(76, record.durationMinutes)
        assertEquals(437, record.calories)
        assertEquals(7721, record.distanceMeters)
        assertEquals(10038, record.steps)
        assertEquals(145, record.avgHeartRate)
    }

    @Test
    fun `invalid workout rows are ignored`() {
        assertNull(parseWorkoutValue("outdoor_running", null))
        assertNull(parseWorkoutValue("outdoor_running", """{"duration":0}"""))
        assertNull(parseWorkoutValue("outdoor_running", "not-json"))
    }

    @Test
    fun `workout codec round trips and normalizes seconds timestamps`() {
        val record = WorkoutRecord(
            sportKey = "indoor_running",
            displayName = "室内跑步",
            startTime = 1796210341000L,
            endTime = 1796212870000L,
            durationMinutes = 42,
            calories = 184,
            distanceMeters = 3440,
            steps = 5578,
            avgHeartRate = 140,
            provider = HealthProvider.XIAOMI
        )
        val decoded = WorkoutRecordCodec.decode(WorkoutRecordCodec.encode(record))
        assertEquals(record, decoded)
        val fromSeconds = """{"sportKey":"outdoor_walking","displayName":"户外步行","startTime":1795180966,"durationMinutes":30,"provider":"xiaomi"}"""
        val parsed = WorkoutRecordCodec.decode(fromSeconds)
        assertEquals(1795180966000L, parsed?.startTime)
        assertEquals(30, parsed?.durationMinutes)
    }

    @Test
    fun `workout fact and recent workout combination appear in situation prompt`() {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.of(2026, 12, 19, 20, 0).atZone(zone).toInstant().toEpochMilli()
        val start = now - 90 * 60_000L
        val end = now - 30 * 60_000L
        val workout = WorkoutRecord(
            sportKey = "outdoor_running",
            displayName = "户外跑步",
            startTime = start,
            endTime = end,
            durationMinutes = 60,
            calories = 420,
            distanceMeters = 7000
        )
        val situation = BriefingSituation.from(
            cards = listOf<BriefingCard>(MusicCard(data = MusicRecommendData(songTitle = "歌"))),
            now = now,
            latestWorkout = workout
        )
        val prompt = situation.promptText(now)
        assertTrue(prompt.contains("最近运动（仅作分析背景"))
        assertTrue(prompt.contains("户外跑步"))
        assertTrue(prompt.contains("60 分钟"))
        assertTrue(situation.combinationSignals.any { it.contains("刚运动完") && it.contains("不要生成运动卡片") })
        val aiPrompt = BriefingAiPlanner.buildCardPrompt(
            listOf(MusicCard(data = MusicRecommendData(songTitle = "歌"))), 0, io.github.ericfl1998.hyperbrief.data.model.TimeSlot.NIGHT, now, situation
        )
        assertTrue(aiPrompt.contains("最近运动"))
        assertTrue(aiPrompt.contains("lastWorkout"))
    }
}
