package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import io.github.ericfl1998.hyperbrief.data.model.RainbowRingsData
import io.github.ericfl1998.hyperbrief.data.model.SleepRecord
import org.json.JSONObject
import java.io.File

/**
 * 小米运动健康 `fitness.db` 只读访问。
 * 所有读不到的数据一律返回 null，由上层决定「不展示这张卡片」，
 * 绝不再用 380kcal / 6200 步这类虚构数字兜底。
 */
class HealthDbHelper(
    val dbPath: String = "/data/data/com.mi.health/databases/fitness.db"
) {

    fun readLatestSleep(): SleepRecord? {
        if (!File(dbPath).exists()) return null
        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY)

            var score = 0
            var durationMinutes = 0
            var deepSleepMinutes = 0
            var remSleepMinutes = 0
            var lightSleepMinutes = 0
            var restingHeartRate = 0
            var hasData = false

            try {
                val reportCursor = db.rawQuery(
                    "SELECT value FROM daily_report WHERE dataType = 'sleep' ORDER BY timeInZero DESC LIMIT 1",
                    null
                )
                reportCursor.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val valueJson = cursor.getString(0)
                        if (!valueJson.isNullOrEmpty()) {
                            val json = JSONObject(valueJson)
                            score = json.optInt("score", 0)
                            restingHeartRate = json.optInt(
                                "resting_heart_rate",
                                json.optInt("restingHeartRate", json.optInt("heart_rate", 0))
                            )
                            hasData = score > 0 || restingHeartRate > 0
                        }
                    }
                }
            } catch (_: Throwable) {
                // 表或列不存在时忽略，继续尝试 sleep_segment
            }

            try {
                val segmentCursor = db.rawQuery(
                    "SELECT time, endTime, value FROM sleep_segment WHERE isDeleted = 0 AND isComplete = 1 ORDER BY time DESC LIMIT 1",
                    null
                )
                segmentCursor.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val startTime = cursor.longOrZero("time")
                        val endTime = cursor.longOrZero("endTime")

                        if (endTime > startTime) {
                            val diff = endTime - startTime
                            durationMinutes = if (diff > 100_000L) {
                                (diff / 60_000L).toInt()
                            } else {
                                (diff / 60L).toInt()
                            }
                            hasData = true
                        }

                        val valueStr = cursor.valueAsString("value")
                        if (!valueStr.isNullOrEmpty()) {
                            val json = JSONObject(valueStr)
                            deepSleepMinutes = json.optInt("deep_sleep_time", json.optInt("deepSleepTime", 0))
                            remSleepMinutes = json.optInt("rem_time", json.optInt("remTime", 0))
                            lightSleepMinutes = json.optInt("shallow_sleep_time", json.optInt("shallowSleepTime", 0))
                            if (score == 0) {
                                score = json.optInt("score", 0)
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
                // 忽略表或列错误
            }

            if (!hasData) return null
            return SleepRecord(
                score = score,
                durationMinutes = durationMinutes,
                deepSleepMinutes = deepSleepMinutes,
                remSleepMinutes = remSleepMinutes,
                lightSleepMinutes = lightSleepMinutes,
                restingHeartRate = restingHeartRate
            )
        } catch (_: Throwable) {
            return null
        } finally {
            try {
                db?.close()
            } catch (_: Throwable) {
            }
        }
    }

    fun readTodayActivityRings(): RainbowRingsData? {
        if (!File(dbPath).exists()) return null
        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY)
            val cursor = db.rawQuery(
                "SELECT value FROM daily_report WHERE dataType = 'activity' ORDER BY timeInZero DESC LIMIT 1",
                null
            )
            cursor.use { c ->
                if (!c.moveToFirst()) return null
                val jsonStr = c.getString(0)
                if (jsonStr.isNullOrEmpty()) return null
                val json = JSONObject(jsonStr)
                val calories = json.optInt("calories", 0)
                val steps = json.optInt("steps", 0)
                val standHours = json.optInt("stand_hours", json.optInt("standHours", 0))
                if (calories <= 0 && steps <= 0 && standHours <= 0) return null
                return RainbowRingsData(
                    calories = calories,
                    caloriesTarget = 500,
                    steps = steps,
                    stepsTarget = 8000,
                    standHours = standHours,
                    standHoursTarget = 12,
                    activeMinutes = json.optInt("active_minutes", json.optInt("activeMinutes", -1))
                )
            }
        } catch (_: Throwable) {
            return null
        } finally {
            try {
                db?.close()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * 读取最近一次睡眠的醒来时间，用于把晨间播报排到起床之后。
     */
    fun readLatestWakeTime(): Long? {
        if (!File(dbPath).exists()) return null
        var db: SQLiteDatabase? = null
        return try {
            db = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY)
            val cursor = db.rawQuery(
                "SELECT endTime FROM sleep_segment WHERE isDeleted = 0 AND isComplete = 1 ORDER BY time DESC LIMIT 1",
                null
            )
            cursor.use { c ->
                if (!c.moveToFirst()) return null
                val endTime = c.longOrZero("endTime")
                if (endTime <= 0L) null else {
                    // 兼容秒级时间戳
                    if (endTime < 100_000_000_000L) endTime * 1000L else endTime
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            try {
                db?.close()
            } catch (_: Throwable) {
            }
        }
    }

    fun sendSyncBroadcast(context: Context) {
        try {
            val syncIntent = Intent("com.mi.health.widget.action.request.sync").apply {
                setPackage("com.mi.health")
            }
            context.sendBroadcast(syncIntent)
        } catch (_: Throwable) {
        }
    }
}

internal fun android.database.Cursor.longOrZero(column: String): Long {
    val index = getColumnIndex(column)
    if (index < 0 || isNull(index)) return 0L
    return try {
        when (getType(index)) {
            android.database.Cursor.FIELD_TYPE_INTEGER -> getLong(index)
            android.database.Cursor.FIELD_TYPE_STRING -> getString(index)?.trim()?.toLongOrNull() ?: 0L
            android.database.Cursor.FIELD_TYPE_FLOAT -> getFloat(index).toLong()
            else -> 0L
        }
    } catch (_: Throwable) {
        0L
    }
}
