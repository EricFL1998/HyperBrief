package io.github.ericfl1998.hyperbrief.hook

import io.github.ericfl1998.hyperbrief.data.model.WorkoutRecord
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import io.github.ericfl1998.hyperbrief.data.source.workoutDisplayName

/**
 * 三星 / OPPO / vivo 等健康 App 的运动模型 Hook 公共能力：
 * 用反射读取常见的开始/结束时间、时长、热量、距离、心率字段，统一推送最近运动。
 */
internal object WorkoutHookSupport {
    private val guard = ThreadLocal<Boolean>()

    fun isGuarded(): Boolean = guard.get() == true

    fun guarded(block: () -> Unit) {
        if (guard.get() == true) return
        guard.set(true)
        try {
            block()
        } finally {
            guard.set(false)
        }
    }

    fun hookModelCandidates(
        loader: ClassLoader,
        provider: HealthProvider,
        classNames: List<String>
    ) {
        var hooked = 0
        classNames.forEach { className ->
            val clazz = Lx.findClass(className, loader) ?: return@forEach
            Lx.hookAfterAllConstructors(clazz) { chain, _ ->
                guarded { publishModel(chain.thisObject, provider) }
            }
            listOf(
                "setStartTime", "setEndTime", "setStartTimestamp", "setEndTimestamp",
                "setDuration", "setCalories", "setCalorie", "setDistance", "setSportType",
                "setExerciseType", "setType", "setDate"
            ).forEach { method ->
                runCatching {
                    Lx.hookAfterAllMethods(clazz, method) { chain, _ ->
                        guarded { publishModel(chain.thisObject, provider) }
                    }
                }
            }
            hooked++
        }
        if (hooked > 0) {
            Lx.log("[HyperBrief-Hook] ${provider.displayName} workout model hooks installed: $hooked")
        }
    }

    fun publishModel(model: Any, provider: HealthProvider, fallbackName: String = "运动") {
        val record = readModel(model, provider, fallbackName) ?: return
        HealthWidgetBridge.pushWorkout(record, provider.key)
    }

    fun readModel(model: Any, provider: HealthProvider, fallbackName: String = "运动"): WorkoutRecord? = runCatching {
        val startRaw = firstNumber(
            model, "getStartTime", "getStartTimestamp", "getStart_time", "getBeginTime",
            "getStartDate", "getStartDateLong", "getStartTimeMillis"
        ) ?: return null
        val start = normalizeTimestamp(startRaw)
        if (start <= 0L) return null
        val end = firstNumber(model, "getEndTime", "getEndTimestamp", "getEnd_time", "getStopTime", "getEndDate")
            ?.let(::normalizeTimestamp) ?: 0L
        val durationRaw = firstNumber(
            model, "getDuration", "getSportDuration", "getTotalDuration", "getDurationTime",
            "getDurationMillis", "getDurationSeconds"
        ) ?: 0L
        val durationMinutes = normalizeMinutes(durationRaw).takeIf { it > 0 }
            ?: if (end > start) maxOf(1, ((end - start) / 60_000L).toInt()) else 0
        if (durationMinutes <= 0) return null
        val calories = firstNumber(model, "getCalories", "getCalorie", "getTotalCalories", "getTotalCalorie", "getCalorieValue")
            ?.toInt()?.takeIf { it >= 0 }
        val distance = firstNumber(model, "getDistance", "getTotalDistance", "getDistanceValue")
            ?.toInt()?.takeIf { it >= 0 }
        val steps = firstNumber(model, "getSteps", "getStep", "getStepCount", "getTotalSteps")
            ?.toInt()?.takeIf { it >= 0 }
        val avgHeartRate = firstNumber(model, "getAvgHeartRate", "getAverageHeartRate", "getMeanHeartRate", "getAvgHrm", "getHeartRate")
            ?.toInt()?.takeIf { it > 0 }
        val nameCandidate = firstString(model, "getSportName", "getSportTypeName", "getExerciseName", "getWorkoutName", "getName", "getTitle")
            .orEmpty().trim()
        val typeCandidate = firstNumber(model, "getSportType", "getExerciseType", "getWorkoutType", "getType")
            ?.toInt()
        val displayName = when {
            nameCandidate.isNotBlank() -> nameCandidate
            typeCandidate != null -> workoutDisplayName(nameCandidate, typeCandidate).ifBlank { fallbackName }
            else -> fallbackName
        }
        WorkoutRecord(
            sportKey = nameCandidate.ifBlank { "type_${typeCandidate ?: 0}" },
            displayName = displayName,
            startTime = start,
            endTime = if (end > start) end else start + durationMinutes * 60_000L,
            durationMinutes = durationMinutes,
            calories = calories,
            distanceMeters = distance,
            steps = steps,
            avgHeartRate = avgHeartRate,
            provider = provider
        ).takeIf { it.hasData }
    }.getOrNull()

    fun normalizeTimestamp(value: Long): Long = when {
        value <= 0L -> 0L
        value < 100_000_000_000L -> value * 1000L
        else -> value
    }

    fun normalizeMinutes(value: Long): Int {
        if (value <= 0L) return 0
        return when {
            value >= 3_600_000L -> (value / 60_000L).toInt()
            value >= 3_600L -> (value / 60L).toInt()
            value <= 1_440L -> value.toInt()
            else -> (value / 60L).toInt()
        }
    }

    private fun firstNumber(model: Any, vararg methods: String): Long? {
        for (method in methods) {
            val value = runCatching { Lx.callMethod(model, method) as? Number }.getOrNull() ?: continue
            return value.toLong()
        }
        return null
    }

    private fun firstString(model: Any, vararg methods: String): String? {
        for (method in methods) {
            val value = runCatching { Lx.callMethod(model, method) as? String }.getOrNull() ?: continue
            if (value.isNotBlank()) return value
        }
        return null
    }
}
