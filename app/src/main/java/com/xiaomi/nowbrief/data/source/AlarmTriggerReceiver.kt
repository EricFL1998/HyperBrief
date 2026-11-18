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
 * 闹钟关闭联动：LSPosed 的 DeskClockHook 会把时钟的隐式广播转成定向广播发到这里，
 * 收到后立即预排今日简报。开关受设置里的「闹钟联动触发」控制。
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
