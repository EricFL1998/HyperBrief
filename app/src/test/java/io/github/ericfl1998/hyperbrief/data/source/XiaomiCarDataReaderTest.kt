package io.github.ericfl1998.hyperbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XiaomiCarDataReaderTest {

    @Test
    fun `builds car data from flutter prefs and widget database`() {
        val props = """{"durationSeconds":31,"timestamp":100,"properties":[{"iid":"4.4.1","value":36.0},{"iid":"4.4.3","value":201},{"iid":"4.4.18","value":273},{"iid":"4.7.16","value":205},{"iid":"13.2.1","value":10336.7},{"iid":"9.1.1","value":2.5},{"iid":"9.2.1","value":2.5},{"iid":"9.3.1","value":2.4},{"iid":"9.4.1","value":2.3}]}"""
        val car = """{"ownCarList":[{"carModel":"Xiaomi YU7 Max","carModelSimpleName":"YU7 Max"}]}"""
        val xml = """<map>
            <string name="flutter.car_model_cacheABC">${props.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")}</string>
            <string name="flutter.car_model_cache123">${car.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")}</string>
        </map>"""
        val widget = mapOf(
            "dumpEnergy" to "36",
            "remainingMileage" to "201",
            "cltcEstimatedRange" to "273",
            "evRealMileage" to "205",
            "chargeState" to "0"
        )
        val data = XiaomiCarDataReader.buildCarData(xml, widget, 1_700_000_000_000L)
        requireNotNull(data)
        assertEquals("YU7 Max", data.model)
        assertEquals(36, data.batteryPercent)
        assertEquals(201, data.remainingRangeKm)
        assertEquals(273, data.cltcRangeKm)
        assertEquals(205, data.realRangeKm)
        assertEquals(10336.7, data.totalMileageKm!!, 0.1)
        assertEquals(0, data.chargeState)
        assertEquals(250, data.frontLeftTireKpa)
        assertEquals(250, data.frontRightTireKpa)
        assertEquals(240, data.rearLeftTireKpa)
        assertEquals(230, data.rearRightTireKpa)
        assertTrue(data.hasTirePressure)
    }

    @Test
    fun `parses flutter shared prefs xml entities`() {
        val xml = """<map><string name="flutter.car_model_cacheX">{&quot;a&quot;:1}</string></map>"""
        val prefs = XiaomiCarDataReader.parseFlutterPrefs(xml)
        assertEquals("{\"a\":1}", prefs["flutter.car_model_cacheX"])
    }
}
