package io.github.ericfl1998.hyperbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LiAutoCarDataParserTest {

    @Test
    fun `parses li auto dynamic info json`() {
        val raw = """
            {"chargeSetting":{
              "chargeStatus":{"chargeStatus":50,"surplusTime":1800},
              "enduranceStatus":{"residueBattery":78,"batteryEndurance":420,"fuelEndurance":600,"vcuFenceSts":1}
            },"temperatureStatus":{"indoorTemperature":24.5,"outdoorTemperature":"18℃"},
            "monthTravelData":{"totalMileage":12345.6},
            "vehicleName":"理想L9"}
        """.trimIndent()
        val parsed = LiAutoCarDataParser.parse(raw, 1000L)
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals("理想L9", parsed.model)
        assertEquals(78, parsed.batteryPercent)
        assertEquals(1020, parsed.remainingRangeKm)
        assertEquals(12345.6, parsed.totalMileageKm!!, 0.1)
        assertEquals(24.5, parsed.insideTempC!!, 0.01)
        assertEquals(18.0, parsed.outsideTempC!!, 0.01)
        assertEquals(1, parsed.chargeState)
    }

    @Test
    fun `parses li auto widget status bean json`() {
        val raw = """
            {"currentBattery":64,"residueBattery":64,"batteryEnduranceMileage":380.0,
            "oilEnduranceMileage":520.0,"totalEnduranceMileage":900.0,"chargeStatus":0,
            "tempValue":22.0,"vehicleName":"理想L7","vin":"TESTVIN"}
        """.trimIndent()
        val parsed = LiAutoCarDataParser.parse(raw, 2000L)
        requireNotNull(parsed)
        assertEquals(64, parsed.batteryPercent)
        assertEquals(900, parsed.remainingRangeKm)
        assertEquals(0, parsed.chargeState)
        assertEquals("理想L7", parsed.model)
    }

    @Test
    fun `parses li auto widget texts`() {
        val texts = listOf(
            "tv_endurance=1000",
            "tv_electricity_value=420km",
            "tv_oil_value=580km",
            "tv_charging_value=78",
            "tv_charge_status=正在充电",
            "tv_charging_percent=%"
        )
        val parsed = LiAutoCarDataParser.parseWidgetTexts(texts, 3000L)
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals(78, parsed.batteryPercent)
        assertEquals(1000, parsed.remainingRangeKm)
        assertEquals(1, parsed.chargeState)
    }

    @Test
    fun `li auto packages map to provider`() {
        assertEquals(CarProvider.LI_AUTO, CarProvider.fromPackage("com.chehejia.oc.m01"))
    }
}
