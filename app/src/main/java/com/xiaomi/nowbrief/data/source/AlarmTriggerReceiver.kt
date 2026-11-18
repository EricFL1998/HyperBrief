package com.xiaomi.nowbrief.data.source

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

open class AlarmTriggerReceiver : BroadcastReceiver() {
    companion object {
        const val TAG = "AlarmTriggerReceiver"
        const val ACTION_ALARM_CANCEL = "action.alarm_cancel"
        const val ACTION_SNOOZE_CANCEL = "action.snooze_cancel"
        const val ACTION_DISMISS_ALARM = "android.intent.action.DISMISS_ALARM"
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val action = intent.action ?: return
        when (action) {
            ACTION_ALARM_CANCEL, ACTION_SNOOZE_CANCEL, ACTION_DISMISS_ALARM -> {
                Log.d(TAG, "Received alarm dismiss action: $action, triggering pipeline")
                onAlarmDismissed(context, intent)
            }
        }
    }

    protected open fun onAlarmDismissed(context: Context, intent: Intent) {
        // Callback hook to trigger background brief preparation pipeline
    }
}
