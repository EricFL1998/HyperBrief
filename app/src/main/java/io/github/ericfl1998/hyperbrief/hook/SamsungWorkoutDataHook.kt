package io.github.ericfl1998.hyperbrief.hook

import io.github.ericfl1998.hyperbrief.data.model.WorkoutRecord
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider

/**
 * 三星健康（com.sec.android.app.shealth）运动数据 Hook。
 * Samsung Health SDK 的 HealthData 用 key-value 保存运动记录：
 * start_time / end_time / duration / exercise_type / calorie / distance / mean_heart_rate。
 */
internal object SamsungWorkoutDataHook {
    private val KEYS = setOf(
        "start_time", "end_time", "duration", "exercise_type", "calorie",
        "distance", "mean_heart_rate", "count"
    )

    fun hook(classLoader: ClassLoader) {
        val clazz = Lx.findClass("com.samsung.android.sdk.healthdata.HealthData", classLoader) ?: return
        val getters = listOf("get", "getLong", "getString", "getInt", "getFloat", "getDouble")
        val setters = listOf("putLong", "putString", "putInt", "putFloat", "putDouble")
        (getters + setters).forEach { methodName ->
            runCatching {
                Lx.hookAllMethods(clazz, methodName) { chain ->
                    val result = chain.proceed()
                    val key = chain.args.firstOrNull() as? String
                    if (key != null && key in KEYS && !WorkoutHookSupport.isGuarded()) {
                        WorkoutHookSupport.guarded { publish(chain.thisObject) }
                    }
                    result
                }
            }
        }
        Lx.log("[HyperBrief-Hook] Samsung HealthData workout hook installed")
    }

    private fun publish(model: Any) {
        val startRaw = readLong(model, "getLong", "start_time")?.takeIf { it > 0L } ?: return
        val start = WorkoutHookSupport.normalizeTimestamp(startRaw)
        if (start <= 0L) return
        val endRaw = readLong(model, "getLong", "end_time") ?: 0L
        val end = WorkoutHookSupport.normalizeTimestamp(endRaw)
        val durationRaw = readLong(model, "getLong", "duration") ?: 0L
        val durationMinutes = WorkoutHookSupport.normalizeMinutes(durationRaw).takeIf { it > 0 }
            ?: if (end > start) maxOf(1, ((end - start) / 60_000L).toInt()) else 0
        if (durationMinutes <= 0) return
        val calories = readNumber(model, "getFloat", "calorie")?.toInt()?.takeIf { it >= 0 }
        val distance = readNumber(model, "getFloat", "distance")?.toInt()?.takeIf { it >= 0 }
        val steps = readNumber(model, "getInt", "count")?.toInt()?.takeIf { it >= 0 }
        val avgHeartRate = readNumber(model, "getInt", "mean_heart_rate")?.toInt()?.takeIf { it > 0 }
        val exerciseType = readNumber(model, "getInt", "exercise_type")?.toInt() ?: 0
        val record = WorkoutRecord(
            sportKey = "samsung_$exerciseType",
            displayName = "运动",
            startTime = start,
            endTime = if (end > start) end else start + durationMinutes * 60_000L,
            durationMinutes = durationMinutes,
            calories = calories,
            distanceMeters = distance,
            steps = steps,
            avgHeartRate = avgHeartRate,
            provider = HealthProvider.SAMSUNG
        ).takeIf { it.hasData } ?: return
        HealthWidgetBridge.pushWorkout(record, HealthProvider.SAMSUNG.key)
    }

    private fun readLong(model: Any, method: String, key: String): Long? =
        runCatching { Lx.callMethod(model, method, key) as? Number }.getOrNull()?.toLong()

    private fun readNumber(model: Any, method: String, key: String): Number? =
        runCatching { Lx.callMethod(model, method, key) as? Number }.getOrNull()
}
