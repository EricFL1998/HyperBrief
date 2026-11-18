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
 * 分时段预排触发器：AlarmManager 在设置的晨间/下班/睡前时间唤醒它，
 * 刷新简报后立刻安排下一次，形成闭环。
 */
open class BriefingTimeReceiver : BroadcastReceiver() {

    companion object {
        const val TAG = "BriefingTimeReceiver"
        const val ACTION_BRIEFING_TIME = "com.xiaomi.nowbrief.action.BRIEFING_TIME"
        const val EXTRA_SLOT = "slot"
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        if (intent?.action != ACTION_BRIEFING_TIME) return

        val prefs = BriefingPreferences(context)
        if (!prefs.scheduleEnabled) return

        val pending = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                val data = BriefingRepository(context).refreshBriefing()
                Log.d(TAG, "Scheduled refresh done: ${data.cards.size} cards, sample=${data.isSampleData}")
            } catch (t: Throwable) {
                Log.e(TAG, "Scheduled refresh failed", t)
            } finally {
                try {
                    BriefingScheduler(context).reschedule()
                } finally {
                    pending.finish()
                    scope.cancel()
                }
            }
        }
    }
}
