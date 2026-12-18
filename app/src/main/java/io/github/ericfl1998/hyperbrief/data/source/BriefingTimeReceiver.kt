package io.github.ericfl1998.hyperbrief.data.source

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 分时段预排触发器：AlarmManager 在设置的晨间/下班/睡前时间唤醒它，
 * 刷新简报后立刻安排下一次，形成闭环。
 */
open class BriefingTimeReceiver : BroadcastReceiver() {

    companion object {
        const val TAG = "BriefingTimeReceiver"
        const val ACTION_BRIEFING_TIME = "io.github.ericfl1998.hyperbrief.action.BRIEFING_TIME"
        const val ACTION_CONSOLIDATE_PREFERENCES = "io.github.ericfl1998.hyperbrief.action.CONSOLIDATE_PREFERENCES"
        const val ACTION_SMART_NOTIFICATION = "io.github.ericfl1998.hyperbrief.action.SMART_NOTIFICATION"
        const val EXTRA_SLOT = "slot"
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        when (intent?.action) {
            ACTION_SMART_NOTIFICATION -> {
                SmartNotificationScheduler(context).handleAlarm()
            }
            ACTION_CONSOLIDATE_PREFERENCES -> {
                RecommendationFeedbackStore(context).consolidatePreferences()
                BriefingScheduler(context).reschedule()
            }
            ACTION_BRIEFING_TIME -> {
                val prefs = BriefingPreferences(context)
                if (!prefs.scheduleEnabled) return
                AlarmRefreshTrigger.request(context)
                BriefingScheduler(context).reschedule()
            }
        }
    }
}
