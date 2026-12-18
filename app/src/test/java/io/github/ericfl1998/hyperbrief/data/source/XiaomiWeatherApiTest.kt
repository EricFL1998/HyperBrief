package io.github.ericfl1998.hyperbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XiaomiWeatherApiTest {

    @Test
    fun `parses city search result with coordinates and location key`() {
        val raw = """[{"affiliation":"浙江, 中国","key":"weathercn:101210401","latitude":"29.872","locationKey":"weathercn:101210401","longitude":"121.542","name":"宁波市","status":0}]"""
        val city = XiaomiWeatherApi.parseCitySearch(raw)!!
        assertEquals("宁波市", city.name)
        assertEquals("weathercn:101210401", city.locationKey)
        assertEquals("29.872", city.latitude)
        assertEquals("121.542", city.longitude)
        assertNull(XiaomiWeatherApi.parseCitySearch("[]"))
    }

    @Test
    fun `parses v3 weather current forecast aqi and wind`() {
        val raw = """
        {"current":{"feelsLike":{"unit":"℃","value":"11"},"temperature":{"unit":"℃","value":"8"},"weather":"2",
        "wind":{"direction":{"unit":"°","value":"322.0"},"speed":{"unit":"km/h","value":"7.0"}}},
        "forecastDaily":{"temperature":{"status":0,"unit":"℃","value":[{"from":"10","to":"5"}]},
        "weather":{"status":0,"value":[{"from":"9","to":"7"}]}},
        "aqi":{"aqi":"32"},"alerts":[]}
        """.trimIndent()
        val data = XiaomiWeatherApi.parseWeather(raw, "宁波市")!!
        assertEquals(8, data.temp)
        assertEquals(11, data.feelTemp)
        assertEquals("阴", data.condition)
        assertEquals(10, data.tempMax)
        assertEquals(5, data.tempMin)
        assertEquals("宁波市", data.city)
        assertEquals(32, data.aqi)
        assertEquals("优", data.aqiText)
        assertEquals("西北风 7km/h", data.wind)
        assertEquals("", data.alert)
    }

    @Test
    fun `parses alerts and ip city responses`() {
        val alerts = org.json.JSONArray("""[{"title":"大风蓝色预警","description":"请注意防范"}]""")
        assertEquals("大风蓝色预警：请注意防范", XiaomiWeatherApi.parseAlert(alerts))
        assertEquals("宁波市", XiaomiWeatherApi.parseIpCity("var ip=\"36.22\";\n{\"ip\":\"36.22\",\"pro\":\"浙江省\",\"city\":\"宁波市\"}"))
        assertEquals("杭州市", XiaomiWeatherApi.parseVoreIpCity("""{"ipdata":{"info1":"浙江省","info2":"Hangzhou","info3":"杭州市"}}"""))
        assertEquals("", XiaomiWeatherApi.parseAlert(null))
    }

    @Test
    fun `weather text mapping and unknown code fallback`() {
        assertEquals("小雨", XiaomiWeatherApi.weatherText("7"))
        assertEquals("", XiaomiWeatherApi.weatherText("999"))
        assertTrue(XiaomiWeatherApi.citySearchUrl("宁波市").contains("name=%E5%AE%81%E6%B3%A2%E5%B8%82"))
    }
}
