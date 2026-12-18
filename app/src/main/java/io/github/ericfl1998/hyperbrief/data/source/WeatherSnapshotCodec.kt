package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.WeatherData
import org.json.JSONObject

/**
 * 天气数据用于本地缓存与跨进程快照的 JSON 编解码。
 */
object WeatherSnapshotCodec {

    fun encode(data: WeatherData): String = JSONObject().apply {
        put("temp", data.temp ?: JSONObject.NULL)
        put("condition", data.condition)
        put("feelTemp", data.feelTemp ?: JSONObject.NULL)
        put("wind", data.wind)
        put("tempMin", data.tempMin ?: JSONObject.NULL)
        put("tempMax", data.tempMax ?: JSONObject.NULL)
        put("city", data.city)
        put("aqi", data.aqi ?: JSONObject.NULL)
        put("aqiText", data.aqiText)
        put("alert", data.alert)
    }.toString()

    fun decode(raw: String?): WeatherData? {
        if (raw.isNullOrBlank()) return null
        return try {
            val obj = JSONObject(raw)
            WeatherData(
                temp = obj.optNullableInt("temp"),
                condition = obj.optString("condition"),
                feelTemp = obj.optNullableInt("feelTemp"),
                wind = obj.optString("wind"),
                tempMin = obj.optNullableInt("tempMin"),
                tempMax = obj.optNullableInt("tempMax"),
                city = obj.optString("city"),
                aqi = obj.optNullableInt("aqi"),
                aqiText = obj.optString("aqiText"),
                alert = obj.optString("alert")
            )
        } catch (_: Throwable) {
            null
        }
    }
}
