package io.github.ericfl1998.hyperbrief.data.source

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper

/**
 * 通知栏「朗读 / 正在朗读」按钮：
 * 首次点击使用系统离线 TTS 朗读，按钮切换为「正在朗读」；
 * 再次点击停止朗读并恢复「朗读」。朗读结束后自动恢复。
 */
class NotificationSpeakReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null) return
        val appContext = context.applicationContext ?: context
        val publisher = FocusNotificationPublisher(appContext)
        val local = localBridge ?: LocalTtsBridge(appContext).also { localBridge = it }
        val xiaoAi = XiaoAiTtsBridge(appContext)

        if (isSpeaking) {
            stopSpeaking(appContext, local, xiaoAi, publisher)
            return
        }

        val text = intent?.getStringExtra(EXTRA_TEXT)?.trim().orEmpty()
            .ifBlank { PreRenderCache(appContext).getLatestBriefingData().speechText.trim() }
        if (text.isBlank()) return

        isSpeaking = true
        publisher.updateSpeaking(true)
        val finish = { finishSpeaking(appContext, publisher) }
        val voice = BriefingPreferences(appContext).voice
        local.stop()
        val fallback: () -> Unit = {
            val ok = xiaoAi.speak(text, voice)
            if (!ok) finish() else scheduleFallbackFinish(appContext, publisher, text.length)
        }
        val accepted = local.speak(text, fallback, onDone = finish)
        if (!accepted) fallback()
    }

    private fun stopSpeaking(
        context: Context,
        local: LocalTtsBridge,
        xiaoAi: XiaoAiTtsBridge,
        publisher: FocusNotificationPublisher
    ) {
        isSpeaking = false
        resetTask?.let { mainHandler.removeCallbacks(it) }
        resetTask = null
        local.stop()
        xiaoAi.stop()
        publisher.updateSpeaking(false)
    }

    private fun finishSpeaking(context: Context, publisher: FocusNotificationPublisher) {
        mainHandler.post {
            resetTask?.let { mainHandler.removeCallbacks(it) }
            resetTask = null
            if (!isSpeaking) return@post
            isSpeaking = false
            publisher.updateSpeaking(false)
        }
    }

    private fun scheduleFallbackFinish(context: Context, publisher: FocusNotificationPublisher, length: Int) {
        resetTask?.let { mainHandler.removeCallbacks(it) }
        val task = Runnable { finishSpeaking(context, publisher) }
        resetTask = task
        mainHandler.postDelayed(task, maxOf(8_000L, length * 220L))
    }

    companion object {
        const val ACTION_SPEAK = "io.github.ericfl1998.hyperbrief.action.SPEAK_BRIEFING"
        const val EXTRA_TEXT = "speech_text"

        @Volatile
        private var isSpeaking = false
        private val mainHandler = Handler(Looper.getMainLooper())
        private var resetTask: Runnable? = null

        @Volatile
        private var localBridge: LocalTtsBridge? = null
    }
}
