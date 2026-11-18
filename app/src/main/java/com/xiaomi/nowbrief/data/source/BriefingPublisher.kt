package com.xiaomi.nowbrief.data.source

import android.content.Context
import com.xiaomi.nowbrief.data.model.BriefingData

/**
 * 预排完成后的统一出口：小组件、焦点通知、下一次调度。
 * 所有步骤都做了降级保护，任何一步失败都不影响缓存落盘。
 */
class BriefingPublisher(private val context: Context) {

    fun publish(data: BriefingData) {
        try {
            NowBriefWidgetProvider.updateAll(context)
        } catch (_: Throwable) {
        }
        try {
            FocusNotificationPublisher(context).publish(data)
        } catch (_: Throwable) {
        }
        try {
            BriefingScheduler(context).reschedule()
        } catch (_: Throwable) {
        }
    }
}
