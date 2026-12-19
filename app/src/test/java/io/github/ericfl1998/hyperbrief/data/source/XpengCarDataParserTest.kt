package io.github.ericfl1998.hyperbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class XpengCarDataParserTest {

    @Test
    fun `parses xpeng nested vehicle status json`() {
        val raw = """
            {"chargeInfo":{"batterySoc":76,"chargingState":"CHARGING"},
             "odometerInfo":{"availableDistance":512},
             "totalMileage":23456.7,
             "insideTemp":26.0,"outsideTemp":15.0,
             "tpms":{"frontLeft":2.4,"frontRight":2.5,"rearLeft":2.2,"rearRight":2.3},
             "vehicleName":"小鹏G6"}
        """.trimIndent()
        val parsed = XpengCarDataParser.parse(raw, 1000L)
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals("小鹏G6", parsed.model)
        assertEquals(76, parsed.batteryPercent)
        assertEquals(512, parsed.remainingRangeKm)
        assertEquals(23456.7, parsed.totalMileageKm!!, 0.1)
        assertEquals(26.0, parsed.insideTempC!!, 0.01)
        assertEquals(15.0, parsed.outsideTempC!!, 0.01)
        assertEquals(1, parsed.chargeState)
        assertEquals(240, parsed.frontLeftTireKpa)
        assertEquals(230, parsed.rearRightTireKpa)
    }

    @Test
    fun `parses xpeng widget texts`() {
        val texts = listOf(
            "plate_number=粤B12345",
            "charge_soc=82%",
            "odometer_info=520",
            "tv_super_charge=520",
            "tv_super_fuel=0"
        )
        val parsed = XpengCarDataParser.parseWidgetTexts(texts, 2000L)
        assertNotNull(parsed)
        requireNotNull(parsed)
        assertEquals(82, parsed.batteryPercent)
        assertEquals(520, parsed.remainingRangeKm)
    }

    @Test
    fun `parses xpeng charging widget text`() {
        val texts = listOf("charge_soc=64", "odometer_info=430", "正在充电")
        val parsed = XpengCarDataParser.parseWidgetTexts(texts, 3000L)
        requireNotNull(parsed)
        assertEquals(64, parsed.batteryPercent)
        assertEquals(430, parsed.remainingRangeKm)
        assertEquals(1, parsed.chargeState)
    }

    @Test
    fun `xpeng packages map to provider`() {
        assertEquals(CarProvider.XPENG, CarProvider.fromPackage("com.xiaopeng.mycarinfo"))
    }
}
