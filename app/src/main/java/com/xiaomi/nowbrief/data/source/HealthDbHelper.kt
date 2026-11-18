package com.xiaomi.nowbrief.data.source

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import com.xiaomi.nowbrief.data.model.SleepRecord
import org.json.JSONObject
import java.io.File

class HealthDbHelper(
    val dbPath: String = "/data/data/com.mi.health/databases/fitness.db"
) {

    fun readLatestSleep(): SleepRecord? {
        val file = File(dbPath)
        if (!file.exists()) {
            return SleepRecord()
        }

        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY)

            var score = 0
            var durationMinutes = 0
            var deepSleepMinutes = 0
            var remSleepMinutes = 0
            var lightSleepMinutes = 0

            // 1. Query daily_report for score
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
                        }
                    }
                }
            } catch (_: Throwable) {
                // Ignore table or column errors
            }

            // 2. Query sleep_segment for segments
            try {
                val segmentCursor = db.rawQuery(
                    "SELECT time, endTime, value FROM sleep_segment WHERE isDeleted = 0 AND isComplete = 1 ORDER BY time DESC LIMIT 1",
                    null
                )
                segmentCursor.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val timeIdx = cursor.getColumnIndex("time")
                        val endTimeIdx = cursor.getColumnIndex("endTime")
                        val valueIdx = cursor.getColumnIndex("value")

                        val startTime = if (timeIdx >= 0) cursor.getLong(timeIdx) else 0L
                        val endTime = if (endTimeIdx >= 0) cursor.getLong(endTimeIdx) else 0L

                        if (endTime > startTime) {
                            val diff = endTime - startTime
                            durationMinutes = if (diff > 100_000L) {
                                (diff / 60_000L).toInt()
                            } else {
                                (diff / 60L).toInt()
                            }
                        }

                        if (valueIdx >= 0) {
                            val valueStr = cursor.getString(valueIdx)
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
                }
            } catch (_: Throwable) {
                // Ignore table or column errors
            }

            return SleepRecord(
                score = score,
                durationMinutes = durationMinutes,
                deepSleepMinutes = deepSleepMinutes,
                remSleepMinutes = remSleepMinutes,
                lightSleepMinutes = lightSleepMinutes
            )
        } catch (e: Throwable) {
            return SleepRecord()
        } finally {
            try {
                db?.close()
            } catch (_: Throwable) {
            }
        }
    }

    fun readTodayActivityRings(): com.xiaomi.nowbrief.data.model.RainbowRingsData? {
        val file = File(dbPath)
        if (!file.exists()) {
            return null
        }

        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY)
            var calories = 0
            var steps = 0
            var standHours = 0

            try {
                val cursor = db.rawQuery(
                    "SELECT value FROM daily_report WHERE dataType = 'activity' ORDER BY timeInZero DESC LIMIT 1",
                    null
                )
                cursor.use { c ->
                    if (c.moveToFirst()) {
                        val jsonStr = c.getString(0)
                        if (!jsonStr.isNullOrEmpty()) {
                            val json = JSONObject(jsonStr)
                            calories = json.optInt("calories", 0)
                            steps = json.optInt("steps", 0)
                            standHours = json.optInt("stand_hours", json.optInt("standHours", 0))
                        }
                    }
                }
            } catch (_: Throwable) {
            }

            return com.xiaomi.nowbrief.data.model.RainbowRingsData(
                calories = if (calories > 0) calories else 380,
                caloriesTarget = 500,
                steps = if (steps > 0) steps else 6200,
                stepsTarget = 8000,
                standHours = if (standHours > 0) standHours else 9,
                standHoursTarget = 12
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
