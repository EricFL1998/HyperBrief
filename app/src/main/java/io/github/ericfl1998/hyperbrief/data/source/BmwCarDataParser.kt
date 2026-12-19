package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarData
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * My BMW（Flutter 版）车辆状态解析器。
 *
 * 数据来自 My BMW 进程内 LSPosed Hook 解密后的 SharedPreferences 字符串。
 * 兼容 BMW 接口风格的嵌套 JSON：chargingLevelPercent / remainingRangeElectricKm /
 * mileageInKm / tirePressure / chargingStatus 等，同时兼容 ValueWithUnit 包装对象。
 */
internal object BmwCarDataParser {

    private val BATTERY_KEYS = listOf(
        "charginglevelpercent", "charginglevel", "charginglevelhv", "stateofchargepercentage",
        "stateofchargepercent", "stateofcharge", "soc", "batterylevelpercent", "batterylevel",
        "batterypercent", "batterypercentage"
    )
    private val RANGE_KEYS = listOf(
        "remainingrangeelectrickm", "electricrangekm", "remainingrangeelectric", "electricrange",
        "remainingrange", "remainingrangekm", "rangekm", "remainingrangefuelkm", "fuelrangekm",
        "fuelrange", "remainingrangetotal", "totalrange", "range"
    )
    private val MILEAGE_KEYS = listOf(
        "mileageinkm", "mileage", "currentmileage", "totalmileage", "odometer"
    )
    private val CHARGE_KEYS = listOf(
        "chargingstatus", "chargingstate", "ischarging", "charging", "chargestate"
    )
    private val MODEL_KEYS = listOf(
        "modelname", "modeldescription", "vehiclemodel", "carmodel", "model", "seriesname", "series"
    )
    private val INSIDE_TEMP_KEYS = listOf(
        "cabin temperature", "cabintemperature", "insidetemperature", "interiortemperature",
        "hvacinsidetemperature", "incartemperature"
    ).map { it.replace(" ", "") }
    private val OUTSIDE_TEMP_KEYS = listOf(
        "outsidetemperature", "exteriortemperature", "externaltemperature", "ambienttemperature"
    )
    private val HINT_KEYS = listOf(
        "charginglevel", "remainingrange", "electricrange", "stateofcharge", "tirepressure",
        "mileageinkm", "fuellevel", "chargingstatus", "batterypercent", "odometer"
    )

    fun looksLikeVehicleData(raw: String): Boolean {
        if (raw.length < 16 || raw.length > 400_000) return false
        if (!raw.contains('{') && !raw.contains(':')) return false
        val lower = raw.lowercase()
        return HINT_KEYS.any { lower.contains(it) }
    }

    fun parse(raw: String, now: Long = System.currentTimeMillis()): CarData? {
        if (raw.isBlank()) return null
        val whole = runCatching { JSONObject(raw) }.getOrNull()
        if (whole != null) parseObject(whole, now)?.let { return it }
        val root = extractBestJson(raw)
        if (root != null) parseObject(root, now)?.let { return it }
        return parseTextFallback(raw, now)
    }

    fun parseObject(obj: JSONObject, now: Long = System.currentTimeMillis()): CarData? {
        val battery = findNumber(obj, BATTERY_KEYS)?.let { normalizeBattery(it) }
        val fuel = findFuelPercent(obj)
        val range = findNumber(obj, RANGE_KEYS)?.let { normalizeDistanceKm(it) }
        val mileage = findNumber(obj, MILEAGE_KEYS)?.takeIf { it >= 0.0 }?.let { normalizeMileageKm(it) }
        val inside = findNumber(obj, INSIDE_TEMP_KEYS)?.takeIf { it in -50.0..80.0 }
        val outside = findNumber(obj, OUTSIDE_TEMP_KEYS)?.takeIf { it in -60.0..80.0 }
        val charge = findChargeState(obj)
        val model = findString(obj, MODEL_KEYS).orEmpty().trim().take(30)
        val tires = TirePressureParser.parseJson(obj)
        return CarData(
            model = model,
            batteryPercent = battery,
            fuelPercent = fuel,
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

    /** My BMW 桌面小组件只提供文本时使用。 */
    fun parseWidgetTexts(texts: List<String>, now: Long = System.currentTimeMillis()): CarData? {
        if (texts.isEmpty()) return null
        val joined = texts.joinToString(" ")
        val parsed = parse(joined, now)
        val battery = Regex("""(\d{1,3})\s*%""").find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?.takeIf { it in 0..100 } ?: parsed?.batteryPercent
        val fuel = parsed?.fuelPercent
        val kmTokens = Regex("""(\d{1,5}(?:\.\d+)?)\s*(?:km|KM|公里)""").findAll(joined)
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        val range = when {
            joined.contains("续航") || joined.contains("剩余") -> kmTokens.firstOrNull()?.roundToInt()
            kmTokens.isNotEmpty() -> kmTokens.first().roundToInt()
            else -> parsed?.remainingRangeKm
        }?.takeIf { it in 0..2000 }
        val mileage = when {
            joined.contains("总里程") || joined.contains("累计里程") || joined.contains("里程") ->
                kmTokens.lastOrNull()?.roundToInt()
            kmTokens.size >= 2 -> kmTokens[1].roundToInt()
            else -> parsed?.totalMileageKm?.roundToInt()
        }?.takeIf { it >= 0 }
        val tires = TirePressureParser.parseText(joined)
        return CarData(
            model = parsed?.model.orEmpty(),
            batteryPercent = battery,
            fuelPercent = fuel,
            remainingRangeKm = range,
            totalMileageKm = mileage?.toDouble(),
            insideTempC = parsed?.insideTempC,
            outsideTempC = parsed?.outsideTempC,
            chargeState = parsed?.chargeState,
            frontLeftTireKpa = tires.frontLeftKpa,
            frontRightTireKpa = tires.frontRightKpa,
            rearLeftTireKpa = tires.rearLeftKpa,
            rearRightTireKpa = tires.rearRightKpa,
            updatedAt = now
        ).takeIf { it.hasData }
    }

    private fun parseTextFallback(raw: String, now: Long): CarData? {
        fun valueFor(vararg keys: String): Double? {
            for (key in keys) {
                val escaped = Regex.escape(key)
                val match = Regex("""(?i)"?$escaped"?\s*[:=]\s*"?(-?\d+(?:\.\d+)?)""").find(raw) ?: continue
                match.groupValues[1].toDoubleOrNull()?.let { return it }
            }
            return null
        }
        val battery = valueFor(
            "chargingLevelPercent", "chargingLevel", "stateOfChargePercentage", "stateOfCharge",
            "batteryLevelPercent", "batteryLevel", "soc"
        )?.roundToInt()?.takeIf { it in 0..100 }
        val range = valueFor(
            "remainingRangeElectricKm", "electricRangeKm", "remainingRange", "remainingRangeKm",
            "rangeKm", "range"
        )?.roundToInt()?.takeIf { it in 0..2000 }
        val mileage = valueFor("mileageInKm", "currentMileage", "mileage", "totalMileage", "odometer")?.takeIf { it >= 0 }
        val fuel = valueFor("fuelLevelPercent", "fuelLevel", "combustionFuelLevelPercent")
            ?.roundToInt()?.takeIf { it in 0..100 }
        val charge = when {
            Regex("""(?i)"?(isCharging|charging)"?\s*[:=]\s*true""").containsMatchIn(raw) -> 1
            Regex("""(?i)"?chargingStatus"?\s*[:=]\s*"?CHARGING""").containsMatchIn(raw) -> 1
            raw.contains("充电中") -> 1
            else -> null
        }
        val model = Regex("""(?i)"?(modelName|model|seriesName)"?\s*[:=]\s*"([^"]{1,40})"""")
            .find(raw)?.groupValues?.getOrNull(2)?.trim()?.take(30).orEmpty()
        val tires = TirePressureParser.parseText(raw)
        if (battery == null && range == null && mileage == null && charge == null && !tires.hasData) return null
        return CarData(
            model = model,
            batteryPercent = battery,
            fuelPercent = fuel,
            remainingRangeKm = range,
            totalMileageKm = mileage,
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
        HINT_KEYS.forEach { keyword ->
            var from = 0
            var count = 0
            while (count < 6) {
                val index = raw.indexOf(keyword, from, ignoreCase = true)
                if (index < 0) break
                var brace = raw.lastIndexOf('{', index)
                repeat(5) {
                    if (brace >= 0 && raw.length - brace <= 400_000) starts += brace
                    brace = if (brace > 0) raw.lastIndexOf('{', brace - 1) else -1
                }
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
        val keys = obj.keys()
        while (keys.hasNext()) {
            val rawKey = keys.next()
            val key = normalizeKey(rawKey)
            if (BATTERY_KEYS.contains(key) || RANGE_KEYS.contains(key) || MILEAGE_KEYS.contains(key) ||
                CHARGE_KEYS.contains(key) || key.contains("tirepressure") || key.contains("tyrepressure")
            ) score += 3
            val value = obj.opt(rawKey)
            if (value is JSONObject) score += scoreObject(value)
            else if (value is JSONArray && value.length() > 0) {
                value.optJSONObject(0)?.let { score += scoreObject(it) }
            }
        }
        return score
    }

    private fun findMatchingBrace(text: String, start: Int): Int {
        var depth = 0
        var inString = false
        var escaped = false
        var i = start
        val endLimit = minOf(text.length, start + 400_000)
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

    private fun findNumber(obj: JSONObject, keys: List<String>): Double? {
        keys.forEach { alias ->
            val value = findValue(obj, alias) ?: return@forEach
            toDouble(value)?.let { return it }
        }
        return null
    }

    private fun findValue(node: Any?, alias: String, depth: Int = 0): Any? {
        if (depth > 7 || node == null) return null
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (matchesKey(key, alias)) {
                        val value = node.opt(key)
                        if (value != null && value != JSONObject.NULL) return value
                    }
                }
                val children = node.keys()
                while (children.hasNext()) {
                    findValue(node.opt(children.next()), alias, depth + 1)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findValue(node.opt(i), alias, depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    private fun findString(obj: JSONObject, keys: List<String>): String? {
        keys.forEach { alias ->
            val value = findValue(obj, alias) ?: return@forEach
            val candidate = when (value) {
                is String -> value
                is JSONObject -> listOf("name", "value", "modelName", "description")
                    .firstNotNullOfOrNull { key -> value.optString(key).takeIf { it.isNotBlank() } }
                else -> value.toString()
            }?.trim()?.takeIf { it.isNotBlank() } ?: return@forEach
            return candidate
        }
        return null
    }

    /**
     * My BMW 车辆状态把燃油量存为 combustionFuelLevel: {"a": {...range...}, "b": 33}，
     * 其中 b 为油量百分比；其他接口版本直接给 fuelLevel / fuelLevelPercent。
     */
    private fun findFuelPercent(obj: JSONObject): Int? {
        val aliases = listOf("fuellevel", "fuellevelpercent", "remainingfuelpercent", "fuelpercent")
        aliases.forEach { alias ->
            val value = findValue(obj, alias) ?: return@forEach
            val percent = when (value) {
                is JSONObject -> listOf("b", "percent", "level", "value").firstNotNullOfOrNull { key ->
                    value.opt(key)?.let { toDouble(it) }?.roundToInt()?.takeIf { it in 0..100 }
                }
                else -> toDouble(value)?.let { normalizeBattery(it) }
            }
            if (percent != null) return percent
        }
        return null
    }

    private fun findChargeState(obj: JSONObject): Int? {
        CHARGE_KEYS.forEach { alias ->
            val value = findValue(obj, alias) ?: return@forEach
            parseChargeState(value)?.let { return it }
        }
        return null
    }

    private fun parseChargeState(value: Any?): Int? = when (value) {
        is Boolean -> if (value) 1 else 0
        is Number -> value.toInt().takeIf { it == 0 || it == 1 }
        is String -> {
            val text = value.trim().uppercase()
            when {
                text == "TRUE" || text == "1" || text == "CHARGING" || text == "ACTIVE" -> 1
                text.contains("NOT_CHARGING") || text.contains("NOTCHARGING") -> 0
                text == "FALSE" || text == "0" || text == "PLUGGED_IN" || text == "COMPLETE" ||
                    text.startsWith("FINISHED") || text == "FULLY_CHARGED" || text == "DEFAULT" -> 0
                text.contains("CHARG") -> 1
                else -> null
            }
        }
        else -> null
    }

    private fun matchesKey(key: String, alias: String): Boolean {
        val normalized = normalizeKey(key)
        return normalized == alias || (alias.length >= 6 && normalized.endsWith(alias))
    }

    private fun normalizeKey(raw: String): String {
        val builder = StringBuilder(raw.length)
        raw.lowercase().forEach { ch ->
            if (ch.isLetterOrDigit()) builder.append(ch)
        }
        return builder.toString()
    }

    private fun toDouble(value: Any?): Double? = when (value) {
        is Number -> value.toDouble()
        is Boolean -> if (value) 1.0 else 0.0
        is String -> Regex("""-?\d+(?:\.\d+)?""").find(value)?.value?.toDoubleOrNull()
        is JSONObject -> listOf("a", "value", "rawValue", "number", "percentage", "amount")
            .firstNotNullOfOrNull { key -> toDouble(value.opt(key)) }
        else -> null
    }

    private fun normalizeBattery(value: Double): Int? {
        val percent = if (value in 0.0..1.0 && value > 0.0) (value * 100).roundToInt() else value.roundToInt()
        return percent.takeIf { it in 0..100 }
    }

    private fun normalizeDistanceKm(value: Double): Int? {
        if (value < 0.0) return null
        val km = if (value > 10_000.0) value / 1000.0 else value
        return km.roundToInt().takeIf { it in 0..2000 }
    }

    private fun normalizeMileageKm(value: Double): Double? {
        val km = if (value > 10_000_000.0) value / 1000.0 else value
        return km.takeIf { it in 0.0..2_000_000.0 }
    }
}
