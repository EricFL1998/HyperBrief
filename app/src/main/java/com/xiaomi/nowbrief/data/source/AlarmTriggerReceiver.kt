package com.xiaomi.nowbrief.data.source

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 闹钟关闭联动的应用内接收器（exported=false，仅供本应用或 adb 自测）。
 * 跨进程的真实链路是 DeskClockHook → 导出 Provider `call("alarm_dismissed")` → AlarmRefreshTrigger。
 */
open class AlarmTriggerReceiver : BroadcastReceiver() {

    companion object {
        const val TAG = "AlarmTriggerReceiver"
        const val ACTION_ALARM_DISMISSED = "com.xiaomi.nowbrief.action.ALARM_DISMISSED"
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

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val briefingData = BriefingRepository(context).refreshBriefing()
                Log.d(TAG, "Pre-render complete: ${briefingData.cards.size} cards")
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to pre-render briefing data on alarm dismissal", t)
            } finally {
                pendingResult.finish()
                scope.cancel()
            }
        }
    }
}
