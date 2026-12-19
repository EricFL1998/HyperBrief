package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartCarAdvisorTest {

    @Test
    fun `critical low battery is flagged and spoken`() {
        val data = CarData(batteryPercent = 8, remainingRangeKm = 30, model = "YU7")
        val assessment = SmartCarAdvisor.assess(data)
        assertEquals(CarCondition.CRITICAL, assessment.condition)
        assertEquals(CarFocus.BATTERY, assessment.focus)
        assertTrue(assessment.urgent)
        assertTrue(assessment.headline.contains("8%"))
        val spoken = SmartCarAdvisor.spoken(data).orEmpty()
        assertTrue(spoken.contains("仅剩 8%"))
        assertTrue(spoken.contains("尽快充电"))
    }

    @Test
    fun `low battery is a warning but charging suppresses it`() {
        val low = CarData(batteryPercent = 15, remainingRangeKm = 60)
        assertEquals(CarCondition.WARNING, SmartCarAdvisor.assess(low).condition)

        val charging = low.copy(chargeState = 1)
        val assessment = SmartCarAdvisor.assess(charging)
        assertEquals(CarCondition.CHARGING, assessment.condition)
        assertEquals("充电中", assessment.badge)
    }

    @Test
    fun `low range triggers warning even with healthy battery`() {
        val data = CarData(batteryPercent = 60, remainingRangeKm = 30)
        val assessment = SmartCarAdvisor.assess(data)
        assertEquals(CarCondition.WARNING, assessment.condition)
        assertEquals(CarFocus.RANGE, assessment.focus)
        assertTrue(assessment.headline.contains("30"))
    }

    @Test
    fun `normal car produces healthy summary`() {
        val data = CarData(
            model = "YU7 Max",
            batteryPercent = 68,
            remainingRangeKm = 350,
            totalMileageKm = 12000.0
        )
        val assessment = SmartCarAdvisor.assess(data)
        assertEquals(CarCondition.NORMAL, assessment.condition)
        assertEquals("状态良好", assessment.badge)
        assertTrue(assessment.headline.contains("68%"))
        assertTrue(assessment.headline.contains("350"))
        assertTrue(assessment.suggestion.contains("12000"))
    }

    @Test
    fun `low tire pressure becomes warning with tire focus`() {
        val data = CarData(
            model = "汉EV",
            batteryPercent = 68,
            remainingRangeKm = 350,
            frontLeftTireKpa = 240,
            frontRightTireKpa = 190,
            rearLeftTireKpa = 240,
            rearRightTireKpa = 240
        )
        val assessment = SmartCarAdvisor.assess(data, CarProvider.BYD)
        assertEquals(CarCondition.WARNING, assessment.condition)
        assertEquals(CarFocus.TIRE, assessment.focus)
        assertEquals("胎压异常", assessment.badge)
        assertTrue(assessment.headline.contains("右前轮"))
        assertTrue(assessment.headline.contains("1.9 bar"))
        assertTrue(assessment.alerts.any { it.contains("胎压") })
        val spoken = SmartCarAdvisor.spoken(data, CarProvider.BYD).orEmpty()
        assertTrue(spoken.contains("右前轮"))
        assertTrue(spoken.contains("胎压"))
    }

    @Test
    fun `critical tire pressure is urgent`() {
        val data = CarData(
            model = "汉EV",
            batteryPercent = 68,
            rearLeftTireKpa = 150
        )
        val assessment = SmartCarAdvisor.assess(data)
        assertEquals(CarCondition.CRITICAL, assessment.condition)
        assertEquals(CarFocus.TIRE, assessment.focus)
        assertTrue(assessment.urgent)
        assertTrue(assessment.headline.contains("严重偏低"))
    }

    @Test
    fun `byd normal suggestion uses byd app name`() {
        val data = CarData(model = "汉EV", batteryPercent = 68, remainingRangeKm = 350)
        val assessment = SmartCarAdvisor.assess(data, CarProvider.BYD)
        assertTrue(assessment.suggestion.contains("比亚迪王朝"))
    }

    @Test
    fun `extreme inside temperature becomes a warning`() {
        val hot = CarData(batteryPercent = 70, insideTempC = 52.0)
        val assessment = SmartCarAdvisor.assess(hot)
        assertEquals(CarCondition.WARNING, assessment.condition)
        assertEquals(CarFocus.TEMPERATURE, assessment.focus)
        assertEquals("温度提醒", assessment.badge)
        assertTrue(assessment.headline.contains("52"))
    }
}
