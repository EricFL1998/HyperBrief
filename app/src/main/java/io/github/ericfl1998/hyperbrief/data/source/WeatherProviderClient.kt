package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.database.Cursor
import android.util.Log
import io.github.ericfl1998.hyperbrief.data.model.WeatherData
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset

/**
 * 小米天气 provider（`com.miui.weather2`，authorities: `weather;weatherinfo`）把温度、AQI
 * 存在不同的列里，且不同 ROM 版本列类型不一致（INTEGER / TEXT 如 "18℃"）。
 * 这里保留光标映射用于兼容旧缓存/测试；实时天气改为直接请求小米天气 v3 API。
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

data class XiaomiWeatherCity(
    val name: String,
    val locationKey: String,
    val latitude: String,
    val longitude: String
)

internal object XiaomiWeatherApi {
    private const val BASE = "https://weatherapi.market.xiaomi.com/wtr-v3"
    private const val SIGN = "zUFJoAR2ZVrDy1vF3D07"
    private const val APP_KEY = "weather20151024"

    private val WEATHER_TEXT = mapOf(
        "0" to "晴", "1" to "多云", "2" to "阴", "3" to "阵雨", "4" to "雷阵雨",
        "5" to "雷阵雨伴有冰雹", "6" to "雨夹雪", "7" to "小雨", "8" to "中雨", "9" to "大雨",
        "10" to "暴雨", "11" to "大暴雨", "12" to "特大暴雨", "13" to "阵雪", "14" to "小雪",
        "15" to "中雪", "16" to "大雪", "17" to "暴雪", "18" to "雾", "19" to "冻雨",
        "20" to "沙尘暴", "21" to "小到中雨", "22" to "中到大雨", "23" to "大到暴雨",
        "24" to "暴雨到大暴雨", "25" to "大暴雨到特大暴雨", "26" to "小到中雪", "27" to "中到大雪",
        "28" to "大到暴雪", "29" to "浮尘", "30" to "扬沙", "31" to "强沙尘暴", "32" to "浓雾",
        "33" to "强浓雾", "34" to "中度霾", "35" to "重度霾", "36" to "严重霾", "37" to "大雾",
        "38" to "特强浓雾", "39" to "霾"
    )

    fun weatherText(code: String?): String = WEATHER_TEXT[code?.trim().orEmpty()].orEmpty()

    fun windText(speed: String?, direction: String?): String {
        val kmh = speed?.toDoubleOrNull()
        val deg = direction?.toDoubleOrNull()
        val directionName = when {
            deg == null -> ""
            deg >= 337.5 || deg < 22.5 -> "北风"
            deg < 67.5 -> "东北风"
            deg < 112.5 -> "东风"
            deg < 157.5 -> "东南风"
            deg < 202.5 -> "南风"
            deg < 247.5 -> "西南风"
            deg < 292.5 -> "西风"
            else -> "西北风"
        }
        val speedText = kmh?.let { if (it == it.toLong().toDouble()) "${it.toInt()}km/h" else "%.1fkm/h".format(it) }.orEmpty()
        return listOf(directionName, speedText).filter { it.isNotBlank() }.joinToString(" ")
    }

    fun parseCitySearch(raw: String): XiaomiWeatherCity? = runCatching {
        val array = JSONArray(raw)
        if (array.length() == 0) return null
        var picked: JSONObject? = null
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val key = item.optString("locationKey")
            if (key.isNotEmpty()) { picked = item; break }
        }
        val item = picked ?: return null
        val name = item.optString("name").ifBlank { item.optString("affiliation") }
        val key = item.optString("locationKey")
        val lat = item.optString("latitude")
        val lon = item.optString("longitude")
        if (name.isBlank() || key.isBlank() || lat.isBlank() || lon.isBlank()) return null
        XiaomiWeatherCity(name, key, lat, lon)
    }.getOrNull()

    fun parseWeather(raw: String, cityName: String = ""): WeatherData? = runCatching {
        val root = JSONObject(raw)
        val current = root.optJSONObject("current") ?: return null
        val daily = root.optJSONObject("forecastDaily")
        val temp = current.optJSONObject("temperature")?.optString("value")?.toIntOrNull()
            ?: return null
        val code = current.optString("weather")
        val condition = weatherText(code).ifBlank {
            val dailyCode = daily?.optJSONObject("weather")?.optJSONArray("value")?.optJSONObject(0)?.optString("from")
            weatherText(dailyCode)
        }
        val feelTemp = current.optJSONObject("feelsLike")?.optString("value")?.toIntOrNull()
        val windObj = current.optJSONObject("wind")
        val wind = windText(
            windObj?.optJSONObject("speed")?.optString("value"),
            windObj?.optJSONObject("direction")?.optString("value")
        )
        val dayRange = daily?.optJSONObject("temperature")?.optJSONArray("value")?.optJSONObject(0)
        val tempMax = dayRange?.optString("from")?.toIntOrNull()
        val tempMin = dayRange?.optString("to")?.toIntOrNull()
        val aqi = root.optJSONObject("aqi")?.optString("aqi")?.toIntOrNull()
            ?: daily?.optJSONObject("aqi")?.optJSONArray("value")?.optInt(0)?.takeIf { it > 0 }
        val alert = parseAlert(root.optJSONArray("alerts"))
        WeatherData(
            temp = temp,
            condition = condition,
            feelTemp = feelTemp,
            wind = wind,
            tempMin = tempMin,
            tempMax = tempMax,
            city = cityName.trim(),
            aqi = aqi,
            aqiText = WeatherRowMapper.aqiTextOf(aqi),
            alert = alert
        )
    }.getOrNull()

    fun parseAlert(alerts: JSONArray?): String {
        if (alerts == null || alerts.length() == 0) return ""
        val parts = (0 until alerts.length()).mapNotNull { index ->
            val alert = alerts.optJSONObject(index) ?: return@mapNotNull null
            val title = alert.optString("title").ifBlank { alert.optString("type") }
            val desc = alert.optString("description")
            listOf(title, desc).map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString("：")
                .takeIf { it.isNotBlank() }
        }
        return parts.joinToString("；")
    }

    fun parseIpCity(raw: String): String? {
        val text = raw.trim().substringAfter("{", "").let { if (it.isEmpty()) "" else "{$it" }
        return runCatching {
            val json = JSONObject(text)
            val city = json.optString("city").trim()
            val province = json.optString("pro").trim()
            city.ifBlank { province }.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun parseVoreIpCity(raw: String): String? = runCatching {
        val json = JSONObject(raw)
        val data = json.optJSONObject("ipdata") ?: return null
        listOf(data.optString("info3"), data.optString("info2"), data.optString("info1"))
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() }
    }.getOrNull()

    fun citySearchUrl(cityName: String): String =
        "$BASE/location/city/search?name=${urlEncode(cityName)}&locale=zh_cn"

    fun weatherUrl(city: XiaomiWeatherCity): String =
        "$BASE/weather/all?latitude=${urlEncode(city.latitude)}&longitude=${urlEncode(city.longitude)}" +
            "&locationKey=${urlEncode(city.locationKey)}&days=5&appKey=$APP_KEY&sign=$SIGN&isGlobal=false&locale=zh_cn"

    fun citySearch(cityName: String): XiaomiWeatherCity? {
        val raw = httpGet(citySearchUrl(cityName)) ?: return null
        return parseCitySearch(raw)
    }

    fun weather(city: XiaomiWeatherCity): WeatherData? {
        val raw = httpGet(weatherUrl(city)) ?: return null
        return parseWeather(raw, city.name)
    }

    fun ipCity(): String? {
        val raw = httpGet("https://whois.pconline.com.cn/ipJson.jsp?json=true", Charset.forName("GBK")) ?: return null
        parseIpCity(raw)?.let { if (it.isNotBlank()) return it }
        val fallback = httpGet("https://api.vore.top/api/IPdata?ip=&type=json") ?: return null
        return parseVoreIpCity(fallback)
    }

    private fun urlEncode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun httpGet(url: String, charset: Charset = Charsets.UTF_8): String? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "MiuiWeather/1.0 (Android)")
                setRequestProperty("Accept-Encoding", "identity")
            }
            val code = connection.responseCode
            if (code !in 200..299) return null
            val bytes = connection.inputStream.use { it.readBytes() }
            String(bytes, charset)
        } catch (t: Throwable) {
            Log.w("HyperBrief-Weather", "GET failed: ${t.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }
}

class WeatherProviderClient(
    private val context: Context,
    private val weatherFetcher: (XiaomiWeatherCity) -> WeatherData? = XiaomiWeatherApi::weather,
    private val ipCityResolver: () -> String? = XiaomiWeatherApi::ipCity,
    private val cityResolver: (String) -> XiaomiWeatherCity? = XiaomiWeatherApi::citySearch
) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun getWeather(): WeatherData? = synchronized(lock) {
        val now = System.currentTimeMillis()
        val cached = WeatherSnapshotCodec.decode(prefs.getString(KEY_CACHE, null))
        val cachedAt = prefs.getLong(KEY_CACHE_TIME, 0L)
        if (cached != null && now - cachedAt in 0..CACHE_TTL_MS) return cached

        val city = resolveCity(now)
        val fresh = if (city != null) {
            weatherFetcher(city)?.also { saveCache(it, now) }
        } else null
        fresh ?: cached?.takeIf { now - cachedAt in 0..STALE_TTL_MS }
    }

    private fun resolveCity(now: Long): XiaomiWeatherCity? {
        val saved = runCatching {
            val json = JSONObject(prefs.getString(KEY_CITY, null) ?: return@runCatching null)
            val city = XiaomiWeatherCity(
                name = json.optString("name"),
                locationKey = json.optString("locationKey"),
                latitude = json.optString("latitude"),
                longitude = json.optString("longitude")
            )
            city.takeIf { it.locationKey.isNotBlank() && it.latitude.isNotBlank() && it.longitude.isNotBlank() }
        }.getOrNull()
        val savedAt = prefs.getLong(KEY_CITY_TIME, 0L)
        if (saved != null && now - savedAt in 0..CITY_TTL_MS) return saved

        val cityName = ipCityResolver()
        val found = cityName?.let { cityResolver(it) }
        if (found != null) {
            prefs.edit().putString(KEY_CITY, JSONObject().apply {
                put("name", found.name)
                put("locationKey", found.locationKey)
                put("latitude", found.latitude)
                put("longitude", found.longitude)
            }.toString()).putLong(KEY_CITY_TIME, now).apply()
            return found
        }
        return saved
    }

    private fun saveCache(data: WeatherData, now: Long) {
        prefs.edit()
            .putString(KEY_CACHE, WeatherSnapshotCodec.encode(data))
            .putLong(KEY_CACHE_TIME, now)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "hyperbrief_weather_api"
        private const val KEY_CACHE = "weather_cache"
        private const val KEY_CACHE_TIME = "weather_cache_time"
        private const val KEY_CITY = "city_cache"
        private const val KEY_CITY_TIME = "city_cache_time"
        private const val CACHE_TTL_MS = 10 * 60 * 1000L
        private const val STALE_TTL_MS = 6 * 60 * 60 * 1000L
        private const val CITY_TTL_MS = 24 * 60 * 60 * 1000L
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
