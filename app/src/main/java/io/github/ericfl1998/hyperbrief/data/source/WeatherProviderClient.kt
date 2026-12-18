package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.database.Cursor
import android.net.Uri
import io.github.ericfl1998.hyperbrief.data.model.WeatherData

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
    val alert: String? = null,
    val temperatureRange: String? = null
)

internal object WeatherRowMapper {

    private val COLUMN_ALIASES = mapOf(
        "temperature" to listOf("temperature", "temp", "temp_now", "current_temp"),
        "tempMax" to listOf("tmphighs", "temp_max", "tempMax", "high_temp", "temp_high"),
        "tempMin" to listOf("tmplows", "temp_min", "tempMin", "low_temp", "temp_low"),
        "feelTemp" to listOf("feel_temperature", "feel_temp", "feelTemp", "apparent_temp", "real_feel"),
        "description" to listOf("description", "weather_desc", "condition", "weather_name"),
        "weatherType" to listOf("weather_type", "weatherType", "weather_id"),
        "wind" to listOf("wind", "wind_desc", "windDir", "wind_direction"),
        "city" to listOf("city_name", "city", "area", "location"),
        "aqi" to listOf("aqilevel", "aqi", "aqi_value", "air_quality"),
        "aqiText" to listOf("aqi_level", "aqi_text", "aqi_desc", "air_quality_level"),
        "alert" to listOf("alert", "alert_title", "warning", "alarm"),
        "temperatureRange" to listOf("temperature_range", "temp_range")
    )

    fun columnNames(key: String): List<String> = COLUMN_ALIASES[key].orEmpty()

    fun parseTemperature(raw: String?): Int? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val match = Regex("-?\\d+").find(text) ?: return null
        return match.value.toIntOrNull()
    }

    fun aqiTextOf(aqi: Int?): String = when {
        aqi == null -> ""
        aqi <= 50 -> "优"
        aqi <= 100 -> "良"
        aqi <= 150 -> "轻度污染"
        aqi <= 200 -> "中度污染"
        aqi <= 300 -> "重度污染"
        else -> "严重污染"
    }

    fun parseTemperatureRange(raw: String?): Pair<Int?, Int?> {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null to null
        val numbers = Regex("-?\\d+").findAll(text).mapNotNull { it.value.toIntOrNull() }.toList()
        return when (numbers.size) {
            0 -> null to null
            1 -> numbers[0] to numbers[0]
            else -> numbers[0] to numbers[1]
        }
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

        val range = parseTemperatureRange(row.temperatureRange)
        val aqi = parseTemperature(row.aqi)
        return WeatherData(
            temp = temp,
            condition = condition,
            feelTemp = parseTemperature(row.feelTemp),
            wind = row.wind.orEmpty(),
            tempMin = parseTemperature(row.tempMin) ?: range.first,
            tempMax = parseTemperature(row.tempMax) ?: range.second,
            city = row.city.orEmpty(),
            aqi = aqi,
            aqiText = row.aqiText.orEmpty().ifBlank { aqiTextOf(aqi) },
            alert = row.alert.orEmpty()
        )
    }
}

class WeatherProviderClient(private val context: Context) {

    fun getWeather(): WeatherData? {
        val uri = Uri.parse("content://weather/weather")
        return try {
            context.contentResolver?.query(uri, null, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return null
                WeatherRowMapper.map(readRow(c))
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
            alert = value("alert"),
            temperatureRange = value("temperatureRange")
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
