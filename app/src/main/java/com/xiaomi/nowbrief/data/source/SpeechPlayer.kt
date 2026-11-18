package com.xiaomi.nowbrief.data.source

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 系统 TTS 播报器。小爱同学自己的音色只在 `com.miui.voiceassist` 进程内可用，
 * 因此这里用系统 TTS 播报，并把设置里的音色映射成语速/音高预设；
 * 需要真正用小爱音色时，由 LSPosed hook 接管（见 VoiceAssistHook）。
 */
data class SpeechVoiceProfile(val rate: Float, val pitch: Float)

object SpeechVoiceProfiles {
    fun of(name: String): SpeechVoiceProfile = when (name) {
        "甜美女声" -> SpeechVoiceProfile(rate = 1.0f, pitch = 1.15f)
        "青涩少年" -> SpeechVoiceProfile(rate = 1.05f, pitch = 0.9f)
        "智雅知性" -> SpeechVoiceProfile(rate = 0.95f, pitch = 1.0f)
        "茉莉" -> SpeechVoiceProfile(rate = 1.0f, pitch = 1.05f)
        else -> SpeechVoiceProfile(rate = 1.0f, pitch = 1.0f)
    }
}

class SpeechPlayer(private val context: Context) {

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private var tts: TextToSpeech? = null
    private var pendingText: String? = null
    private var pendingVoice: String = "茉莉"

    private fun ensureEngine() {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.SIMPLIFIED_CHINESE
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }
                })
                pendingText?.let { text ->
                    val voice = pendingVoice
                    pendingText = null
                    speakNow(text, voice)
                }
            }
        }
    }

    fun speak(text: String, voice: String) {
        if (text.isBlank()) return
        ensureEngine()
        if (tts == null) return
        pendingVoice = voice
        val profile = SpeechVoiceProfiles.of(voice)
        tts?.setSpeechRate(profile.rate)
        tts?.setPitch(profile.pitch)
        // 引擎可能仍在异步初始化，先存起来等 onInit
        if (tts?.isSpeaking == false) {
            speakNow(text, voice)
        } else {
            pendingText = text
        }
    }

    private fun speakNow(text: String, voice: String) {
        val profile = SpeechVoiceProfiles.of(voice)
        tts?.setSpeechRate(profile.rate)
        tts?.setPitch(profile.pitch)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE_ID)
        _isSpeaking.value = true
    }

    fun stop() {
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
        _isSpeaking.value = false
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        _isSpeaking.value = false
    }

    companion object {
        const val UTTERANCE_ID = "nowbrief_speech"
    }
}
