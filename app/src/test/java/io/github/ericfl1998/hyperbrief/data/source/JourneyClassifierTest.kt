package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyClassifierTest {

    @Test
    fun `commute cards distinguish driving commute event and station trips`() {
        assertEquals(
            JourneyMode.DRIVE_COMMUTE,
            JourneyClassifier.of(CommuteCard(data = CommuteData(routeName = "家 → 公司"), purpose = "去公司"))
        )
        assertEquals(
            JourneyMode.DRIVE_TO_EVENT,
            JourneyClassifier.of(CommuteCard(
                data = CommuteData(routeName = "家 → 会议中心"),
                targetId = "meeting_42_1"
            ))
        )
        assertEquals(
            JourneyMode.DRIVE_TO_STATION,
            JourneyClassifier.of(CommuteCard(
                data = CommuteData(routeName = "家 → 高铁站"),
                targetId = "train_G1",
                purpose = "前往高铁站"
            ))
        )
    }

    @Test
    fun `train and flight are not treated as driving`() {
        val train = TrainCard(id = "t", trainNo = "G1", depTime = 1_800_000_000_000L)
        val flight = FlightCard(id = "f", flightNo = "MU1", depTime = 1_800_000_000_000L)
        assertEquals(JourneyMode.TRAIN, JourneyClassifier.of(train))
        assertEquals(JourneyMode.FLIGHT, JourneyClassifier.of(flight))
        assertFalse(JourneyClassifier.requiresDriving(train))
        assertFalse(JourneyClassifier.requiresDriving(flight))
        assertEquals(25, JourneyClassifier.prepMinutes(JourneyMode.TRAIN))
        assertEquals(120, JourneyClassifier.prepMinutes(JourneyMode.FLIGHT))
        assertTrue(JourneyClassifier.prepLabel(JourneyMode.FLIGHT)!!.contains("120"))
    }

    @Test
    fun `pure train or flight does not trigger car climate but driving to station does`() {
        val now = 1_800_000_000_000L
        val train = TrainCard(id = "train_G1", trainNo = "G1", depTime = now + 60 * 60_000L)
        assertFalse(CarClimateAdvisor.needsCarSoon(listOf(train), now))

        val driveToStation = CommuteCard(
            id = "commute_travel",
            data = CommuteData(durationMinutes = 30, routeName = "家 → 高铁站"),
            targetId = "train_G1",
            targetTime = now + 60 * 60_000L,
            leaveByTime = now + 15 * 60_000L
        )
        assertTrue(CarClimateAdvisor.needsCarSoon(listOf(train, driveToStation), now))
    }

    @Test
    fun `scene prompt describes train flight and driving differently`() {
        val now = 1_800_000_000_000L
        val cards = listOf<BriefingCard>(
            CommuteCard(data = CommuteData(routeName = "家 → 公司", condition = "缓行"), purpose = "去公司", leaveByTime = now + 20 * 60_000L),
            TrainCard(id = "train_G1", trainNo = "G1", depTime = now + 90 * 60_000L, fromStation = "上海", toStation = "杭州", checkInGate = "3A"),
            FlightCard(id = "flight_MU1", flightNo = "MU1", depTime = now + 3 * 60 * 60_000L, depAirport = "虹桥", arrAirport = "北京", boardingGate = "B12")
        )
        val prompt = BriefingAiPlanner.buildCardPrompt(cards, 0, TimeSlot.MORNING, now)
        assertTrue(prompt.contains("驾车通勤"))
        assertTrue(prompt.contains("火车 G1"))
        assertTrue(prompt.contains("提前 25 分钟到站"))
        assertTrue(prompt.contains("航班 MU1"))
        assertTrue(prompt.contains("提前 120 分钟到机场"))
    }
}
