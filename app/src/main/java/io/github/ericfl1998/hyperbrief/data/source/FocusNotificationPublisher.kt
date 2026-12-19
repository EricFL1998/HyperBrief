package io.github.ericfl1998.hyperbrief.data.source

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Bundle
import android.util.Log
import androidx.core.app.NotificationCompat
import io.github.ericfl1998.hyperbrief.R
import io.github.ericfl1998.hyperbrief.data.model.BriefingData
import io.github.ericfl1998.hyperbrief.ui.BriefingActivity

/** HyperOS native focus notification with a standard Android notification fallback. */
class FocusNotificationPublisher(private val context: Context) {
    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    fun publish(data: BriefingData) = synchronized(notificationLock) {
        val payload = FocusNotificationPayload.from(data)
        if (payload != null && visibleBriefings == 0 && BriefingPreferences(context).briefingNotificationsEnabled) {
            post(payload, NOTIFICATION_ID, data.generatedTimestamp)
        }
    }

    internal fun publishSmart(payload: FocusNotificationPayload): Boolean = synchronized(notificationLock) {
        if (visibleBriefings == 0 && BriefingPreferences(context).briefingNotificationsEnabled) {
            post(payload, NOTIFICATION_ID, System.currentTimeMillis())
        } else {
            false
        }
    }

    fun preview(): Boolean = synchronized(notificationLock) {
        val latest = PreRenderCache(context).getLatestBriefingData()
        val speech = latest.speechText.trim().ifBlank { "暂无简报内容，点击打开 HyperBrief" }
        post(
            FocusNotificationPayload("简报提醒预览", speech, "${latest.cards.size} 项内容", speech, speech),
            PREVIEW_NOTIFICATION_ID,
            System.currentTimeMillis()
        )
    }

    fun onBriefingOpened() = synchronized(notificationLock) {
        visibleBriefings++
        cancel()
    }

    fun onBriefingClosed() = synchronized(notificationLock) {
        visibleBriefings = (visibleBriefings - 1).coerceAtLeast(0)
    }

    fun cancel() = synchronized(notificationLock) {
        try {
            notificationManager?.cancel(NOTIFICATION_ID)
            notificationManager?.cancel(PREVIEW_NOTIFICATION_ID)
            lastPayload = null
            lastNotificationId = 0
            lastTimestamp = 0L
            lastSpeaking = false
        } catch (failure: Exception) {
            Log.w(TAG, "Unable to clear briefing notification", failure)
        }
    }

    fun updateSpeaking(speaking: Boolean): Boolean = synchronized(notificationLock) {
        val payload = lastPayload ?: return false
        if (lastNotificationId == 0) return false
        post(payload, lastNotificationId, lastTimestamp, speaking)
    }

    private fun post(payload: FocusNotificationPayload, id: Int, timestamp: Long, speaking: Boolean = false): Boolean {
        val manager = notificationManager ?: return false
        if (!manager.areNotificationsEnabled()) return false
        return try {
            ensureChannel(manager)
            if (manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE) return false
            val openIntent = Intent(context, BriefingActivity::class.java).apply {
                action = "io.github.ericfl1998.hyperbrief.action.OPEN_BRIEFING"
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val contentIntent = PendingIntent.getActivity(
                context, REQUEST_OPEN, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val speakIntent = Intent(context, NotificationSpeakReceiver::class.java).apply {
                action = NotificationSpeakReceiver.ACTION_SPEAK
                addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                putExtra(NotificationSpeakReceiver.EXTRA_TEXT, payload.speechText.ifBlank { payload.detail })
            }
            val speakIntentPending = PendingIntent.getBroadcast(
                context, REQUEST_SPEAK, speakIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val actionTitle = if (speaking) "正在朗读" else "朗读"
            val actionIcon = if (speaking) R.drawable.ic_notification_speaking else R.drawable.ic_notification_speak
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_hyperbrief)
                .setContentTitle(payload.title)
                .setContentText(FocusNotificationPayload.compactLine(payload.summary))
                .setSubText(payload.countText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(payload.detail))
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setOngoing(false)
                .setWhen(timestamp)
                .setShowWhen(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .addAction(R.drawable.ic_stat_hyperbrief, "打开简报", contentIntent)
                .addAction(actionIcon, actionTitle, speakIntentPending)
            val pictures = Bundle().apply {
                putParcelable(FocusNotificationPayload.PICTURE_KEY, Icon.createWithResource(context, R.drawable.ic_stat_hyperbrief))
                putParcelable("miui.focus.pic_speak", Icon.createWithResource(context, actionIcon))
            }
            val speakAction = android.app.Notification.Action.Builder(
                Icon.createWithResource(context, actionIcon),
                actionTitle,
                speakIntentPending
            ).build()
            val openAction = android.app.Notification.Action.Builder(
                Icon.createWithResource(context, R.drawable.ic_stat_hyperbrief),
                "打开简报",
                contentIntent
            ).build()
            val focusActions = Bundle().apply {
                putParcelable(FocusNotificationPayload.ACTION_OPEN, openAction)
                putParcelable(FocusNotificationPayload.ACTION_SPEAK, speakAction)
            }
            builder.addExtras(Bundle().apply {
                putString("miui.focus.param", payload.toFocusJson(speaking = speaking))
                putBundle("miui.focus.pics", pictures)
                putBundle("miui.focus.actions", focusActions)
            })
            try {
                manager.notify(id, builder.build())
            } catch (failure: Exception) {
                Log.w(TAG, "Focus notification unavailable, using standard notification", failure)
                builder.extras.remove("miui.focus.param")
                builder.extras.remove("miui.focus.pics")
                builder.extras.remove("miui.focus.actions")
                manager.notify(id, builder.build())
            }
            lastPayload = payload
            lastNotificationId = id
            lastTimestamp = timestamp
            lastSpeaking = speaking
            true
        } catch (failure: Exception) {
            Log.w(TAG, "Unable to publish briefing notification", failure)
            false
        }
    }

    private fun ensureChannel(manager: NotificationManager) {
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL_ID, "今日简报", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "每日简报与超级岛通知"
            setShowBadge(false)
        })
    }

    companion object {
        private const val TAG = "HyperBriefNotification"
        const val CHANNEL_ID = "hyperbrief_focus"
        const val NOTIFICATION_ID = 20261
        const val PREVIEW_NOTIFICATION_ID = 20262
        const val REQUEST_OPEN = 2001
        const val REQUEST_SPEAK = 2002
        private val notificationLock = Any()
        private var visibleBriefings = 0
        private var lastPayload: FocusNotificationPayload? = null
        private var lastNotificationId = 0
        private var lastTimestamp = 0L
        private var lastSpeaking = false
    }
}
