package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.util.Log

/**
 * 小爱原声播报桥：把简报全文写入共享状态，并通知 voiceassist 进程里的 hook。
 * hook 会调用小爱自己的 TTS 实现朗读，音色与超级小爱一致。
 */
class XiaoAiTtsBridge(
    private val context: Context,
    private val preferences: BriefingPreferences = BriefingPreferences(context)
) {

    fun speak(text: String, voice: String = ""): Boolean {
        if (text.isBlank()) return false
        preferences.speechText = text
        preferences.speechVoice = voice
        preferences.speechRequestId = preferences.speechRequestId + 1
        notifyHook()
        Log.i("HyperBrief-TTS", "Fallback to XiaoAi TTS requested (${text.length} characters)")
        return true
    }

    fun stop() {
        preferences.speechText = ""
        preferences.speechRequestId = preferences.speechRequestId + 1
        notifyHook()
    }

    private fun notifyHook() {
        try {
            context.contentResolver.notifyChange(VoiceStateProvider.CONTENT_URI, null)
        } catch (_: Throwable) {
        }
    }
}
