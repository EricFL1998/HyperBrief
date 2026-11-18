package com.xiaomi.nowbrief.data.source

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant
import java.time.ZoneId

/**
 * 把设置里的三个时段（晨间 / 下班 / 睡前）真正落到 AlarmManager 上。
 * 之前这三个时间只写进 SharedPreferences，没有任何消费方。
 */
class BriefingScheduler(
    private val context: Context,
    private val bedtimeProvider: BedtimeProvider = BedtimeProvider()
) {

    fun reschedule() {
        val prefs = BriefingPreferences(context)
        cancelAll()
        if (!prefs.scheduleEnabled) return

        val now = System.currentTimeMillis()
        val morningTime = if (prefs.morningTime == DEFAULT_MORNING_TIME) {
            bedtimeProvider.suggestedMorningTime(now, prefs.morningTime)
        } else {
            prefs.morningTime
        }

        scheduleSlot(SLOT_MORNING, morningTime)
        scheduleSlot(SLOT_EVENING, prefs.eveningTime)
        scheduleSlot(SLOT_NIGHT, prefs.nightTime)
    }

    fun cancelAll() {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        SLOT_REQUEST_CODES.forEach { (slot, code) ->
            alarmManager.cancel(pendingIntent(slot, code))
        }
    }

    private fun scheduleSlot(slot: String, timeText: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerAt = nextTriggerAt(timeText, System.currentTimeMillis()) ?: return
        val code = SLOT_REQUEST_CODES[slot] ?: return
        val pending = pendingIntent(slot, code)

        try {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        } catch (_: Throwable) {
            // 某些 ROM 会限制精确闹钟，退回非精确调度
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } catch (_: Throwable) {
            }
        }
    }

    private fun pendingIntent(slot: String, requestCode: Int): PendingIntent {
        val intent = Intent(context, BriefingTimeReceiver::class.java).apply {
            action = BriefingTimeReceiver.ACTION_BRIEFING_TIME
            putExtra(BriefingTimeReceiver.EXTRA_SLOT, slot)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val DEFAULT_MORNING_TIME = "07:00"
        const val SLOT_MORNING = "morning"
        const val SLOT_EVENING = "evening"
        const val SLOT_NIGHT = "night"

        val SLOT_REQUEST_CODES = mapOf(
            SLOT_MORNING to 1001,
            SLOT_EVENING to 1002,
            SLOT_NIGHT to 1003
        )

        /**
         * 返回"今天或明天的该时刻"。
         */
        fun nextTriggerAt(timeText: String, nowMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long? {
            val parts = timeText.split(":")
            if (parts.size != 2) return null
            val hour = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
            val minute = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null

            val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
            var candidate = now.toLocalDate().atTime(hour, minute).atZone(zoneId)
            if (candidate.toInstant().toEpochMilli() <= nowMillis) {
                candidate = candidate.plusDays(1)
            }
            return candidate.toInstant().toEpochMilli()
        }
    }
}
