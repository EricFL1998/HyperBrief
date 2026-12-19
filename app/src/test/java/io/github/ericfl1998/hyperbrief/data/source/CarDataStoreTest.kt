package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CarDataStoreTest {

    @Test
    fun `codec round trips car data`() {
        val original = CarData(
            model = "YU7 Max",
            batteryPercent = 37,
            remainingRangeKm = 202,
            cltcRangeKm = 276,
            realRangeKm = 207,
            totalMileageKm = 10336.7,
            insideTempC = 21.5,
            outsideTempC = -3.0,
            chargeState = 0,
            frontLeftTireKpa = 240,
            frontRightTireKpa = 245,
            rearLeftTireKpa = 230,
            rearRightTireKpa = 235,
            updatedAt = 1_700_000_000_000L
        )
        val decoded = CarDataCodec.decode(CarDataCodec.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun `codec rejects empty data`() {
        assertNull(CarDataCodec.decode(CarDataCodec.encode(CarData(model = "YU7 Max"))))
        assertNull(CarDataCodec.decode(null))
        assertNull(CarDataCodec.decode("not-json"))
    }

    @Test
    fun `provider parses energy and model fields`() {
        val raw = """
            {"code":0,"data":{
              "energyInfoBean":{"dumpEnergy":68,"remainingMileage":350,"cltcEstimatedRange":480,"chargeState":1},
              "carModel":{"currCarModel":"YU7"}
            }}
        """.trimIndent()
        val parsed = CarProviderClient.parse(raw)
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals(68, parsed.batteryPercent)
        assertEquals(350, parsed.remainingRangeKm)
        assertEquals(480, parsed.cltcRangeKm)
        assertEquals(1, parsed.chargeState)
        assertEquals("YU7", parsed.model)
    }

    @Test
    fun `provider ignores responses without energy data`() {
        assertNull(CarProviderClient.parse("""{"data":{"carModel":{"currCarModel":"YU7"}}}"""))
        assertNull(CarProviderClient.parse("not-json"))
    }
}
