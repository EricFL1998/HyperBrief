package io.github.ericfl1998.hyperbrief.data.source

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 开机后重新注册分时段预排闹钟（AlarmManager 的闹钟在重启后会丢失）。
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                BriefingScheduler(context).reschedule()
                SuggestionListenerService.rebindIfGranted(context)
            }
        }
    }
}
