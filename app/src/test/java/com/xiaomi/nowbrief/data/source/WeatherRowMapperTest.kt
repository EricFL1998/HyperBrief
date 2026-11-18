package com.xiaomi.nowbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherRowMapperTest {

    @Test
    fun `温度解析支持整数 TEXT 与带单位写法，0 度必须视为真实值`() {
        assertEquals(18, WeatherRowMapper.parseTemperature("18"))
        assertEquals(18, WeatherRowMapper.parseTemperature("18℃"))
        assertEquals(-3, WeatherRowMapper.parseTemperature("-3°"))
        assertEquals(0, WeatherRowMapper.parseTemperature("0℃"))
        assertNull(WeatherRowMapper.parseTemperature(null))
        assertNull(WeatherRowMapper.parseTemperature(""))
        assertNull(WeatherRowMapper.parseTemperature("晴"))
    }

    @Test
    fun `完整天气行应映射城市空气质量体感与预警`() {
        val data = WeatherRowMapper.map(
            WeatherRow(
                temperature = "11℃",
                tempMax = "13",
                tempMin = "7℃",
                feelTemp = "8",
                description = "冷风呼啸",
                wind = "北风 4-5级",
                city = "海淀区",
                aqi = "28",
                aqiText = "优",
                alert = "寒潮蓝色预警"
            )
        )

        assertNotNull(data)
        assertEquals(11, data?.temp)
        assertEquals(8, data?.feelTemp)
        assertEquals(7, data?.tempMin)
        assertEquals(13, data?.tempMax)
        assertEquals("海淀区", data?.city)
        assertEquals(28, data?.aqi)
        assertEquals("优", data?.aqiText)
        assertEquals("寒潮蓝色预警", data?.alert)
        assertTrue(data?.hasAqi == true)
    }

    @Test
    fun `没有气象描述时回退到 weather_type`() {
        val data = WeatherRowMapper.map(WeatherRow(temperature = "5", weatherType = "多云"))
        assertEquals("多云", data?.condition)
    }

    @Test
    fun `全空行不生成天气卡片`() {
        assertNull(WeatherRowMapper.map(WeatherRow()))
    }
}
