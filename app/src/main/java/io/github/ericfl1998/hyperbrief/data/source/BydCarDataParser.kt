package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarData
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * 比亚迪王朝 / 海洋 App 车辆信息解析器。
 * 适配多种可能的存储形态：JSON 缓存、MMKV/SharedPreferences 文本、SQLite 行、桌面小组件文本。
 */
internal object BydCarDataParser {
    private val BATTERY_KEYS = setOf(
        "batterylevel", "battery_level", "batterypercent", "battery_percent", "soc",
        "socpercent", "soc_percent", "electricquantity", "electric_quantity", "battery",
        "remainbattery", "remain_battery", "batteryvalue", "battery_value",
        "elecpercent", "elec_percent", "electricitypercent", "electricity_percent",
        "powerpercent", "power_percent", "remainingpower", "remaining_power", "batterysoc"
    )
    private val RANGE_KEYS = setOf(
        "range", "remainingrange", "remaining_range", "remainrange", "remain_range",
        "endurance", "electricrange", "electric_range", "evrange", "ev_range",
        "batteryrange", "battery_range", "remainmileage", "remain_mileage", "leftrange",
        "drivingrange", "driving_range", "cltcrange", "cltc_range", "mileagerange",
        "endurancemileage", "endurance_mileage", "evendurance", "ev_endurance", "remaindistance",
        "remain_distance", "electricendurance", "electric_endurance", "pureelectricrange",
        "pure_electric_range", "pureelectricmileage", "pure_electric_mileage", "evrange",
        "ev_range", "batteryendurance", "battery_endurance", "batteryendurancemileage",
        "totalendurancemileage", "oilendurancemileage", "vehiclesrange", "vehicles_range",
        "totalendurance"
    )
    private val TOTAL_MILEAGE_KEYS = setOf(
        "accumulatedmileage", "accumulated_mileage", "totalmileage", "total_mileage",
        "odometer", "totaldistance", "total_distance", "mileage", "currentmileage",
        "current_mileage", "total_mileage", "totalmileagekm", "total_travel_mileage",
        "totaltravelmileage", "drivenmileage", "driven_mileage"
    )
    private val INSIDE_TEMP_KEYS = setOf(
        "insidetemp", "inside_temp", "incartemp", "in_car_temp", "indoortemp", "indoor_temp",
        "cabintemp", "cabin_temp", "carinsidetemp", "car_inside_temp", "insidetemperature",
        "inside_temperature", "intemperature", "innertemp", "car_temperature", "cartemperature",
        "insidetemperature", "inside_car_temp", "incartemperature"
    )
    private val OUTSIDE_TEMP_KEYS = setOf(
        "outsidetemp", "outside_temp", "outdoortemp", "outdoor_temp", "outsidetemperature",
        "outside_temperature", "envtemp", "env_temp", "externaltemp", "external_temp",
        "outsidetemperature", "outside_car_temp", "outdoortemperature"
    )
    private val CHARGE_KEYS = setOf(
        "chargestate", "charge_state", "charging", "ischarging", "is_charging", "chargestatus",
        "charge_status", "batterychargestatus", "battery_charge_status", "chargingstatus",
        "charging_status", "batterystatus", "battery_status"
    )
    private val MODEL_KEYS = setOf(
        "carmodel", "car_model", "vehiclemodel", "vehicle_model", "carname", "car_name",
        "vehiclename", "vehicle_name", "modelname", "model_name", "seriesname", "series_name",
        "carSeriesName".lowercase(), "vehiclenamealias", "aliasname", "autoname"
    )
    private val TIRE_KEYS = setOf(
        "tirepressure", "tyrepressure", "tpms", "frontlefttirepressure", "frontrighttirepressure",
        "rearlefttirepressure", "rearrighttirepressure", "tirepressures", "tyrepressures",
        "frontleftpressure", "frontrightpressure", "rearleftpressure", "rearrightpressure",
        "tyrePressure", "tyre_pressure", "tire_pressure", "tire_pressure_map"
    )
    private val RANGE_PRIORITY_KEYS = listOf(
        "totalendurancemileage", "endurancemileage", "batteryendurancemileage",
        "evendurance", "remainingrange", "remaindistance", "endurance"
    )
    private val ALL_KEYS = BATTERY_KEYS + RANGE_KEYS + TOTAL_MILEAGE_KEYS + INSIDE_TEMP_KEYS +
        OUTSIDE_TEMP_KEYS + CHARGE_KEYS + MODEL_KEYS + TIRE_KEYS
    private val KEYWORDS = listOf(
        "batteryLevel", "batteryPercent", "elecPercent", "accumulatedMileage", "totalMileage",
        "remainingRange", "enduranceMileage", "evEndurance", "totalEnduranceMileage",
        "batteryEnduranceMileage", "oilEnduranceMileage", "vehiclesRange", "range",
        "currentMileage", "insideTemp", "insideTemperature", "outsideTemp", "outsideTemperature",
        "chargeState", "carInfoJson", "vehicleData",
        "tirePressure", "tyrePressure", "tpms", "frontLeftTirePressure", "rearLeftTirePressure",
        "胎压"
    )

    fun parse(raw: String, now: Long = System.currentTimeMillis()): CarData? {
        if (raw.isBlank()) return null
        val best = extractBestJson(raw)?.let { parseObject(it, now) }
        if (best != null) return best
        return parseTextFallback(raw, now)
    }

    fun parseObject(obj: JSONObject, now: Long = System.currentTimeMillis()): CarData? {
        val battery = findPositiveNumber(obj, BATTERY_KEYS)?.let { normalizeBattery(it) }
        val range = (RANGE_PRIORITY_KEYS.firstNotNullOfOrNull { key -> findPositiveByKey(obj, key) }
            ?: findPositiveNumber(obj, RANGE_KEYS))?.let { normalizeDistanceKm(it) }
        val mileage = findPositiveNumber(obj, TOTAL_MILEAGE_KEYS)?.let { normalizeMileageKm(it) }
        val inside = findNumber(obj, INSIDE_TEMP_KEYS)?.takeIf { it in -50.0..80.0 }
        val outside = findNumber(obj, OUTSIDE_TEMP_KEYS)?.takeIf { it in -60.0..80.0 }
        val charge = findChargeState(obj)
        val model = findString(obj, MODEL_KEYS).orEmpty().trim().take(30)
        val tires = TirePressureParser.parseJson(obj)
        return CarData(
            model = model,
            batteryPercent = battery,
            remainingRangeKm = range,
            totalMileageKm = mileage,
            insideTempC = inside,
            outsideTempC = outside,
            chargeState = charge,
            frontLeftTireKpa = tires.frontLeftKpa,
            frontRightTireKpa = tires.frontRightKpa,
            rearLeftTireKpa = tires.rearLeftKpa,
            rearRightTireKpa = tires.rearRightKpa,
            updatedAt = now
        ).takeIf { it.hasData }
    }

    fun parseWidgetTexts(texts: List<String>, now: Long = System.currentTimeMillis()): CarData? {
        if (texts.isEmpty()) return null
        val joined = texts.joinToString(" ")
        val parsed = parse(joined, now)
        val battery = Regex("""(\d{1,3})\s*%""").find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?.takeIf { it in 0..100 } ?: parsed?.batteryPercent
        val kmTokens = Regex("""(\d{1,5}(?:\.\d+)?)\s*(?:km|KM|公里)""").findAll(joined)
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        val range = when {
            joined.contains("续航") || joined.contains("剩余") -> kmTokens.firstOrNull()?.roundToInt()
            kmTokens.size >= 1 -> kmTokens[0].roundToInt()
            else -> parsed?.remainingRangeKm
        }
        val mileage = when {
            joined.contains("总里程") || joined.contains("累计里程") || joined.contains("里程") -> kmTokens.lastOrNull()?.roundToInt()
            kmTokens.size >= 2 -> kmTokens[1].roundToInt()
            else -> parsed?.totalMileageKm?.roundToInt()
        }
        val insideTemp = Regex("""(?:车内温度|车内|温度)\s*[:：]?\s*(-?\d{1,2}(?:\.\d+)?)\s*(?:℃|°C|度)?""")
            .find(joined)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.takeIf { it in -50.0..80.0 }
            ?: parsed?.insideTempC
        val outsideTemp = Regex("""(?:车外温度|车外|室外温度)\s*[:：]?\s*(-?\d{1,2}(?:\.\d+)?)\s*(?:℃|°C|度)?""")
            .find(joined)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.takeIf { it in -60.0..80.0 }
            ?: parsed?.outsideTempC
        val charging = when {
            joined.contains("充电中") || joined.contains("正在充电") -> 1
            joined.contains("未充电") || joined.contains("未在充电") -> 0
            else -> parsed?.chargeState
        }
        val model = Regex("""(汉|唐|宋|秦|元|海豹|海豚|海鸥|驱逐舰|护卫舰|腾势|仰望|方程豹)[A-Za-z0-9\s]{0,12}""")
            .find(joined)?.value?.trim()?.take(30).orEmpty().ifBlank { parsed?.model.orEmpty() }
        val tires = TirePressureParser.parseText(joined)
        return CarData(
            model = model,
            batteryPercent = battery,
            remainingRangeKm = range,
            totalMileageKm = mileage?.toDouble(),
            insideTempC = insideTemp,
            outsideTempC = outsideTemp,
            chargeState = charging,
            frontLeftTireKpa = tires.frontLeftKpa,
            frontRightTireKpa = tires.frontRightKpa,
            rearLeftTireKpa = tires.rearLeftKpa,
            rearRightTireKpa = tires.rearRightKpa,
            updatedAt = now
        ).takeIf { it.hasData }
    }

    internal fun parseFromMap(map: Map<*, *>, now: Long = System.currentTimeMillis()): CarData? {
        val obj = runCatching { mapToJson(map, 0) as? JSONObject }.getOrNull() ?: return null
        return parseObject(obj, now)
    }

    private fun parseTextFallback(text: String, now: Long): CarData? {
        fun valueFor(vararg keys: String): Double? {
            for (key in keys) {
                val escaped = Regex.escape(key)
                val match = Regex("""(?i)"?$escaped"?\s*[:=]\s*"?(-?\d+(?:\.\d+)?)""").find(text) ?: continue
                match.groupValues[1].toDoubleOrNull()?.let { return it }
            }
            return null
        }
        val battery = valueFor("batteryLevel", "batteryPercent", "soc", "电量")?.roundToInt()?.takeIf { it in 0..100 }
        val range = valueFor("remainingRange", "range", "endurance", "续航")?.roundToInt()?.takeIf { it >= 0 }
        val mileage = valueFor("accumulatedMileage", "totalMileage", "odometer", "总里程", "累计里程")?.takeIf { it >= 0 }
        val inside = valueFor("insideTemp", "insideTemperature", "车内温度")?.takeIf { it in -50.0..80.0 }
        val outside = valueFor("outsideTemp", "outsideTemperature", "车外温度")?.takeIf { it in -60.0..80.0 }
        val charge = when {
            Regex("""(?i)"?(charging|isCharging)"?\s*[:=]\s*true""").containsMatchIn(text) -> 1
            text.contains("充电中") || text.contains("正在充电") -> 1
            else -> valueFor("chargeState", "chargeStatus", "batteryChargeStatus")?.toInt()
        }
        val model = Regex("""(?i)"?(carModel|carName|vehicleModel|vehicleName|seriesName)"?\s*[:=]\s*"([^"]{1,40})"""")
            .find(text)?.groupValues?.getOrNull(2)?.trim()?.take(30).orEmpty()
        val tires = TirePressureParser.parseText(text)
        if (battery == null && range == null && mileage == null && inside == null && outside == null && !tires.hasData) return null
        return CarData(
            model = model,
            batteryPercent = battery,
            remainingRangeKm = range,
            totalMileageKm = mileage,
            insideTempC = inside,
            outsideTempC = outside,
            chargeState = charge,
            frontLeftTireKpa = tires.frontLeftKpa,
            frontRightTireKpa = tires.frontRightKpa,
            rearLeftTireKpa = tires.rearLeftKpa,
            rearRightTireKpa = tires.rearRightKpa,
            updatedAt = now
        ).takeIf { it.hasData }
    }

    private fun extractBestJson(raw: String): JSONObject? {
        val starts = mutableListOf<Int>()
        KEYWORDS.forEach { keyword ->
            var from = 0
            var count = 0
            while (count < 6) {
                val index = raw.indexOf(keyword, from)
                if (index < 0) break
                val brace = raw.lastIndexOf('{', index)
                if (brace >= 0 && raw.length - brace <= 200_000) starts += brace
                from = index + keyword.length
                count++
            }
        }
        if (starts.isEmpty()) return null
        var best: JSONObject? = null
        var bestScore = 0
        starts.distinct().sorted().take(40).forEach { start ->
            val end = findMatchingBrace(raw, start)
            if (end > start) {
                val obj = runCatching { JSONObject(raw.substring(start, end + 1)) }.getOrNull()
                if (obj != null) {
                    val score = scoreObject(obj)
                    if (score > bestScore) {
                        bestScore = score
                        best = obj
                    }
                }
            }
        }
        return best
    }

    private fun scoreObject(obj: JSONObject): Int {
        var score = 0
        for (key in obj.keys()) {
            val lower = key.lowercase()
            if (lower in ALL_KEYS) score += 3
            val value = obj.opt(key)
            if (value is JSONObject) score += scoreObject(value)
            else if (value is JSONArray && value.length() > 0) {
                val first = value.optJSONObject(0)
                if (first != null) score += scoreObject(first)
            }
        }
        return score
    }

    private fun findMatchingBrace(text: String, start: Int): Int {
        var depth = 0
        var inString = false
        var escaped = false
        var i = start
        val endLimit = minOf(text.length, start + 200_000)
        while (i < endLimit) {
            val ch = text[i]
            if (inString) {
                if (escaped) escaped = false
                else if (ch == '\\') escaped = true
                else if (ch == '"') inString = false
            } else {
                when (ch) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return i
                    }
                }
            }
            i++
        }
        return -1
    }

    private fun findValue(
        node: Any?,
        keys: Set<String>,
        depth: Int = 0
    ): Any? {
        if (depth > 5 || node == null) return null
        when (node) {
            is JSONObject -> {
                val it = node.keys()
                while (it.hasNext()) {
                    val key = it.next()
                    if (key.lowercase() in keys) {
                        val value = node.opt(key)
                        if (value != null && value != JSONObject.NULL) return value
                    }
                }
                val it2 = node.keys()
                while (it2.hasNext()) {
                    val child = node.opt(it2.next())
                    findValue(child, keys, depth + 1)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findValue(node.opt(i), keys, depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    private fun findNumber(obj: JSONObject, keys: Set<String>): Double? {
        val value = findValue(obj, keys) ?: return null
        return toDouble(value)
    }

    private fun findPositiveByKey(obj: JSONObject, key: String): Double? {
        val values = mutableListOf<Double>()
        collectNumbers(obj, setOf(key), 0, values)
        return values.firstOrNull { it > 0.0 }
    }

    private fun findPositiveNumber(obj: JSONObject, keys: Set<String>): Double? {
        val values = mutableListOf<Double>()
        collectNumbers(obj, keys, 0, values)
        return values.firstOrNull { it > 0.0 }
    }

    private fun collectNumbers(node: Any?, keys: Set<String>, depth: Int, out: MutableList<Double>) {
        if (depth > 5 || node == null) return
        when (node) {
            is JSONObject -> {
                val iterator = node.keys()
                while (iterator.hasNext()) {
                    val key = iterator.next()
                    val value = node.opt(key)
                    if (key.lowercase() in keys) toDouble(value)?.let { out += it }
                    if (value is JSONObject || value is JSONArray) collectNumbers(value, keys, depth + 1, out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) collectNumbers(node.opt(i), keys, depth + 1, out)
            }
        }
    }

    private fun findString(obj: JSONObject, keys: Set<String>): String? {
        val value = findValue(obj, keys) ?: return null
        return when (value) {
            is String -> value.trim().takeIf { it.isNotBlank() }
            is JSONObject -> listOf("name", "carName", "vehicleName", "modelName", "seriesName")
                .firstNotNullOfOrNull { key -> value.optString(key).trim().takeIf { it.isNotBlank() } }
            else -> value.toString().trim().takeIf { it.isNotBlank() }
        }
    }

    private fun findChargeState(obj: JSONObject): Int? {
        val value = findValue(obj, CHARGE_KEYS) ?: return null
        return when (value) {
            is Boolean -> if (value) 1 else 0
            is Number -> value.toInt().takeIf { it >= 0 }
            is String -> when {
                value.contains("充电中") || value.equals("charging", ignoreCase = true) || value.equals("true", ignoreCase = true) -> 1
                value.contains("未充电") || value.equals("not_charging", ignoreCase = true) || value.equals("false", ignoreCase = true) -> 0
                else -> value.trim().toIntOrNull()?.takeIf { it >= 0 }
            }
            else -> null
        }
    }

    private fun toDouble(value: Any?): Double? = when (value) {
        is Number -> value.toDouble()
        is String -> value
            .replace(",", "")
            .replace("℃", "")
            .replace("%", "")
            .replace(Regex("(?i)\\s*(km|公里|kwh|度)\\s*$"), "")
            .trim()
            .toDoubleOrNull()
        else -> null
    }

    private fun normalizeBattery(value: Double): Int? {
        val percent = if (value in 0.0..1.0 && value > 0.0) (value * 100).roundToInt() else value.roundToInt()
        return percent.takeIf { it in 0..100 }
    }

    private fun normalizeDistanceKm(value: Double): Int? {
        if (value <= 0.0) return null
        val km = when {
            value > 100_000 -> value / 1000.0
            value > 2_000 -> value / 10.0
            else -> value
        }
        return km.roundToInt().takeIf { it in 1..2000 }
    }

    private fun normalizeMileageKm(value: Double): Double? {
        val km = if (value > 10_000_000) value / 1000.0 else value
        return km.takeIf { it in 0.0..2_000_000.0 }
    }

    private fun mapToJson(value: Any?, depth: Int): Any? {
        if (depth > 3 || value == null) return null
        return when (value) {
            is Number, is Boolean, is String -> value
            is Map<*, *> -> JSONObject().apply {
                value.entries.take(120).forEach { (k, v) ->
                    val key = k?.toString() ?: return@forEach
                    val converted = mapToJson(v, depth + 1)
                    if (converted != null) put(key, converted)
                }
            }
            is Iterable<*> -> JSONArray().apply {
                value.take(40).forEach { item -> mapToJson(item, depth + 1)?.let { put(it) } }
            }
            is Array<*> -> JSONArray().apply {
                value.take(40).forEach { item -> mapToJson(item, depth + 1)?.let { put(it) } }
            }
            else -> value.toString().takeIf { it.length <= 1000 }
        }
    }
}
