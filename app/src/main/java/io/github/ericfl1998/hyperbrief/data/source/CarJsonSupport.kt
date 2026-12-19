package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarData
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

internal object CarJsonSupport {
    fun extractBestJson(raw: String, keywords: List<String>, scoreKeys: Set<String>): JSONObject? {
        val starts = mutableListOf<Int>()
        keywords.forEach { keyword ->
            var from = 0
            var count = 0
            while (count < 6) {
                val index = raw.indexOf(keyword, from, ignoreCase = true)
                if (index < 0) break
                var brace = raw.lastIndexOf('{', index)
                repeat(5) {
                    if (brace < 0) return@repeat
                    if (raw.length - brace <= 300_000 && index - brace <= 200_000) starts += brace
                    brace = raw.lastIndexOf('{', brace - 1)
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
                    val score = scoreObject(obj, scoreKeys)
                    if (score > bestScore) {
                        bestScore = score
                        best = obj
                    }
                }
            }
        }
        return best
    }

    private fun scoreObject(obj: JSONObject, keys: Set<String>): Int {
        var score = 0
        val iterator = obj.keys()
        while (iterator.hasNext()) {
            val key = iterator.next()
            if (matchesKey(key, keys)) score += 3
            when (val value = obj.opt(key)) {
                is JSONObject -> score += scoreObject(value, keys)
                is JSONArray -> {
                    for (i in 0 until minOf(value.length(), 5)) {
                        (value.opt(i) as? JSONObject)?.let { score += scoreObject(it, keys) }
                    }
                }
            }
        }
        return score
    }

    private fun findMatchingBrace(text: String, start: Int): Int {
        var depth = 0
        var inString = false
        var escaped = false
        var i = start
        val endLimit = minOf(text.length, start + 300_000)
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

    fun findScalar(node: Any?, keys: Set<String>, depth: Int = 0): Any? {
        if (node == null || depth > 6) return null
        when (node) {
            is JSONObject -> {
                val iterator = node.keys()
                while (iterator.hasNext()) {
                    val key = iterator.next()
                    if (!matchesKey(key, keys)) continue
                    val value = node.opt(key)
                    if (value != null && value != JSONObject.NULL && value !is JSONObject && value !is JSONArray) {
                        return value
                    }
                }
                val nested = node.keys()
                while (nested.hasNext()) {
                    findScalar(node.opt(nested.next()), keys, depth + 1)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findScalar(node.opt(i), keys, depth + 1)?.let { return it }
                }
            }
        }
        return null
    }

    fun findNumber(obj: JSONObject, keys: Set<String>): Double? = toDouble(findScalar(obj, keys))

    fun findString(obj: JSONObject, keys: Set<String>): String? {
        val value = findScalar(obj, keys) ?: return null
        return when (value) {
            is String -> value.trim().takeIf { it.isNotBlank() }
            is Number, is Boolean -> value.toString()
            else -> null
        }
    }

    fun matchesKey(key: String, aliases: Set<String>): Boolean {
        val normalized = normalizeKey(key)
        if (normalized.isEmpty()) return false
        return aliases.any { alias ->
            normalized == alias || (alias.length >= 6 && normalized.endsWith(alias))
        }
    }

    fun normalizeKey(raw: String): String {
        val builder = StringBuilder(raw.length)
        raw.lowercase().forEach { ch ->
            if (ch.isLetterOrDigit()) builder.append(ch)
        }
        return builder.toString()
    }

    fun toDouble(value: Any?): Double? = when (value) {
        is Number -> value.toDouble()
        is String -> value
            .replace(",", "")
            .replace("℃", "")
            .replace("°C", "")
            .replace("%", "")
            .replace("km", "", ignoreCase = true)
            .trim()
            .toDoubleOrNull()
        else -> null
    }

    fun normalizeBattery(value: Double): Int? {
        val percent = if (value in 0.0..1.0 && value > 0.0) (value * 100).roundToInt() else value.roundToInt()
        return percent.takeIf { it in 0..100 }
    }

    fun normalizeDistanceKm(value: Double?): Int? {
        if (value == null || value < 0.0) return null
        val km = if (value > 10_000.0) value / 1000.0 else value
        return km.roundToInt().takeIf { it in 0..2000 }
    }

    fun normalizeMileageKm(value: Double?): Double? {
        if (value == null || value < 0.0) return null
        val km = if (value > 10_000_000.0) value / 1000.0 else value
        return km.takeIf { it in 0.0..2_000_000.0 }
    }

    fun merge(base: CarData?, incoming: CarData): CarData {
        if (base == null) return incoming
        return CarData(
            model = incoming.model.ifBlank { base.model },
            batteryPercent = incoming.batteryPercent ?: base.batteryPercent,
            fuelPercent = incoming.fuelPercent ?: base.fuelPercent,
            remainingRangeKm = incoming.remainingRangeKm ?: base.remainingRangeKm,
            cltcRangeKm = incoming.cltcRangeKm ?: base.cltcRangeKm,
            realRangeKm = incoming.realRangeKm ?: base.realRangeKm,
            totalMileageKm = incoming.totalMileageKm ?: base.totalMileageKm,
            insideTempC = incoming.insideTempC ?: base.insideTempC,
            outsideTempC = incoming.outsideTempC ?: base.outsideTempC,
            chargeState = incoming.chargeState ?: base.chargeState,
            frontLeftTireKpa = incoming.frontLeftTireKpa ?: base.frontLeftTireKpa,
            frontRightTireKpa = incoming.frontRightTireKpa ?: base.frontRightTireKpa,
            rearLeftTireKpa = incoming.rearLeftTireKpa ?: base.rearLeftTireKpa,
            rearRightTireKpa = incoming.rearRightTireKpa ?: base.rearRightTireKpa,
            updatedAt = incoming.updatedAt.takeIf { it > 0L } ?: base.updatedAt
        )
    }
}
