package io.github.ericfl1998.hyperbrief.data.source

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * 闹钟关闭联动的应用内接收器（exported=false，仅供本应用或 adb 自测）。
 * 跨进程的真实链路是 DeskClockHook → 导出 Provider `call("alarm_dismissed")` → AlarmRefreshTrigger。
 */
open class AlarmTriggerReceiver : BroadcastReceiver() {

    companion object {
        const val TAG = "AlarmTriggerReceiver"
        const val ACTION_ALARM_DISMISSED = "io.github.ericfl1998.hyperbrief.action.ALARM_DISMISSED"
        const val ACTION_ALARM_CANCEL = "action.alarm_cancel"
        const val ACTION_SNOOZE_CANCEL = "action.snooze_cancel"
        const val ACTION_DISMISS_ALARM = "android.intent.action.DISMISS_ALARM"

        val HANDLED_ACTIONS = setOf(
            ACTION_ALARM_DISMISSED,
            ACTION_ALARM_CANCEL,
            ACTION_SNOOZE_CANCEL,
            ACTION_DISMISS_ALARM
        )
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val action = intent.action ?: return
        if (action !in HANDLED_ACTIONS) return
        Log.d(TAG, "Received alarm dismiss action: $action, triggering pipeline")
        onAlarmDismissed(context, intent)
    }

    protected open fun onAlarmDismissed(context: Context, intent: Intent) {
        val prefs = BriefingPreferences(context)
        if (!prefs.alarmLinkageEnabled) {
            Log.d(TAG, "Alarm linkage is disabled in preferences, skip pipeline.")
            return
        }

        AlarmRefreshTrigger.request(context)
    }
}
