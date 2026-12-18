package io.github.ericfl1998.hyperbrief.data.source

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * 通过通知监听（需用户在系统设置里授权「通知使用权」）读取小爱建议、米家、
 * 音乐/新闻应用发出的推荐通知。不做任何无障碍模拟点击，仅读取文本。
 */
class SuggestionListenerService : NotificationListenerService() {

    private var lastMedia: io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData? = null

    override fun onListenerConnected() {
        super.onListenerConnected()
        runCatching { activeNotifications.orEmpty().sortedBy { it.postTime }.forEach { onNotificationPosted(it) } }
        refreshMusic()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        rebindIfGranted(this)
        if (lastMedia != null) {
            lastMedia = null
            AlarmRefreshTrigger.request(applicationContext, notify = false)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn?.packageName in BriefingPreferences(applicationContext).musicProvider.packages) refreshMusic()
    }

    private fun refreshMusic() {
        val provider = BriefingPreferences(applicationContext).musicProvider
        val current = MusicSessionSource(applicationContext).read(provider)
        if (current == lastMedia) return
        lastMedia = current
        AlarmRefreshTrigger.request(applicationContext, notify = false)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        if (sbn.packageName == packageName) return
        if (sbn.packageName in BriefingPreferences(applicationContext).musicProvider.packages) refreshMusic()

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()

        val category = SuggestionClassifier.classify(sbn.packageName, title, text) ?: return
        SuggestionInbox(applicationContext).captureNotification(
            packageName = sbn.packageName,
            title = title,
            body = text,
            nowMillis = sbn.postTime
        )
        if (category != SuggestionCategory.MUSIC) AlarmRefreshTrigger.request(applicationContext, notify = false)
    }

    companion object {
        fun rebindIfGranted(context: android.content.Context) {
            val component = android.content.ComponentName(context, SuggestionListenerService::class.java)
            val manager = context.getSystemService(android.app.NotificationManager::class.java) ?: return
            if (manager.isNotificationListenerAccessGranted(component)) {
                runCatching { requestRebind(component) }
            }
        }

        const val OBSERVED_PACKAGES_DOC = "com.miui.personalassistant, com.xiaomi.smarthome, 音乐/新闻类应用"
    }
}
