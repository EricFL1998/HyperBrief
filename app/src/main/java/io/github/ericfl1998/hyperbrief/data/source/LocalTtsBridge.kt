package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * 本地模型附带 TTS 时的本地朗读桥：优先使用小米本地语音引擎，
 * 在本地模型不可用或初始化失败时由调用方回退到小爱 TTS。
 */
class LocalTtsBridge(context: Context) {
    private val appContext = context.applicationContext
    private val ready = AtomicBoolean(false)
    private val pendingText = AtomicReference<String?>(null)
    @Volatile
    private var tts: TextToSpeech? = null

    private val initListener = TextToSpeech.OnInitListener { status ->
        if (status == TextToSpeech.SUCCESS) {
            try {
                tts?.language = Locale.CHINA
            } catch (_: Throwable) {
            }
            ready.set(true)
            pendingText.getAndSet(null)?.let { speakNow(it) }
        }
    }

    @Volatile
    private var initialized = false

    private fun ensureInitialized() {
        if (initialized) return
        initialized = true
        val engine = preferredEnginePackage()
        tts = try {
            if (engine != null) {
                TextToSpeech(appContext, initListener, engine)
            } else {
                TextToSpeech(appContext, initListener)
            }
        } catch (_: Throwable) {
            try {
                TextToSpeech(appContext, initListener)
            } catch (_: Throwable) {
                null
            }
        }
    }

    fun isAvailable(): Boolean {
        ensureInitialized()
        return tts != null
    }

    fun speak(text: String): Boolean {
        ensureInitialized()
        if (text.isBlank() || tts == null) return false
        if (!ready.get()) {
            pendingText.set(text)
            return true
        }
        return speakNow(text)
    }

    fun stop() {
        pendingText.set(null)
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
    }

    fun shutdown() {
        pendingText.set(null)
        try {
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
    }

    private fun speakNow(text: String): Boolean {
        return try {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "hyperbrief-${UUID.randomUUID()}") == TextToSpeech.SUCCESS
        } catch (_: Throwable) {
            false
        }
    }

    private fun preferredEnginePackage(): String? {
        val packageManager = appContext.packageManager ?: return null
        val candidates = listOf("com.xiaomi.mibrain.speech", "com.xiaomi.aiservice")
        for (candidate in candidates) {
            try {
                packageManager.getPackageInfo(candidate, 0)
                return candidate
            } catch (_: Throwable) {
            }
        }
        return null
    }
}
