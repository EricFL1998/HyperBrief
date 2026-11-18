package com.xiaomi.nowbrief.data.source

import android.content.Context
import android.net.Uri
import com.xiaomi.nowbrief.data.model.WeatherData

class WeatherProviderClient(private val context: Context) {

    fun getWeather(): WeatherData? {
        return try {
            val uri = Uri.parse("content://weather/weather")
            val cursor = context.contentResolver?.query(
                uri,
                null,
                null,
                null,
                null
            )
            cursor?.use { c ->
                if (c.moveToFirst()) {
                    val tempIdx = c.getColumnIndex("temperature")
                    val descIdx = c.getColumnIndex("description")
                    val weatherTypeIdx = c.getColumnIndex("weather_type")
                    val tempMaxIdx = c.getColumnIndex("temp_max")
                    val tempMinIdx = c.getColumnIndex("temp_min")
                    val feelTempIdx = c.getColumnIndex("feel_temp")
                    val windIdx = c.getColumnIndex("wind")

                    fun parseTemp(idx: Int): Int? {
                        if (idx < 0) return null
                        return try {
                            c.getInt(idx)
                        } catch (_: Throwable) {
                            val str = c.getString(idx) ?: return null
                            str.filter { it.isDigit() || it == '-' }.toIntOrNull()
                        }
                    }

                    val temp = parseTemp(tempIdx) ?: 0
                    val tempMax = parseTemp(tempMaxIdx) ?: temp
                    val tempMin = parseTemp(tempMinIdx) ?: temp
                    val feelTemp = parseTemp(feelTempIdx) ?: temp

                    val condition = when {
                        descIdx >= 0 && !c.getString(descIdx).isNullOrEmpty() -> c.getString(descIdx)
                        weatherTypeIdx >= 0 && !c.getString(weatherTypeIdx).isNullOrEmpty() -> c.getString(weatherTypeIdx)
                        else -> "晴"
                    }

                    val wind = if (windIdx >= 0) c.getString(windIdx) ?: "" else ""

                    WeatherData(
                        temp = temp,
                        condition = condition,
                        feelTemp = feelTemp,
                        wind = wind,
                        tempMin = tempMin,
                        tempMax = tempMax
                    )
                } else {
                    null
                }
            }
        } catch (_: Throwable) {
            null
        }
    }
}
