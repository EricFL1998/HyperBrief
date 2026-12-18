package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import io.github.ericfl1998.hyperbrief.data.model.BriefingData

/**
 * 预排完成后的统一出口：小组件、焦点通知、下一次调度。
 * 所有步骤都做了降级保护，任何一步失败都不影响缓存落盘。
 */
class BriefingPublisher(private val context: Context) {

    fun publish(data: BriefingData, notify: Boolean = true) {
        try {
            HyperBriefWidgetProvider.updateAll(context)
        } catch (_: Throwable) {
        }
        try {
            if (notify) FocusNotificationPublisher(context).publish(data)
        } catch (_: Throwable) {
        }
        try {
            SmartNotificationScheduler(context).reschedule(data)
        } catch (_: Throwable) {
        }
        try {
            BriefingScheduler(context).reschedule()
        } catch (_: Throwable) {
        }
    }
}
