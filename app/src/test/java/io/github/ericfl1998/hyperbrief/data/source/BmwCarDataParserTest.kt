package io.github.ericfl1998.hyperbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BmwCarDataParserTest {

    @Test
    fun `parses my bmw electric state with nested tire pressure`() {
        val raw = """
            {"vehicleState":{
              "modelName":"i4 eDrive40",
              "chargingLevelPercent":78,
              "remainingRangeElectricKm":412,
              "mileageInKm":12345.6,
              "cabinTemperature":26,
              "outsideTemperature":-2,
              "chargingStatus":"NOT_CHARGING",
              "tirePressure":{
                "frontLeft":{"value":2.4,"unit":"bar"},
                "frontRight":{"value":2.5,"unit":"bar"},
                "rearLeft":{"value":240,"unit":"kPa"},
                "rearRight":{"value":230,"unit":"kPa"}
              }
            }}
        """.trimIndent()
        val parsed = BmwCarDataParser.parse(raw, 1000L)
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals("i4 eDrive40", parsed.model)
        assertEquals(78, parsed.batteryPercent)
        assertEquals(412, parsed.remainingRangeKm)
        assertEquals(12345.6, parsed.totalMileageKm!!, 0.1)
        assertEquals(26.0, parsed.insideTempC!!, 0.01)
        assertEquals(-2.0, parsed.outsideTempC!!, 0.01)
        assertEquals(0, parsed.chargeState)
        assertEquals(240, parsed.frontLeftTireKpa)
        assertEquals(250, parsed.frontRightTireKpa)
        assertEquals(240, parsed.rearLeftTireKpa)
        assertEquals(230, parsed.rearRightTireKpa)
    }

    @Test
    fun `parses charging boolean and combustion range without battery`() {
        val charging = BmwCarDataParser.parse(
            """{"state":{"electricRangeKm":120,"chargingLevel":66,"isCharging":true}}""",
            2000L
        )
        requireNotNull(charging)
        assertEquals(66, charging.batteryPercent)
        assertEquals(120, charging.remainingRangeKm)
        assertEquals(1, charging.chargeState)

        val combustion = BmwCarDataParser.parse(
            """{"vehicle":{"model":"330Li Sedan LWB CHN","remainingRange":680,"mileage":34567,"fuelLevel":45,"tirePressure":[2.4,2.5,2.2,2.3]}}""",
            3000L
        )
        requireNotNull(combustion)
        assertEquals("330Li Sedan LWB CHN", combustion.model)
        assertNull(combustion.batteryPercent)
        assertEquals(680, combustion.remainingRangeKm)
        assertEquals(34567.0, combustion.totalMileageKm!!, 0.1)
        assertEquals(240, combustion.frontLeftTireKpa)
        assertEquals(250, combustion.frontRightTireKpa)
        assertEquals(220, combustion.rearLeftTireKpa)
        assertEquals(230, combustion.rearRightTireKpa)
    }

    @Test
    fun `parses charging status strings`() {
        fun chargeOf(status: String): Int? = BmwCarDataParser.parse(
            """{"chargingStatus":"$status","chargingLevel":50,"remainingRange":300}""", 4000L
        )?.chargeState
        assertEquals(1, chargeOf("CHARGING"))
        assertEquals(0, chargeOf("NOT_CHARGING"))
        assertEquals(0, chargeOf("FINISHED_FULLY_CHARGED"))
        assertNull(chargeOf("UNKNOWN"))
    }

    @Test
    fun `parses my bmw widget texts and flat key value text`() {
        val widget = BmwCarDataParser.parseWidgetTexts(
            listOf("剩余续航 412 km", "电量 78%", "左前轮 2.4 bar", "右前轮 2.5 bar"),
            5000L
        )
        requireNotNull(widget)
        assertEquals(78, widget.batteryPercent)
        assertEquals(412, widget.remainingRangeKm)
        assertEquals(240, widget.frontLeftTireKpa)
        assertEquals(250, widget.frontRightTireKpa)

        val flat = BmwCarDataParser.parse(
            "chargingLevel:66, remainingRange:320, mileage:1234, chargingStatus:CHARGING",
            6000L
        )
        requireNotNull(flat)
        assertEquals(66, flat.batteryPercent)
        assertEquals(320, flat.remainingRangeKm)
        assertEquals(1234.0, flat.totalMileageKm!!, 0.1)
        assertEquals(1, flat.chargeState)
    }

    @Test
    fun `guards against non vehicle strings`() {
        assertTrue(BmwCarDataParser.looksLikeVehicleData("""{"chargingLevelPercent":80}"""))
        assertTrue(!BmwCarDataParser.looksLikeVehicleData("""{"access_token":"abc"}"""))
        assertNull(BmwCarDataParser.parse("""{"access_token":"abc"}"""))
    }

    @Test
    fun `resolves my bmw package names`() {
        assertEquals(CarProvider.BMW, CarProvider.fromPackage("de.bmw.connected.mobile20.cn"))
        assertEquals(CarProvider.BMW, CarProvider.fromPackage("de.bmw.connected.mobile20.row"))
        assertNull(CarProvider.fromPackage("com.example.other"))
    }

    @Test
    fun `parses real my bmw combustion state with a b wrapped fields`() {
        val raw = """{"climateControlState":{"a":"Inactive","b":0},"combustionFuelLevel":{"a":{"a":251,"b":156},"b":33},"currentMileage":{"a":14228,"b":0},"isResEnabled":true,"lastFetched":"2026-12-19T06:54:58.234Z","range":{"a":251,"b":156},"windowsState":{"a":"Closed","b":"Closed"}}"""
        val parsed = BmwCarDataParser.parse(raw, 7000L)
        requireNotNull(parsed)
        assertEquals(33, parsed.fuelPercent)
        assertNull(parsed.batteryPercent)
        assertEquals(14228.0, parsed.totalMileageKm!!, 0.1)
        assertEquals(251, parsed.remainingRangeKm)
    }
}
