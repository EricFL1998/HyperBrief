package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.WeatherAlertCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherData
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import io.github.ericfl1998.hyperbrief.engine.ProximityRankingEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherAlertClassifierTest {
    @Test
    fun `正常天气不会生成异常天气提醒`() {
        val normal = WeatherData(city = "宁波", condition = "晴", temp = 20, tempMin = 16, tempMax = 24, aqi = 45, aqiText = "优")
        assertTrue(WeatherAlertClassifier.classify(normal).isEmpty())
        assertFalse(WeatherAlertClassifier.isAbnormal(normal))
    }

    @Test
    fun `气象预警暴雨台风高温和重度污染都会触发异常天气`() {
        assertTrue(WeatherAlertClassifier.classify(WeatherData(alert = "气象台预警：暴雨橙色预警")) .any { it.contains("暴雨") })
        assertTrue(WeatherAlertClassifier.classify(WeatherData(condition = "雷阵雨")) .any { it.contains("雷电") })
        assertTrue(WeatherAlertClassifier.classify(WeatherData(condition = "台风")) .any { it.contains("台风") })
        assertTrue(WeatherAlertClassifier.classify(WeatherData(tempMax = 37)) .any { it.contains("高温") })
        assertTrue(WeatherAlertClassifier.classify(WeatherData(tempMin = -6)) .any { it.contains("低温") })
        assertTrue(WeatherAlertClassifier.classify(WeatherData(tempDrop = 10)) .any { it.contains("骤降") })
        assertTrue(WeatherAlertClassifier.classify(WeatherData(aqi = 260, aqiText = "重度污染")) .any { it.contains("污染") })
    }

    @Test
    fun `异常天气卡排序高于普通天气卡`() {
        val now = 1_800_000_000_000L
        val ranked = ProximityRankingEngine().rankCards(
            listOf(
                WeatherCard(id = "weather", data = WeatherData(temp = 20, condition = "晴")),
                WeatherAlertCard(id = "weather_alert", data = WeatherData(temp = 18, condition = "暴雨"), alerts = listOf("暴雨")),
                WeatherCard(id = "other_weather", data = WeatherData(temp = 19, condition = "多云"))
            ),
            now
        )
        assertEquals("weather_alert", ranked.first().id)
    }
}
