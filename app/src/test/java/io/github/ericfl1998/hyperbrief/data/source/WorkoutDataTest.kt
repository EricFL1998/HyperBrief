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
    fun `parses generic cursor workout fields for oppo and vivo`() {
        val values = mapOf(
            "start_time" to "1796296402",
            "end_time" to "1796301029",
            "duration" to "4589",
            "sport_type" to "1",
            "calories" to "437",
            "distance" to "7721",
            "avg_heart_rate" to "145"
        )
        val record = HealthCursorFields.workoutFromValues(values, HealthProvider.OPPO)
        assertNotNull(record)
        requireNotNull(record)
        assertEquals(HealthProvider.OPPO, record.provider)
        assertEquals(1796296402000L, record.startTime)
        assertEquals(76, record.durationMinutes)
        assertEquals(437, record.calories)
        assertEquals(7721, record.distanceMeters)
        assertEquals(145, record.avgHeartRate)

        val vivo = HealthCursorFields.workoutFromValues(
            mapOf(
                "sportName" to "户外骑行",
                "startTime" to "1796210341000",
                "totalDuration" to "2520",
                "totalCalories" to "310",
                "totalDistance" to "12000"
            ),
            HealthProvider.VIVO
        )
        assertEquals("户外骑行", vivo?.displayName)
        assertEquals(42, vivo?.durationMinutes)
        assertEquals(HealthProvider.VIVO, vivo?.provider)
    }

    @Test
    fun `generic workout model reader extracts reflection fields`() {
        val model = object {
            @Suppress("unused")
            fun getStartTime(): Long = 1796210341000L
            @Suppress("unused")
            fun getEndTime(): Long = 1796212870000L
            @Suppress("unused")
            fun getSportName(): String = "户外跑步"
            @Suppress("unused")
            fun getCalories(): Int = 260
            @Suppress("unused")
            fun getDistance(): Int = 5200
            @Suppress("unused")
            fun getAvgHeartRate(): Int = 150
        }
        val record = io.github.ericfl1998.hyperbrief.hook.WorkoutHookSupport.readModel(
            model, HealthProvider.SAMSUNG
        )
        assertNotNull(record)
        assertEquals("户外跑步", record?.displayName)
        assertEquals(42, record?.durationMinutes)
        assertEquals(260, record?.calories)
        assertEquals(HealthProvider.SAMSUNG, record?.provider)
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
        val aiPrompt = BriefingAiPlanner.buildPrompt(
            listOf(MusicCard(data = MusicRecommendData(songTitle = "歌"))),
            io.github.ericfl1998.hyperbrief.data.model.TimeSlot.NIGHT,
            now,
            situation = situation
        )
        assertTrue(aiPrompt.contains("最近运动"))
        assertTrue(aiPrompt.contains("lastWorkout"))
    }
}
