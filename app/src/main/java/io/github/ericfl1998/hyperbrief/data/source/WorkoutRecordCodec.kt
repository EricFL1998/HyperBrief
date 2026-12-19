package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.WorkoutRecord
import org.json.JSONObject

internal object WorkoutRecordCodec {
    fun encode(record: WorkoutRecord): String = JSONObject().apply {
        put("sportKey", record.sportKey)
        put("displayName", record.displayName)
        put("startTime", record.startTime)
        put("endTime", record.endTime)
        put("durationMinutes", record.durationMinutes)
        record.calories?.let { put("calories", it) }
        record.distanceMeters?.let { put("distanceMeters", it) }
        record.steps?.let { put("steps", it) }
        record.avgHeartRate?.let { put("avgHeartRate", it) }
        put("provider", record.provider.key)
    }.toString()

    fun decode(raw: String?, provider: HealthProvider = HealthProvider.XIAOMI): WorkoutRecord? = runCatching {
        val obj = JSONObject(raw ?: return null)
        val start = normalizeTimestamp(obj.optLong("startTime", 0L))
        val end = normalizeTimestamp(obj.optLong("endTime", 0L))
        val duration = obj.optInt("durationMinutes", 0)
        if (start <= 0L || duration <= 0) return null
        WorkoutRecord(
            sportKey = obj.optString("sportKey").trim(),
            displayName = obj.optString("displayName").trim().ifBlank { "运动" },
            startTime = start,
            endTime = if (end > start) end else start + duration * 60_000L,
            durationMinutes = duration,
            calories = obj.optInt("calories", -1).takeIf { it >= 0 },
            distanceMeters = obj.optInt("distanceMeters", -1).takeIf { it >= 0 },
            steps = obj.optInt("steps", -1).takeIf { it >= 0 },
            avgHeartRate = obj.optInt("avgHeartRate", -1).takeIf { it > 0 },
            provider = HealthProvider.entries.firstOrNull { it.key == obj.optString("provider") } ?: provider
        ).takeIf { it.hasData }
    }.getOrNull()

    fun normalizeTimestamp(value: Long): Long = when {
        value <= 0L -> 0L
        value < 100_000_000_000L -> value * 1000L
        else -> value
    }
}
