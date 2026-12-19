package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.AggregateRecordsRequest
import android.health.connect.AggregateRecordsResponse
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.ReadRecordsRequestUsingFilters
import android.health.connect.ReadRecordsResponse
import android.health.connect.TimeInstantRangeFilter
import android.health.connect.datatypes.ActiveCaloriesBurnedRecord
import android.health.connect.datatypes.AggregationType
import android.health.connect.datatypes.DataOrigin
import android.health.connect.datatypes.ExerciseSessionRecord
import android.health.connect.datatypes.SleepSessionRecord
import android.health.connect.datatypes.SleepSessionRecord.StageType
import android.health.connect.datatypes.StepsRecord
import android.os.Build
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import io.github.ericfl1998.hyperbrief.data.model.RainbowRingsData
import io.github.ericfl1998.hyperbrief.data.model.SleepRecord
import io.github.ericfl1998.hyperbrief.data.model.WorkoutRecord
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.math.roundToInt

class HealthConnectReader(private val context: Context) {
    suspend fun read(provider: HealthProvider, now: Long): HealthSnapshot? {
        if (Build.VERSION.SDK_INT < 34) return null
        return readPlatform(provider, now)
    }

    @RequiresApi(34)
    private suspend fun readPlatform(provider: HealthProvider, now: Long): HealthSnapshot? {
        val manager = try { context.getSystemService(HealthConnectManager::class.java) } catch (_: Exception) { null } ?: return null
        val end = Instant.ofEpochMilli(now)
        val start = end.atZone(ZoneId.systemDefault()).toLocalDate().atStartOfDay(ZoneId.systemDefault()).toInstant()
        val origins = provider.packages.map { DataOrigin.Builder().setPackageName(it).build() }
        val today = TimeInstantRangeFilter.Builder().setStartTime(start).setEndTime(end).build()
        val steps = if (granted(READ_STEPS)) aggregate(manager, StepsRecord.STEPS_COUNT_TOTAL, today, origins)?.toInt() else null
        val calories = if (granted(READ_ACTIVE_CALORIES)) {
            aggregate(manager, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL, today, origins)?.inCalories?.div(1000)?.roundToInt()
        } else null
        val rings = if (steps != null || calories != null) RainbowRingsData(
            steps = steps ?: -1, stepsTarget = 0, calories = calories ?: -1, caloriesTarget = 0,
            activeMinutes = -1, activeMinutesTarget = 0, standHoursTarget = 0
        ) else null
        val sleep = if (granted(READ_SLEEP)) readSleep(manager, start, end, origins) else null
        val workout = if (granted(READ_EXERCISE)) readExercise(manager, end, origins, provider) else null
        return if (rings != null || sleep != null || workout != null) {
            HealthSnapshot(sleep, rings, workout = workout)
        } else null
    }

    @RequiresApi(34)
    private suspend fun <T> aggregate(manager: HealthConnectManager, type: AggregationType<T>, filter: TimeInstantRangeFilter, origins: List<DataOrigin>): T? {
        val request = AggregateRecordsRequest.Builder<T>(filter).addAggregationType(type).apply {
            origins.forEach { addDataOriginsFilter(it) }
        }.build()
        val response = awaitResult<AggregateRecordsResponse<T>> { callback -> manager.aggregate(request, directExecutor, callback) }
        return response?.takeIf { it.getDataOrigins(type).isNotEmpty() }?.get(type)
    }

    @RequiresApi(34)
    private suspend fun readSleep(manager: HealthConnectManager, today: Instant, end: Instant, origins: List<DataOrigin>): SleepRecord? {
        val request = ReadRecordsRequestUsingFilters.Builder(SleepSessionRecord::class.java)
            .setTimeRangeFilter(TimeInstantRangeFilter.Builder().setStartTime(today.minus(Duration.ofDays(1))).setEndTime(end).build())
            .setAscending(false).apply { origins.forEach { addDataOrigins(it) } }.build()
        val response = awaitResult<ReadRecordsResponse<SleepSessionRecord>> { callback -> manager.readRecords(request, directExecutor, callback) }
        val latest = response?.records?.filter { it.endTime >= today && it.endTime <= end }?.maxByOrNull { it.endTime } ?: return null
        fun stageMinutes(type: Int) = latest.stages.filter { it.type == type }.sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }.toInt()
        val duration = Duration.between(latest.startTime, latest.endTime).toMinutes().toInt()
        if (duration <= 0) return null
        return SleepRecord(durationMinutes = duration,
            deepSleepMinutes = stageMinutes(StageType.STAGE_TYPE_SLEEPING_DEEP),
            lightSleepMinutes = stageMinutes(StageType.STAGE_TYPE_SLEEPING_LIGHT),
            remSleepMinutes = stageMinutes(StageType.STAGE_TYPE_SLEEPING_REM),
            awakeMinutes = stageMinutes(StageType.STAGE_TYPE_AWAKE) + stageMinutes(StageType.STAGE_TYPE_AWAKE_IN_BED))
    }

    @RequiresApi(34)
    private suspend fun readExercise(
        manager: HealthConnectManager,
        end: Instant,
        origins: List<DataOrigin>,
        provider: HealthProvider
    ): WorkoutRecord? {
        val start = end.minus(Duration.ofDays(30))
        val request = ReadRecordsRequestUsingFilters.Builder(ExerciseSessionRecord::class.java)
            .setTimeRangeFilter(TimeInstantRangeFilter.Builder().setStartTime(start).setEndTime(end).build())
            .setAscending(false).apply { origins.forEach { addDataOrigins(it) } }.build()
        val response = awaitResult<ReadRecordsResponse<ExerciseSessionRecord>> { callback ->
            manager.readRecords(request, directExecutor, callback)
        }
        val latest = response?.records
            ?.filter { it.endTime <= end && it.endTime > it.startTime }
            ?.maxByOrNull { it.endTime } ?: return null
        val duration = maxOf(1, Duration.between(latest.startTime, latest.endTime).toMinutes().toInt())
        val title = runCatching { latest.title?.toString()?.trim() }.getOrNull().orEmpty().take(40)
        return WorkoutRecord(
            sportKey = "health_connect_${latest.exerciseType}",
            displayName = title.ifBlank { "运动" },
            startTime = latest.startTime.toEpochMilli(),
            endTime = latest.endTime.toEpochMilli(),
            durationMinutes = duration,
            provider = provider
        )
    }

    @RequiresApi(34)
    private suspend fun <T> awaitResult(start: (OutcomeReceiver<T, HealthConnectException>) -> Unit): T? = withTimeoutOrNull(2_500) {
        suspendCancellableCoroutine { continuation ->
            try {
                start(object : OutcomeReceiver<T, HealthConnectException> {
                    override fun onResult(result: T) { if (continuation.isActive) continuation.resume(result) }
                    override fun onError(error: HealthConnectException) { if (continuation.isActive) continuation.resume(null) }
                })
            } catch (_: Exception) {
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }

    private fun granted(permission: String): Boolean = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val READ_STEPS = "android.permission.health.READ_STEPS"
        const val READ_ACTIVE_CALORIES = "android.permission.health.READ_ACTIVE_CALORIES_BURNED"
        const val READ_SLEEP = "android.permission.health.READ_SLEEP"
        const val READ_EXERCISE = "android.permission.health.READ_EXERCISE"
        val permissions = arrayOf(READ_STEPS, READ_ACTIVE_CALORIES, READ_SLEEP, READ_EXERCISE)
        private val directExecutor = Executor { it.run() }
    }
}
