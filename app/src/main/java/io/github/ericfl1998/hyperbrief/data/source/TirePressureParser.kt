package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarData
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * 胎压读数，统一归一化为 kPa（便于跨 App 比较和存储）。
 */
internal data class TirePressureReading(
    val frontLeftKpa: Int? = null,
    val frontRightKpa: Int? = null,
    val rearLeftKpa: Int? = null,
    val rearRightKpa: Int? = null
) {
    val hasData: Boolean
        get() = frontLeftKpa != null || frontRightKpa != null || rearLeftKpa != null || rearRightKpa != null

    fun merge(other: TirePressureReading): TirePressureReading = TirePressureReading(
        frontLeftKpa = other.frontLeftKpa ?: frontLeftKpa,
        frontRightKpa = other.frontRightKpa ?: frontRightKpa,
        rearLeftKpa = other.rearLeftKpa ?: rearLeftKpa,
        rearRightKpa = other.rearRightKpa ?: rearRightKpa
    )
}

internal data class TirePressureWarning(
    val positionKey: String,
    val positionLabel: String,
    val kpa: Int,
    val critical: Boolean
) {
    fun describe(): String {
        val level = if (critical) "严重偏低" else "偏低"
        return "${positionLabel}胎压${level} ${formatBar(kpa)}，${if (critical) "请立即检查轮胎" else "建议尽快检查并补气"}"
    }
}

internal enum class PressureUnit { BAR, KPA, PSI, PA }

internal fun CarData.toTirePressureReading(): TirePressureReading = TirePressureReading(
    frontLeftKpa = frontLeftTireKpa,
    frontRightKpa = frontRightTireKpa,
    rearLeftKpa = rearLeftTireKpa,
    rearRightKpa = rearRightTireKpa
)

internal fun formatBar(kpa: Int): String {
    val tenths = (kpa / 10.0).roundToInt()
    return "${tenths / 10}.${tenths % 10} bar"
}

/**
 * 通用胎压解析：兼容 JSON、Map、SharedPreferences 和桌面小组件文本。
 * 支持四个位置分别出现，或者按 左前/右前/左后/右后 顺序的数组/四元组。
 */
internal object TirePressureParser {
    const val LOW_THRESHOLD_KPA = 200
    const val CRITICAL_THRESHOLD_KPA = 160

    private val POSITION_PREFIXES = mapOf(
        "front_left" to listOf("frontleft", "leftfront", "fl", "lf", "左前", "左前轮", "前左", "前左轮"),
        "front_right" to listOf("frontright", "rightfront", "fr", "rf", "右前", "右前轮", "前右", "前右轮"),
        "rear_left" to listOf("rearleft", "leftrear", "rl", "lr", "左后", "左后轮", "后左", "后左轮"),
        "rear_right" to listOf("rearright", "rightrear", "rr", "右后", "右后轮", "后右", "后右轮")
    )
    private val POSITION_SUFFIXES = listOf(
        "tirepressure", "tyrepressure", "tirepress", "tyrepress", "wheelpressure",
        "pressure", "tire", "tyre", "wheel", "胎压", "轮胎压", "压力", "气压"
    )
    private val POSITION_KEYS: Map<String, Set<String>> = POSITION_PREFIXES.mapValues { (_, prefixes) ->
        buildSet {
            val unitSuffixes = listOf("", "bar", "kpa", "psi", "pa", "千帕", "巴")
            prefixes.forEach { prefix ->
                POSITION_SUFFIXES.forEach { suffix ->
                    unitSuffixes.forEach { unit ->
                        add(normalizeKey(prefix + suffix + unit))
                        add(normalizeKey(suffix + unit + prefix))
                    }
                }
            }
        }
    }
    private val SHORT_ALIASES: Map<String, Set<String>> = mapOf(
        "front_left" to setOf("frontleft", "leftfront", "fl", "lf", "左前", "左前轮", "前左", "前左轮"),
        "front_right" to setOf("frontright", "rightfront", "fr", "rf", "右前", "右前轮", "前右", "前右轮"),
        "rear_left" to setOf("rearleft", "leftrear", "rl", "lr", "左后", "左后轮", "后左", "后左轮"),
        "rear_right" to setOf("rearright", "rightrear", "rr", "右后", "右后轮", "后右", "后右轮")
    )
    private val TIRE_CONTAINER_HINTS = listOf("tirepressure", "tyrepressure", "tirepressures", "tyrepressures", "tpms", "tpmsinfo", "tireinfo", "tyreinfo", "tirepressureinfo", "tyrepressureinfo")
    private val LABEL_REGEX = Regex(
        """(左前轮|左前|前左轮|前左|右前轮|右前|前右轮|前右|左后轮|左后|后左轮|后左|右后轮|右后|后右轮|后右)\s*(?:胎压|轮胎压|压力|气压)?\s*[:：=]?\s*(-?\d{1,3}(?:\.\d+)?)\s*(kPa|KPA|kpa|千帕|bar|BAR|Bar|巴|psi|PSI)?"""
    )
    private val ORDERED_REGEX = Regex(
        """(?:胎压|轮胎压|TPMS|tirePressure|tyrePressure)\s*[:：=]?\s*(\d{1,3}(?:\.\d+)?)\s*(kPa|KPA|kpa|千帕|bar|BAR|Bar|巴|psi|PSI)?\s*[/,，、| ]\s*(\d{1,3}(?:\.\d+)?)\s*(?:kPa|KPA|kpa|千帕|bar|BAR|Bar|巴|psi|PSI)?\s*[/,，、| ]\s*(\d{1,3}(?:\.\d+)?)\s*(?:kPa|KPA|kpa|千帕|bar|BAR|Bar|巴|psi|PSI)?\s*[/,，、| ]\s*(\d{1,3}(?:\.\d+)?)\s*(kPa|KPA|kpa|千帕|bar|BAR|Bar|巴|psi|PSI)?""",
        RegexOption.IGNORE_CASE
    )

    private fun normalizeKey(raw: String): String {
        val builder = StringBuilder(raw.length)
        raw.lowercase().forEach { ch ->
            if (ch.isLetterOrDigit()) builder.append(ch)
        }
        return builder.toString()
    }

    fun parseJson(obj: JSONObject): TirePressureReading {
        findTireContainers(obj, 0).forEach { container ->
            val reading = readContainer(container)
            if (reading.hasData) return reading
        }
        val flat = TirePressureReading(
            frontLeftKpa = findJsonValue(obj, "front_left"),
            frontRightKpa = findJsonValue(obj, "front_right"),
            rearLeftKpa = findJsonValue(obj, "rear_left"),
            rearRightKpa = findJsonValue(obj, "rear_right")
        )
        if (flat.hasData) return flat
        return readContainer(obj)
    }

    fun parseMap(map: Map<*, *>): TirePressureReading {
        val flat = TirePressureReading(
            frontLeftKpa = findMapValue(map, "front_left"),
            frontRightKpa = findMapValue(map, "front_right"),
            rearLeftKpa = findMapValue(map, "rear_left"),
            rearRightKpa = findMapValue(map, "rear_right")
        )
        if (flat.hasData) return flat
        map.forEach { (key, value) ->
            val normalized = normalizeKey(key?.toString().orEmpty())
            if (isTireContainerKey(normalized)) {
                val reading = readContainer(value)
                if (reading.hasData) return reading
            }
        }
        map.values.forEach { value ->
            if (value is Map<*, *>) {
                val reading = parseMap(value)
                if (reading.hasData) return reading
            }
        }
        return readContainer(map)
    }

    fun parseText(text: String): TirePressureReading {
        if (text.isBlank()) return TirePressureReading()
        val found = mutableMapOf<String, Int>()
        LABEL_REGEX.findAll(text).forEach { match ->
            val label = match.groupValues[1]
            val valueText = match.groupValues[2]
            val unitText = match.groupValues[3]
            val position = positionOfLabel(label) ?: return@forEach
            if (position in found) return@forEach
            val unit = unitFromText(unitText)
            val value = valueText.toDoubleOrNull()?.let { toKpa(it, unit) } ?: return@forEach
            found[position] = value
        }
        if (found.isNotEmpty()) {
            return TirePressureReading(
                frontLeftKpa = found["front_left"],
                frontRightKpa = found["front_right"],
                rearLeftKpa = found["rear_left"],
                rearRightKpa = found["rear_right"]
            )
        }
        ORDERED_REGEX.find(text)?.let { match ->
            val unit = unitFromText(match.groupValues[2]) ?: unitFromText(match.groupValues[6])
            val values = listOf(match.groupValues[1], match.groupValues[3], match.groupValues[4], match.groupValues[5])
                .mapNotNull { it.toDoubleOrNull()?.let { raw -> toKpa(raw, unit) } }
            if (values.size == 4) {
                return TirePressureReading(values[0], values[1], values[2], values[3])
            }
        }
        val keyValue = parseKeyValueText(text)
        return keyValue ?: parseExplicitEnglishOrdered(text)
    }

    fun lowWarnings(
        reading: TirePressureReading,
        lowThresholdKpa: Int = LOW_THRESHOLD_KPA,
        criticalThresholdKpa: Int = CRITICAL_THRESHOLD_KPA
    ): List<TirePressureWarning> {
        val items = listOf(
            Triple("front_left", "左前轮", reading.frontLeftKpa),
            Triple("front_right", "右前轮", reading.frontRightKpa),
            Triple("rear_left", "左后轮", reading.rearLeftKpa),
            Triple("rear_right", "右后轮", reading.rearRightKpa)
        )
        return items.mapNotNull { (key, label, value) ->
            if (value == null || value > lowThresholdKpa) return@mapNotNull null
            TirePressureWarning(
                positionKey = key,
                positionLabel = label,
                kpa = value,
                critical = value <= criticalThresholdKpa
            )
        }
    }

    fun toKpa(raw: Double, unit: PressureUnit? = null): Int? {
        if (raw.isNaN() || raw.isInfinite() || raw <= 0.0) return null
        val kpa = when (unit) {
            PressureUnit.BAR -> raw * 100.0
            PressureUnit.KPA -> raw
            PressureUnit.PSI -> raw * 6.89476
            PressureUnit.PA -> raw / 1000.0
            null -> when {
                raw <= 6.0 -> raw * 100.0
                raw <= 700.0 -> raw
                raw <= 700_000.0 -> raw / 1000.0
                else -> return null
            }
        }
        return kpa.roundToInt().takeIf { it in 50..600 }
    }

    private fun positionOfLabel(label: String): String? = when {
        label.contains("左前") || label.contains("前左") -> "front_left"
        label.contains("右前") || label.contains("前右") -> "front_right"
        label.contains("左后") || label.contains("后左") -> "rear_left"
        label.contains("右后") || label.contains("后右") -> "rear_right"
        else -> null
    }

    private fun unitFromText(text: String): PressureUnit? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.contains("psi", ignoreCase = true) -> PressureUnit.PSI
            trimmed.contains("kpa", ignoreCase = true) || trimmed.contains("千帕") -> PressureUnit.KPA
            trimmed.contains("bar", ignoreCase = true) || trimmed.contains("巴") -> PressureUnit.BAR
            trimmed.equals("pa", ignoreCase = true) || trimmed.contains("帕") -> PressureUnit.PA
            else -> null
        }
    }

    private fun unitFromKey(key: String): PressureUnit? {
        val normalized = normalizeKey(key)
        return when {
            normalized.contains("psi") -> PressureUnit.PSI
            normalized.contains("kpa") || normalized.contains("千帕") -> PressureUnit.KPA
            normalized.contains("bar") || normalized.contains("巴") -> PressureUnit.BAR
            normalized.contains("pa") -> PressureUnit.PA
            else -> null
        }
    }

    private fun parsePressureValue(value: Any?, unitHint: PressureUnit? = null): Int? {
        if (value == null || value == JSONObject.NULL) return null
        return when (value) {
            is Number -> toKpa(value.toDouble(), unitHint)
            is String -> {
                val text = value.trim()
                val parsedNumber = Regex("""-?\d+(?:\.\d+)?""").find(text)?.value?.toDoubleOrNull()
                val explicitUnit = unitFromText(text)
                when {
                    explicitUnit != null && parsedNumber != null -> toKpa(parsedNumber, explicitUnit)
                    parsedNumber != null -> toKpa(parsedNumber, unitHint)
                    else -> parseText(text).takeIf { it.hasData }?.let { firstValue(it) }
                }
            }
            is JSONObject -> {
                val direct = listOf("pressure", "value", "val", "kpa", "bar", "pressureValue", "tirePressure", "tyrePressure")
                    .firstNotNullOfOrNull { key ->
                        if (value.has(key) && !value.isNull(key)) parsePressureValue(value.opt(key), unitFromKey(key) ?: unitHint) else null
                    }
                direct ?: value.keys().asSequence()
                    .mapNotNull { key -> parsePressureValue(value.opt(key), unitFromKey(key) ?: unitHint) }
                    .firstOrNull()
            }
            is JSONArray -> value.takeIf { it.length() > 0 }?.let { parsePressureValue(it.opt(0), unitHint) }
            is Map<*, *> -> {
                val direct = listOf("pressure", "value", "val", "kpa", "bar", "pressureValue", "tirePressure", "tyrePressure")
                    .firstNotNullOfOrNull { key ->
                        val found = value.entries.firstOrNull { it.key?.toString()?.equals(key, ignoreCase = true) == true }?.value
                        if (found != null) parsePressureValue(found, unitFromKey(key) ?: unitHint) else null
                    }
                direct ?: value.values.asSequence().mapNotNull { parsePressureValue(it, unitHint) }.firstOrNull()
            }
            is Iterable<*> -> value.firstOrNull()?.let { parsePressureValue(it, unitHint) }
            is Array<*> -> value.firstOrNull()?.let { parsePressureValue(it, unitHint) }
            else -> value.toString().toDoubleOrNull()?.let { toKpa(it, unitHint) }
        }
    }

    private fun firstValue(reading: TirePressureReading): Int? =
        reading.frontLeftKpa ?: reading.frontRightKpa ?: reading.rearLeftKpa ?: reading.rearRightKpa

    private fun findTireContainers(node: Any?, depth: Int): List<Any> {
        if (node == null || depth > 5) return emptyList()
        val result = mutableListOf<Any>()
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val normalized = normalizeKey(key)
                    if (isTireContainerKey(normalized)) {
                        node.opt(key)?.takeUnless { it == JSONObject.NULL }?.let { result += it }
                    }
                }
                val keys2 = node.keys()
                while (keys2.hasNext()) {
                    val child = node.opt(keys2.next())
                    if (child is JSONObject || child is JSONArray) {
                        result.addAll(findTireContainers(child, depth + 1))
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    result.addAll(findTireContainers(node.opt(i), depth + 1))
                }
            }
            is Map<*, *> -> {
                node.forEach { (key, value) ->
                    val normalized = normalizeKey(key?.toString().orEmpty())
                    if (isTireContainerKey(normalized) && value != null) result += value
                }
                node.values.forEach { value ->
                    if (value is Map<*, *> || value is Iterable<*>) result.addAll(findTireContainers(value, depth + 1))
                }
            }
            is Iterable<*> -> node.forEach { result.addAll(findTireContainers(it, depth + 1)) }
        }
        return result
    }

    private fun isTireContainerKey(normalized: String): Boolean {
        if (normalized in TIRE_CONTAINER_HINTS) return true
        return (normalized.contains("tire") || normalized.contains("tyre") || normalized.contains("tpms") || normalized.contains("胎压")) &&
            (normalized.contains("press") || normalized.contains("pressure") || normalized.contains("info") ||
                normalized.contains("state") || normalized.contains("status") || normalized.contains("data") ||
                normalized.contains("pressure") || normalized.equals("tpms") || normalized.contains("胎压"))
    }

    private fun readContainer(value: Any?): TirePressureReading {
        if (value == null || value == JSONObject.NULL) return TirePressureReading()
        return when (value) {
            is JSONObject -> {
                val direct = TirePressureReading(
                    frontLeftKpa = findJsonValue(value, "front_left"),
                    frontRightKpa = findJsonValue(value, "front_right"),
                    rearLeftKpa = findJsonValue(value, "rear_left"),
                    rearRightKpa = findJsonValue(value, "rear_right")
                )
                if (direct.hasData) direct else readAliasObject(value)
            }
            is JSONArray -> {
                val ordered = readOrdered((0 until value.length()).map { value.opt(it) })
                if (ordered.hasData) ordered else {
                    val merged = TirePressureReading()
                    var result = merged
                    for (i in 0 until value.length()) {
                        val child = value.opt(i)
                        if (child is JSONObject) {
                            val reading = readContainer(child)
                            if (reading.hasData) result = result.merge(reading)
                        }
                    }
                    result
                }
            }
            is Map<*, *> -> {
                val direct = TirePressureReading(
                    frontLeftKpa = findMapValue(value, "front_left"),
                    frontRightKpa = findMapValue(value, "front_right"),
                    rearLeftKpa = findMapValue(value, "rear_left"),
                    rearRightKpa = findMapValue(value, "rear_right")
                )
                if (direct.hasData) direct else readAliasMap(value)
            }
            is Iterable<*> -> readOrdered(value.toList())
            is Array<*> -> readOrdered(value.toList())
            is String -> parseText(value)
            else -> TirePressureReading()
        }
    }

    private fun readAliasObject(obj: JSONObject): TirePressureReading {
        fun valueFor(position: String): Int? {
            val aliases = SHORT_ALIASES[position].orEmpty()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (normalizeKey(key) in aliases) {
                    parsePressureValue(obj.opt(key), unitFromKey(key))?.let { return it }
                }
            }
            return null
        }
        return TirePressureReading(
            frontLeftKpa = valueFor("front_left"),
            frontRightKpa = valueFor("front_right"),
            rearLeftKpa = valueFor("rear_left"),
            rearRightKpa = valueFor("rear_right")
        )
    }

    private fun readAliasMap(map: Map<*, *>): TirePressureReading {
        fun valueFor(position: String): Int? {
            val aliases = SHORT_ALIASES[position].orEmpty()
            map.forEach { (key, value) ->
                val rawKey = key?.toString().orEmpty()
                if (normalizeKey(rawKey) in aliases) {
                    parsePressureValue(value, unitFromKey(rawKey))?.let { return it }
                }
            }
            return null
        }
        return TirePressureReading(
            frontLeftKpa = valueFor("front_left"),
            frontRightKpa = valueFor("front_right"),
            rearLeftKpa = valueFor("rear_left"),
            rearRightKpa = valueFor("rear_right")
        )
    }

    private fun readOrdered(values: List<*>): TirePressureReading {
        if (values.size < 4) return TirePressureReading()
        val unit = unitFromText(values.take(4).joinToString(" "))
        val kpa = values.take(4).map { parsePressureValue(it, unit) }
        if (kpa.any { it == null }) return TirePressureReading()
        return TirePressureReading(kpa[0], kpa[1], kpa[2], kpa[3])
    }

    private fun findJsonValue(obj: JSONObject, position: String, depth: Int = 0): Int? {
        if (depth > 6) return null
        val keys = POSITION_KEYS[position].orEmpty()
        val iterator = obj.keys()
        while (iterator.hasNext()) {
            val key = iterator.next()
            if (normalizeKey(key) in keys) {
                parsePressureValue(obj.opt(key), unitFromKey(key))?.let { return it }
            }
        }
        val nested = obj.keys()
        while (nested.hasNext()) {
            val key = nested.next()
            val child = obj.opt(key)
            if (child is JSONObject) {
                findJsonValue(child, position, depth + 1)?.let { return it }
            } else if (child is JSONArray) {
                for (i in 0 until child.length()) {
                    val item = child.opt(i)
                    if (item is JSONObject) {
                        findJsonValue(item, position, depth + 1)?.let { return it }
                    }
                }
            }
        }
        return null
    }

    private fun findMapValue(map: Map<*, *>, position: String, depth: Int = 0): Int? {
        if (depth > 6) return null
        val keys = POSITION_KEYS[position].orEmpty()
        map.forEach { (key, value) ->
            val rawKey = key?.toString().orEmpty()
            if (normalizeKey(rawKey) in keys) {
                parsePressureValue(value, unitFromKey(rawKey))?.let { return it }
            }
        }
        map.values.forEach { value ->
            if (value is Map<*, *>) {
                findMapValue(value, position, depth + 1)?.let { return it }
            } else if (value is Iterable<*>) {
                value.forEach { item ->
                    if (item is Map<*, *>) findMapValue(item, position, depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    private fun parseKeyValueText(text: String): TirePressureReading? {
        fun valueFor(position: String): Int? {
            POSITION_KEYS[position].orEmpty().forEach { key ->
                val escaped = Regex.escape(key)
                val match = Regex("""(?i)"?$escaped"?\s*[:=]\s*"?(-?\d+(?:\.\d+)?)\s*(kPa|千帕|bar|巴|psi)?"?""")
                    .find(text) ?: return@forEach
                val unit = unitFromText(match.groupValues[2]) ?: unitFromKey(key)
                match.groupValues[1].toDoubleOrNull()?.let { raw ->
                    toKpa(raw, unit)?.let { return it }
                }
            }
            return null
        }
        val reading = TirePressureReading(
            frontLeftKpa = valueFor("front_left"),
            frontRightKpa = valueFor("front_right"),
            rearLeftKpa = valueFor("rear_left"),
            rearRightKpa = valueFor("rear_right")
        )
        return reading.takeIf { it.hasData }
    }

    private fun parseExplicitEnglishOrdered(text: String): TirePressureReading {
        val match = Regex(
            """(?i)"?(?:tire|tyre|wheel)Pressure"?\s*[:=]\s*"?(?:\[)?\s*(\d{1,3}(?:\.\d+)?)\s*(kPa|bar|psi)?\s*[/,，、| ]\s*(\d{1,3}(?:\.\d+)?)\s*(?:kPa|bar|psi)?\s*[/,，、| ]\s*(\d{1,3}(?:\.\d+)?)\s*(?:kPa|bar|psi)?\s*[/,，、| ]\s*(\d{1,3}(?:\.\d+)?)\s*(kPa|bar|psi)?"""
        ).find(text) ?: return TirePressureReading()
        val unit = unitFromText(match.groupValues[2]) ?: unitFromText(match.groupValues[6])
        val values = listOf(match.groupValues[1], match.groupValues[3], match.groupValues[4], match.groupValues[5])
            .mapNotNull { it.toDoubleOrNull()?.let { raw -> toKpa(raw, unit) } }
        return if (values.size == 4) TirePressureReading(values[0], values[1], values[2], values[3]) else TirePressureReading()
    }
}
