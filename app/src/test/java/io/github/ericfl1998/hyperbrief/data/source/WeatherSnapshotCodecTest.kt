package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.WeatherData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherSnapshotCodecTest {

    @Test
    fun `天气快照可完整往返并保留 0 度与缺省区别`() {
        val data = WeatherData(
            temp = 0,
            condition = "小雪",
            feelTemp = -3,
            wind = "北风 4级",
            tempMin = -5,
            tempMax = 2,
            city = "海淀区",
            aqi = 54,
            aqiText = "良",
            alert = "寒潮蓝色预警"
        )
        val restored = WeatherSnapshotCodec.decode(WeatherSnapshotCodec.encode(data))
        assertEquals(0, restored?.temp)
        assertEquals(-3, restored?.feelTemp)
        assertEquals(-5, restored?.tempMin)
        assertEquals(2, restored?.tempMax)
        assertEquals(54, restored?.aqi)
        assertEquals("良", restored?.aqiText)
        assertEquals("寒潮蓝色预警", restored?.alert)
    }

    @Test
    fun `缺省温度保持 null`() {
        val restored = WeatherSnapshotCodec.decode(WeatherSnapshotCodec.encode(WeatherData(city = "北京")))
        assertNull(restored?.temp)
        assertEquals("北京", restored?.city)
    }

    @Test
    fun `损坏 JSON 安全返回 null`() {
        assertNull(WeatherSnapshotCodec.decode("{bad"))
        assertNull(WeatherSnapshotCodec.decode(null))
    }
}
