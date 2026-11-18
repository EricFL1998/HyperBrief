package com.xiaomi.nowbrief.data.source

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

open class AlarmTriggerReceiver : BroadcastReceiver() {
    companion object {
        const val TAG = "AlarmTriggerReceiver"
        const val ACTION_ALARM_CANCEL = "action.alarm_cancel"
        const val ACTION_SNOOZE_CANCEL = "action.snooze_cancel"
        const val ACTION_DISMISS_ALARM = "android.intent.action.DISMISS_ALARM"
    }

    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        val prefs = BriefingPreferences(context)
        if (!prefs.alarmLinkageEnabled) {
            Log.d(TAG, "Alarm linkage is disabled in preferences, skip pipeline.")
            return
        }

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                Log.d(TAG, "Executing background brief pre-rendering pipeline on alarm dismissal...")
                val repository = BriefingRepository(context)
                val briefingData = repository.refreshBriefing()
                Log.d(TAG, "Pre-render pipeline complete! Generated speech: ${briefingData.speechText.take(30)}...")
            } catch (e: Throwable) {
                Log.e(TAG, "Failed to pre-render briefing data on alarm dismissal", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
