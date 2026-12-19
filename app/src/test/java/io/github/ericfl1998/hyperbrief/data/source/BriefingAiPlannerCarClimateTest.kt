package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarCard
import io.github.ericfl1998.hyperbrief.data.model.CarClimateMode
import io.github.ericfl1998.hyperbrief.data.model.CarData
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingAiPlannerCarClimateTest {

    @Test
    fun `llm carClimate heat turns car card into climate control`() {
        val candidates = listOf(
            WeatherCard(data = WeatherData(temp = -4, condition = "晴")),
            CarCard(
                data = CarData(batteryPercent = 75, insideTempC = 6.0, outsideTempC = -4.0),
                ambientTempC = -4
            )
        )
        val response = """{"cards":["c0","c1"],"music":[],"news":[],"carClimate":"heat","speech":"天气很冷，记得提前热车。"}"""
        val plan = BriefingAiPlanner.applyResponse(candidates, response)
        assertTrue(plan != null)
        assertTrue(plan!!.carClimateDecided)
        val car = plan.cards.filterIsInstance<CarCard>().first()
        assertEquals(CarClimateMode.HEAT, car.climate?.mode)
        assertEquals(22, car.climate?.targetTempC)
    }

    @Test
    fun `llm carClimate cool uses ambient temp`() {
        val candidates = listOf(
            WeatherCard(data = WeatherData(temp = 34, condition = "晴")),
            CarCard(
                data = CarData(batteryPercent = 75, insideTempC = 41.0),
                ambientTempC = 34
            )
        )
        val response = """{"cards":["c0","c1"],"music":[],"news":[],"carClimate":"cool","speech":"天气很热，建议提前开空调。"}"""
        val plan = BriefingAiPlanner.applyResponse(candidates, response)
        val car = plan!!.cards.filterIsInstance<CarCard>().first()
        assertEquals(CarClimateMode.COOL, car.climate?.mode)
        assertEquals(24, car.climate?.targetTempC)
        assertEquals(34, car.climate?.outsideTempC)
    }

    @Test
    fun `llm carClimate none is respected as explicit decision`() {
        val candidates = listOf(CarCard(data = CarData(batteryPercent = 75, insideTempC = 6.0, outsideTempC = -4.0)))
        val response = """{"cards":["c0"],"music":[],"news":[],"carClimate":"none","speech":"车辆状态正常。"}"""
        val plan = BriefingAiPlanner.applyResponse(candidates, response)
        assertTrue(plan!!.carClimateDecided)
        assertEquals(null, plan.cards.filterIsInstance<CarCard>().first().climate)
    }
}
