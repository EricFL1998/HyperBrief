package io.github.ericfl1998.hyperbrief.data.source

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 通知栏「朗读」按钮：使用系统离线 TTS 朗读简报全文，失败时回退到小爱播报。
 */
class NotificationSpeakReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        val appContext = context.applicationContext ?: context
        val text = intent?.getStringExtra(EXTRA_TEXT)?.trim().orEmpty()
            .ifBlank { PreRenderCache(appContext).getLatestBriefingData().speechText.trim() }
        if (text.isBlank()) return

        val local = localBridge ?: LocalTtsBridge(appContext).also { localBridge = it }
        val xiaoAi = XiaoAiTtsBridge(appContext)
        val voice = BriefingPreferences(appContext).voice
        val fallback: () -> Unit = { xiaoAi.speak(text, voice) }
        local.stop()
        if (!local.speak(text, fallback)) {
            fallback()
        }
    }

    companion object {
        const val ACTION_SPEAK = "io.github.ericfl1998.hyperbrief.action.SPEAK_BRIEFING"
        const val EXTRA_TEXT = "speech_text"

        @Volatile
        private var localBridge: LocalTtsBridge? = null
    }
}
