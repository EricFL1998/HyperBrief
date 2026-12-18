package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.WeatherData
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
    fun `parses destination day forecast from daily arrays`() {
        val raw = """
        {"forecastDaily":{
          "temperature":{"status":0,"unit":"℃","value":[{"from":"10","to":"5"},{"from":"9","to":"4"}]},
          "weather":{"status":0,"value":[{"from":"1","to":"2"},{"from":"7","to":"8"}]},
          "wind":{"direction":{"value":[{"from":"30","to":"30"},{"from":"45","to":"45"}]},
                  "speed":{"value":[{"from":"7.0","to":"7.0"},{"from":"12.0","to":"12.0"}]}},
          "aqi":{"status":0,"value":[32,55]}
        },"aqi":{"aqi":"32"},"alerts":[{"title":"大风蓝色预警"}]}
        """.trimIndent()
        val day = XiaomiWeatherApi.parseWeatherForDay(raw, "上海市", 1)!!
        assertEquals(9, day.tempMax)
        assertEquals(4, day.tempMin)
        assertEquals("小雨转中雨", day.condition)
        assertEquals("东北风 12km/h", day.wind)
        assertEquals(55, day.aqi)
        assertEquals("良", day.aqiText)
        assertEquals("大风蓝色预警", day.alert)
        assertEquals("上海市", day.city)
    }

    @Test
    fun `clothing advisor adapts to destination temperature and rain`() {
        val coldRain = ClothingAdvisor.advise(
            WeatherData(temp = 8, tempMax = 9, tempMin = 4, condition = "小雨", wind = "东北风 12km/h"),
            daysAway = 1
        )
        assertTrue(coldRain.contains("厚外套"))
        assertTrue(coldRain.contains("带伞"))
        val hot = ClothingAdvisor.advise(WeatherData(tempMax = 30, tempMin = 20, condition = "晴"))
        assertTrue(hot.contains("短袖"))
        assertTrue(hot.contains("温差"))
        val unknown = ClothingAdvisor.advise(WeatherData())
        assertTrue(unknown.contains("查看"))
    }

    @Test
    fun `haversine distance filters local trips and keeps long distance`() {
        val local = haversineKm(29.872, 121.542, 29.593, 121.411)
        val far = haversineKm(29.872, 121.542, 31.23, 121.474)
        assertTrue(local != null && local < 60.0)
        assertTrue(far != null && far > 100.0)
        assertNull(haversineKm(null, 121.0, 31.0, 121.0))
    }

    @Test
    fun `weather text mapping and unknown code fallback`() {
        assertEquals("小雨", XiaomiWeatherApi.weatherText("7"))
        assertEquals("", XiaomiWeatherApi.weatherText("999"))
        assertTrue(XiaomiWeatherApi.citySearchUrl("宁波市").contains("name=%E5%AE%81%E6%B3%A2%E5%B8%82"))
    }
}
