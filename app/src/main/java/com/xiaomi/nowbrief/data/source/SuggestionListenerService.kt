package com.xiaomi.nowbrief.data.source

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * 通过通知监听（需用户在系统设置里授权「通知使用权」）读取小爱建议、米家、
 * 音乐/新闻应用发出的推荐通知。不做任何无障碍模拟点击，仅读取文本。
 */
class SuggestionListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        if (sbn.packageName == packageName) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()

        SuggestionInbox(applicationContext).captureNotification(
            packageName = sbn.packageName,
            title = title,
            body = text
        )
    }

    companion object {
        const val OBSERVED_PACKAGES_DOC = "com.miui.personalassistant, com.xiaomi.smarthome, 音乐/新闻类应用"
    }
}
