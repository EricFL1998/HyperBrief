package io.github.ericfl1998.hyperbrief.data.source

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.ericfl1998.hyperbrief.data.model.BriefingData
import org.json.JSONArray

/**
 * 在推荐出发时间前或日程开始前安排一次性提醒，触发后发布智能通知并继续安排下一次。
 */
internal class SmartNotificationScheduler(context: Context) {
    private val appContext = context.applicationContext ?: context
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun reschedule(data: BriefingData = PreRenderCache(appContext).getLatestBriefingData()) {
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(pendingIntent())
        val now = System.currentTimeMillis()
        val next = SmartNotificationPlanner.nextReminder(data, now, deliveredKeys()) ?: return
        val triggerAt = maxOf(next.triggerAt, now + 1_000L)
        try {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent())
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent())
            }
        } catch (_: Throwable) {
            runCatching { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent()) }
        }
    }

    fun handleAlarm(now: Long = System.currentTimeMillis()) {
        val data = PreRenderCache(appContext).getLatestBriefingData()
        val delivered = deliveredKeys()
        val due = SmartNotificationPlanner.dueReminder(data, now, delivered)
        if (due != null) {
            val posted = FocusNotificationPublisher(appContext).publishSmart(due.payload)
            markDelivered(due.key)
            android.util.Log.i("HyperBrief-SmartNotify", "Reminder ${due.key} due, posted=$posted")
        }
        reschedule(data)
    }

    private fun deliveredKeys(): Set<String> = runCatching {
        val array = JSONArray(prefs.getString(KEY_DELIVERED, "[]"))
        (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }.toSet()
    }.getOrDefault(emptySet())

    private fun markDelivered(key: String) {
        val updated = (deliveredKeys() + key).toList().takeLast(80)
        prefs.edit().putString(KEY_DELIVERED, JSONArray(updated).toString()).apply()
    }

    private fun pendingIntent(): PendingIntent =
        PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE,
            Intent(appContext, BriefingTimeReceiver::class.java).apply {
                action = BriefingTimeReceiver.ACTION_SMART_NOTIFICATION
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    companion object {
        private const val PREFS_NAME = "hyperbrief_smart_notifications"
        private const val KEY_DELIVERED = "delivered"
        private const val REQUEST_CODE = 1006
    }
}
