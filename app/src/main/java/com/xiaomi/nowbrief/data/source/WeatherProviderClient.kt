package com.xiaomi.nowbrief.data.source

import android.content.Context
import android.database.Cursor
import android.net.Uri
import com.xiaomi.nowbrief.data.model.WeatherData

/**
 * 天气 provider（`com.miui.weather2`，authorities: `weather;weatherinfo`）把温度、AQI
 * 存在不同的列里，且不同 ROM 版本列类型不一致（INTEGER / TEXT 如 "18℃"）。
 * 这里先把光标读成字符串行，再用纯函数映射，便于单元测试。
 */
internal data class WeatherRow(
    val temperature: String? = null,
    val tempMax: String? = null,
    val tempMin: String? = null,
    val feelTemp: String? = null,
    val description: String? = null,
    val weatherType: String? = null,
    val wind: String? = null,
    val city: String? = null,
    val aqi: String? = null,
    val aqiText: String? = null,
    val alert: String? = null
)

internal object WeatherRowMapper {

    private val COLUMN_ALIASES = mapOf(
        "temperature" to listOf("temperature", "temp", "temp_now", "current_temp"),
        "tempMax" to listOf("temp_max", "tempMax", "high_temp", "temp_high"),
        "tempMin" to listOf("temp_min", "tempMin", "low_temp", "temp_low"),
        "feelTemp" to listOf("feel_temp", "feelTemp", "apparent_temp", "real_feel"),
        "description" to listOf("description", "weather_desc", "condition", "weather_name"),
        "weatherType" to listOf("weather_type", "weatherType", "weather_id"),
        "wind" to listOf("wind", "wind_desc", "windDir", "wind_direction"),
        "city" to listOf("city", "city_name", "area", "location"),
        "aqi" to listOf("aqi", "aqi_value", "air_quality"),
        "aqiText" to listOf("aqi_level", "aqi_text", "aqi_desc", "air_quality_level"),
        "alert" to listOf("alert", "alert_title", "warning", "alarm")
    )

    fun columnNames(key: String): List<String> = COLUMN_ALIASES[key].orEmpty()

    fun parseTemperature(raw: String?): Int? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val match = Regex("-?\\d+").find(text) ?: return null
        return match.value.toIntOrNull()
    }

    fun map(row: WeatherRow): WeatherData? {
        val temp = parseTemperature(row.temperature)
        val condition = row.description?.takeIf { it.isNotBlank() }
            ?: row.weatherType?.takeIf { it.isNotBlank() }
            ?: ""
        val hasAnything = temp != null ||
            row.tempMax != null || row.tempMin != null || row.feelTemp != null ||
            condition.isNotBlank() || !row.wind.isNullOrBlank() || !row.city.isNullOrBlank()
        if (!hasAnything) return null

        return WeatherData(
            temp = temp,
            condition = condition,
            feelTemp = parseTemperature(row.feelTemp),
            wind = row.wind.orEmpty(),
            tempMin = parseTemperature(row.tempMin),
            tempMax = parseTemperature(row.tempMax),
            city = row.city.orEmpty(),
            aqi = parseTemperature(row.aqi),
            aqiText = row.aqiText.orEmpty(),
            alert = row.alert.orEmpty()
        )
    }
}

class WeatherProviderClient(private val context: Context) {

    fun getWeather(): WeatherData? {
        val uri = Uri.parse("content://weather/weather")
        return try {
            context.contentResolver?.query(uri, null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                WeatherRowMapper.map(readRow(cursor))
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun readRow(cursor: Cursor): WeatherRow {
        fun value(key: String): String? {
            for (name in WeatherRowMapper.columnNames(key)) {
                val raw = cursor.valueAsString(name) ?: continue
                if (raw.isNotBlank()) return raw
            }
            return null
        }
        return WeatherRow(
            temperature = value("temperature"),
            tempMax = value("tempMax"),
            tempMin = value("tempMin"),
            feelTemp = value("feelTemp"),
            description = value("description"),
            weatherType = value("weatherType"),
            wind = value("wind"),
            city = value("city"),
            aqi = value("aqi"),
            aqiText = value("aqiText"),
            alert = value("alert")
        )
    }
}

internal fun Cursor.valueAsString(column: String): String? {
    val index = getColumnIndex(column)
    if (index < 0 || isNull(index)) return null
    return try {
        when (getType(index)) {
            Cursor.FIELD_TYPE_INTEGER -> getLong(index).toString()
            Cursor.FIELD_TYPE_FLOAT -> getDouble(index).toString()
            Cursor.FIELD_TYPE_BLOB -> null
            else -> getString(index)
        }
    } catch (_: Throwable) {
        null
    }
}
