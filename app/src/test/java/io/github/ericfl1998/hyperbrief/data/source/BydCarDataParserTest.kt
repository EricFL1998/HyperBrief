package io.github.ericfl1998.hyperbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BydCarDataParserTest {

    @Test
    fun `parses byd json vehicle fields and flat tire pressures`() {
        val raw = """
            {"code":0,"data":{
              "carModel":"汉EV",
              "batteryLevel":78,
              "remainingRange":420,
              "accumulatedMileage":12345.6,
              "insideTemp":26,
              "outsideTemp":-2,
              "charging":false,
              "frontLeftTirePressure":2.4,
              "frontRightTirePressure":2.5,
              "rearLeftTirePressure":240,
              "rearRightTirePressure":230
            }}
        """.trimIndent()
        val parsed = BydCarDataParser.parse(raw, 1000L)
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals("汉EV", parsed.model)
        assertEquals(78, parsed.batteryPercent)
        assertEquals(420, parsed.remainingRangeKm)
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
    fun `parses nested tire pressure object and ordered array`() {
        val nested = """
            {"data":{"batteryPercent":66,"tirePressure":{"frontLeft":2.3,"frontRight":2.3,"rearLeft":2.2,"rearRight":2.4}}}
        """.trimIndent()
        val parsedNested = BydCarDataParser.parse(nested, 2000L)
        requireNotNull(parsedNested)
        assertEquals(230, parsedNested.frontLeftTireKpa)
        assertEquals(230, parsedNested.frontRightTireKpa)
        assertEquals(220, parsedNested.rearLeftTireKpa)
        assertEquals(240, parsedNested.rearRightTireKpa)

        val ordered = """
            {"data":{"batteryLevel":55,"tirePressure":[2.4,2.5,2.2,2.3]}}
        """.trimIndent()
        val parsedOrdered = BydCarDataParser.parse(ordered, 3000L)
        requireNotNull(parsedOrdered)
        assertEquals(240, parsedOrdered.frontLeftTireKpa)
        assertEquals(250, parsedOrdered.frontRightTireKpa)
        assertEquals(220, parsedOrdered.rearLeftTireKpa)
        assertEquals(230, parsedOrdered.rearRightTireKpa)
    }

    @Test
    fun `parses widget texts including low tire pressure`() {
        val texts = listOf(
            "电量 78%",
            "续航 420 km",
            "左前轮 2.4 bar",
            "右前轮 2.5 bar",
            "左后轮 1.8 bar",
            "右后轮 2.4 bar"
        )
        val parsed = BydCarDataParser.parseWidgetTexts(texts, 4000L)
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals(78, parsed.batteryPercent)
        assertEquals(420, parsed.remainingRangeKm)
        assertEquals(240, parsed.frontLeftTireKpa)
        assertEquals(250, parsed.frontRightTireKpa)
        assertEquals(180, parsed.rearLeftTireKpa)
        assertEquals(240, parsed.rearRightTireKpa)
        assertTrue(parsed.hasTirePressure)
    }

    @Test
    fun `parses ordered chinese tire pressure text`() {
        val reading = TirePressureParser.parseText("胎压 2.4/2.4/2.2/2.3 bar")
        assertEquals(240, reading.frontLeftKpa)
        assertEquals(240, reading.frontRightKpa)
        assertEquals(220, reading.rearLeftKpa)
        assertEquals(230, reading.rearRightKpa)
    }

    @Test
    fun `parses tire pressures from map including psi and kpa units`() {
        val reading = TirePressureParser.parseMap(
            mapOf(
                "frontLeftTirePressure" to "2.4 bar",
                "frontRightTirePressure" to "240 kPa",
                "rearLeftTirePressure" to 3.5,
                "rearRightTirePressurePsi" to 36
            )
        )
        assertEquals(240, reading.frontLeftKpa)
        assertEquals(240, reading.frontRightKpa)
        assertEquals(350, reading.rearLeftKpa)
        assertEquals(248, reading.rearRightKpa)
    }

    @Test
    fun `low tire pressure is detected with critical threshold`() {
        val warnings = TirePressureParser.lowWarnings(
            TirePressureReading(frontLeftKpa = 240, frontRightKpa = 190, rearLeftKpa = 150, rearRightKpa = 230)
        )
        assertEquals(2, warnings.size)
        assertEquals("右前轮", warnings[0].positionLabel)
        assertTrue(!warnings[0].critical)
        assertEquals("左后轮", warnings[1].positionLabel)
        assertTrue(warnings[1].critical)
    }

    @Test
    fun `tire-only data is still accepted`() {
        val parsed = BydCarDataParser.parse(
            """{"tirePressure":{"frontLeft":2.1,"frontRight":2.1,"rearLeft":2.1,"rearRight":2.1}}""",
            5000L
        )
        assertNotNull(parsed)
        assertEquals(210, parsed?.frontLeftTireKpa)
    }

    @Test
    fun `invalid tire values are ignored`() {
        assertNull(TirePressureParser.toKpa(0.0, null))
        assertNull(TirePressureParser.toKpa(9_999_999.0, null))
        val reading = TirePressureParser.parseMap(mapOf("frontLeftTirePressure" to "not-a-number"))
        assertNull(reading.frontLeftKpa)
    }

    @Test
    fun `parses byd ocean vehicle fields and ignores zero range placeholders`() {
        val raw = """
            {"code":0,"data":{
              "carModel":"海豹07 DM-i",
              "elecPercent":76,
              "range":0,
              "enduranceMileage":418,
              "evEndurance":"418km",
              "totalMileage":10429.5,
              "insideTemperature":24,
              "outsideTemperature":8,
              "chargingStatus":1
            }}
        """.trimIndent()
        val parsed = BydCarDataParser.parse(raw, 6000L)
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals("海豹07 DM-i", parsed.model)
        assertEquals(76, parsed.batteryPercent)
        assertEquals(418, parsed.remainingRangeKm)
        assertEquals(10429.5, parsed.totalMileageKm!!, 0.1)
        assertEquals(24.0, parsed.insideTempC!!, 0.01)
        assertEquals(8.0, parsed.outsideTempC!!, 0.01)
        assertEquals(1, parsed.chargeState)
    }

    @Test
    fun `byd provider detects both wangchao and ocean packages`() {
        assertEquals(CarProvider.BYD, CarProvider.fromPackage("com.byd.aeri.caranywhere"))
        assertEquals(CarProvider.BYD, CarProvider.fromPackage("com.byd.sea"))
        assertTrue("com.byd.sea" in CarProvider.BYD.packages)
    }

    @Test
    fun `parses superApp total endurance and battery endurance fields`() {
        val raw = """
            {"data":{"carModel":"海豹","elecPercent":80,"evEndurance":350,
              "batteryEnduranceMileage":352,"oilEnduranceMileage":0,
              "totalEnduranceMileage":402,"totalMileage":23456,
              "insideTemperature":22,"outsideTemperature":9}}
        """.trimIndent()
        val parsed = BydCarDataParser.parse(raw, 7000L)
        requireNotNull(parsed)
        assertEquals(80, parsed.batteryPercent)
        assertEquals(402, parsed.remainingRangeKm)
        assertEquals(23456.0, parsed.totalMileageKm!!, 0.1)
    }
}
