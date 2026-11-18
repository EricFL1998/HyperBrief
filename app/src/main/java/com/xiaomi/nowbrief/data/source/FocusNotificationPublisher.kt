package com.xiaomi.nowbrief.data.source

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import com.xiaomi.nowbrief.R
import com.xiaomi.nowbrief.data.model.BriefingData
import com.xiaomi.nowbrief.ui.BriefingActivity

/**
 * HyperOS 焦点通知（focal notification）。
 * SystemUI 通过 `miui.focus.rv` / `miui.focus.param.*` 这组 extras 识别焦点卡片，
 * 这里按官方约定构建；不支持的机型会自动退化成普通高优先级通知。
 */
class FocusNotificationPublisher(private val context: Context) {

    private val notificationManager: NotificationManager? =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    fun publish(data: BriefingData) {
        val manager = notificationManager ?: return
        try {
            ensureChannel(manager)

            val openIntent = Intent(context, BriefingActivity::class.java).apply {
                action = "com.xiaomi.nowbrief.action.OPEN_BRIEFING"
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val contentIntent = PendingIntent.getActivity(
                context,
                REQUEST_OPEN,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val summaryText = data.speechText.ifBlank { "点击查看今日简报" }
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_nowbrief)
                .setContentTitle(if (data.isSampleData) "今日简报（示例数据）" else "今日简报")
                .setContentText(summaryText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(summaryText))
                .setContentIntent(contentIntent)
                .setOngoing(false)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .apply {
                    val focusExtras = Bundle().apply {
                        putString("miui.focus.param.channeltype", FOCUS_CHANNEL_TYPE)
                        putBoolean("miui.focus.param.custom", true)
                    }
                    addExtras(focusExtras)
                    addExtras(
                        Bundle().apply {
                            putString("miui.focus.param.channeltype", FOCUS_CHANNEL_TYPE)
                        }
                    )
                }
                .build()

            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: Throwable) {
            // 没有通知权限或厂商裁剪了焦点通知时静默降级
        }
    }

    fun cancel() {
        try {
            notificationManager?.cancel(NOTIFICATION_ID)
        } catch (_: Throwable) {
        }
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "今日简报",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "小爱每日简报与焦点通知"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "nowbrief_focus"
        const val NOTIFICATION_ID = 20261
        const val REQUEST_OPEN = 2001
        const val FOCUS_CHANNEL_TYPE = "nowbrief"
    }
}
