package io.github.ericfl1998.hyperbrief.data.source

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant
import java.time.ZoneId

/**
 * 每日简报提醒使用 AlarmManager 调度最近一次时间，到点后安排下一次。
 */
class BriefingScheduler(private val context: Context) {

    fun reschedule() {
        AlarmRefreshTrigger.ensurePeriodic(context)
        AlarmRefreshTrigger.ensureCarWake(context)
        val prefs = BriefingPreferences(context)
        cancelAll()
        val now = System.currentTimeMillis()
        nextConsolidationAt(now)?.let { scheduleConsolidation(it) }
        if (!prefs.scheduleEnabled) return
        val triggerAt = nextReminderAt(prefs.reminderTimes, now) ?: return
        scheduleReminder(triggerAt)
        runCatching { SmartNotificationScheduler(context).reschedule() }
    }

    fun cancelAll() {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        SLOT_REQUEST_CODES.forEach { (slot, code) ->
            alarmManager.cancel(pendingIntent(slot, code))
        }
        alarmManager.cancel(pendingIntent(SLOT_REMINDER, REMINDER_REQUEST_CODE))
        alarmManager.cancel(consolidationPendingIntent())
    }

    private fun scheduleReminder(triggerAt: Long) {
        scheduleAlarm(triggerAt, pendingIntent(SLOT_REMINDER, REMINDER_REQUEST_CODE))
    }

    private fun scheduleConsolidation(triggerAt: Long) {
        scheduleAlarm(triggerAt, consolidationPendingIntent())
    }

    private fun scheduleAlarm(triggerAt: Long, pending: PendingIntent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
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

    private fun consolidationPendingIntent(): PendingIntent {
        val intent = Intent(context, BriefingTimeReceiver::class.java).apply {
            action = BriefingTimeReceiver.ACTION_CONSOLIDATE_PREFERENCES
        }
        return PendingIntent.getBroadcast(
            context,
            CONSOLIDATION_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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
        const val NIGHTLY_CONSOLIDATION_TIME = "23:30"
        private const val SLOT_REMINDER = "reminder"
        private const val REMINDER_REQUEST_CODE = 1004
        private const val CONSOLIDATION_REQUEST_CODE = 1005

        fun nextConsolidationAt(nowMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long? =
            nextTriggerAt(NIGHTLY_CONSOLIDATION_TIME, nowMillis, zoneId)

        val SLOT_REQUEST_CODES = mapOf(
            SLOT_MORNING to 1001,
            SLOT_EVENING to 1002,
            SLOT_NIGHT to 1003
        )

        fun nextReminderAt(times: List<String>, nowMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long? =
            times.mapNotNull { nextTriggerAt(it, nowMillis, zoneId) }.minOrNull()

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
