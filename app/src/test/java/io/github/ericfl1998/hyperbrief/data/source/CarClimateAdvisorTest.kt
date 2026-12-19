package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarCard
import io.github.ericfl1998.hyperbrief.data.model.CarClimateMode
import io.github.ericfl1998.hyperbrief.data.model.CarData
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CarClimateAdvisorTest {

    @Test
    fun `cold winter morning suggests preheating when car is needed`() {
        val data = CarData(batteryPercent = 70, insideTempC = 5.0, outsideTempC = -3.0)
        val request = CarClimateAdvisor.opportunity(data, ambientTempC = -5, needsCarSoon = true)
        assertNotNull(request)
        requireNotNull(request)
        assertEquals(CarClimateMode.HEAT, request.mode)
        assertEquals(22, request.targetTempC)
        assertEquals(-3, request.outsideTempC)
        assertEquals(5, request.insideTempC)
    }

    @Test
    fun `hot summer afternoon suggests precooling`() {
        val data = CarData(batteryPercent = 70, insideTempC = 42.0, outsideTempC = 34.0)
        val request = CarClimateAdvisor.opportunity(data, ambientTempC = 34, needsCarSoon = true)
        assertNotNull(request)
        assertEquals(CarClimateMode.COOL, request?.mode)
        assertEquals(24, request?.targetTempC)
    }

    @Test
    fun `no suggestion when not using car or temperature comfortable`() {
        val cold = CarData(batteryPercent = 70, insideTempC = 5.0, outsideTempC = -3.0)
        assertNull(CarClimateAdvisor.opportunity(cold, ambientTempC = -5, needsCarSoon = false))

        val warmCabin = CarData(batteryPercent = 70, insideTempC = 22.0, outsideTempC = 5.0)
        assertNull(CarClimateAdvisor.opportunity(warmCabin, ambientTempC = 5, needsCarSoon = true))
    }

    @Test
    fun `uses ambient temperature when car outside temperature is missing`() {
        val data = CarData(batteryPercent = 70)
        val request = CarClimateAdvisor.opportunity(data, ambientTempC = 33, needsCarSoon = true)
        assertEquals(CarClimateMode.COOL, request?.mode)
        assertEquals(33, request?.outsideTempC)
    }

    @Test
    fun `upcoming commute enables fallback climate card`() {
        val now = 1_700_000_000_000L
        val car = CarCard(
            data = CarData(batteryPercent = 70, insideTempC = 8.0, outsideTempC = -2.0),
            ambientTempC = -2
        )
        val commute = CommuteCard(
            data = CommuteData(durationMinutes = 25, routeName = "家 → 公司"),
            targetId = "meeting_1",
            targetTime = now + 30 * 60_000L,
            leaveByTime = now + 10 * 60_000L
        )
        val result = CarClimateAdvisor.applyFallback(listOf(car, commute), now)
        val transformed = result.filterIsInstance<CarCard>().first()
        assertEquals(CarClimateMode.HEAT, transformed.climate?.mode)
    }

    @Test
    fun `parses llm climate modes`() {
        assertEquals(CarClimateMode.HEAT, CarClimateAdvisor.parseMode("heat"))
        assertEquals(CarClimateMode.HEAT, CarClimateAdvisor.parseMode("预热"))
        assertEquals(CarClimateMode.COOL, CarClimateAdvisor.parseMode("cool"))
        assertEquals(CarClimateMode.COOL, CarClimateAdvisor.parseMode("制冷"))
        assertNull(CarClimateAdvisor.parseMode("none"))
    }
}
