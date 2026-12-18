package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.WeatherData

data class DestinationWeatherInfo(
    val destinationName: String,
    val cityName: String,
    val daysAway: Int,
    val travelTime: Long,
    val dateLabel: String,
    val data: WeatherData,
    val clothingAdvice: String
)

internal object ClothingAdvisor {
    fun advise(data: WeatherData, daysAway: Int = 0): String {
        val high = data.tempMax ?: data.temp ?: data.feelTemp
        val low = data.tempMin ?: data.temp ?: data.feelTemp
        val base = when {
            high == null -> "出发前查看目的地天气再决定穿搭"
            high <= 0 -> "羽绒服、厚毛衣和保暖裤，注意防寒"
            high <= 8 -> "羽绒服或棉服，搭配毛衣和保暖裤"
            high <= 14 -> "厚外套或大衣，里面穿毛衣或卫衣"
            high <= 20 -> "夹克、风衣或卫衣，早晚加件外套"
            high <= 26 -> "长袖衬衫或薄外套，白天可单穿"
            else -> "短袖或轻薄衣物，注意防晒补水"
        }
        val extras = mutableListOf<String>()
        val condition = data.condition
        when {
            condition.contains("雪") -> extras.add("有雪，穿防滑保暖鞋")
            condition.contains("雨") || condition.contains("雷") -> extras.add("有雨，记得带伞")
        }
        if (condition.contains("风") || data.wind.contains("风")) {
            if (data.condition.contains("大风") || data.wind.contains("强风")) extras.add("风较大，注意防风")
        }
        if (low != null && high != null && high - low >= 8) extras.add("昼夜温差大，方便穿脱")
        if (data.aqi != null && data.aqi > 100) extras.add("空气一般，可备口罩")
        return if (extras.isEmpty()) base else "$base；${extras.joinToString("；")}"
    }
}
