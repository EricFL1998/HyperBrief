package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.UUID

/**
 * 系统语音引擎播报桥：直接使用设备上的离线语音引擎朗读简报。
 * 初始化或语言不可用时通过回调回退到小爱播报桥，避免静默无声。
 */
class LocalTtsBridge(context: Context) {
    private val appContext = context.applicationContext ?: context
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()

    private enum class State { NEW, INITIALIZING, READY, FAILED, RELEASED }

    private var state = State.NEW
    private var tts: TextToSpeech? = null
    private var pendingText: String? = null
    private var pendingFallback: (() -> Unit)? = null
    private var pendingDone: (() -> Unit)? = null
    private var activeDone: (() -> Unit)? = null
    private var initTimeout: Runnable? = null

    private val initListener = TextToSpeech.OnInitListener { status -> onInit(status) }

    private fun ensureInitialized() {
        synchronized(lock) {
            if (state != State.NEW) return
            state = State.INITIALIZING
        }
        val engine = preferredEnginePackage()
        val newTts = try {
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
        if (newTts == null) {
            Log.w(TAG, "TextToSpeech engine unavailable")
            failPending()
            return
        }
        synchronized(lock) {
            if (state == State.RELEASED || state == State.FAILED) {
                runCatching { newTts.shutdown() }
                return
            }
            tts = newTts
        }
        val timeout = Runnable {
            if (state == State.INITIALIZING) {
                Log.w(TAG, "TextToSpeech initialization timed out")
                failPending()
            }
        }
        synchronized(lock) {
            if (state == State.INITIALIZING) {
                initTimeout = timeout
                mainHandler.postDelayed(timeout, INIT_TIMEOUT_MS)
            }
        }
    }

    private fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            Log.w(TAG, "TextToSpeech init failed: $status")
            failPending()
            return
        }
        val engine = synchronized(lock) { tts }
        if (engine == null) {
            failPending()
            return
        }
        runCatching {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) = notifyCompleted()
                override fun onError(utteranceId: String?) = notifyCompleted()
                override fun onError(utteranceId: String?, errorCode: Int) = notifyCompleted()
            })
        }
        val supported = try {
            val result = engine.setLanguage(Locale.SIMPLIFIED_CHINESE)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                val fallback = engine.setLanguage(Locale.CHINA)
                fallback != TextToSpeech.LANG_MISSING_DATA && fallback != TextToSpeech.LANG_NOT_SUPPORTED
            } else {
                true
            }
        } catch (_: Throwable) {
            false
        }
        if (!supported) {
            Log.w(TAG, "TextToSpeech Chinese language unavailable")
            failPending()
            return
        }
        var textToSpeak: String? = null
        var fallback: (() -> Unit)? = null
        synchronized(lock) {
            if (state != State.INITIALIZING) return
            state = State.READY
            cancelTimeoutLocked()
            textToSpeak = pendingText
            pendingText = null
            fallback = pendingFallback
            pendingFallback = null
            activeDone = pendingDone
            pendingDone = null
        }
        Log.i(TAG, "TextToSpeech ready")
        if (textToSpeak != null && !speakNow(textToSpeak)) {
            synchronized(lock) { state = State.FAILED }
            Log.w(TAG, "TextToSpeech speak failed")
            fallback?.invoke()
        }
    }

    fun isAvailable(): Boolean {
        ensureInitialized()
        synchronized(lock) { return state == State.INITIALIZING || state == State.READY }
    }

    fun speak(text: String, onFailure: (() -> Unit)? = null, onDone: (() -> Unit)? = null): Boolean {
        if (text.isBlank()) return false
        ensureInitialized()
        var fallbackNow: (() -> Unit)? = null
        val accepted = synchronized(lock) {
            when (state) {
                State.READY -> {
                    activeDone = onDone
                    if (speakNow(text)) return true
                    activeDone = null
                    state = State.FAILED
                    fallbackNow = onFailure
                    false
                }
                State.INITIALIZING -> {
                    pendingText = text
                    pendingFallback = onFailure
                    pendingDone = onDone
                    true
                }
                else -> {
                    fallbackNow = onFailure
                    false
                }
            }
        }
        if (!accepted) {
            fallbackNow?.invoke()
            return false
        }
        return true
    }

    fun stop() {
        synchronized(lock) {
            pendingText = null
            pendingFallback = null
            pendingDone = null
            activeDone = null
        }
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        val engine = synchronized(lock) {
            state = State.RELEASED
            pendingText = null
            pendingFallback = null
            pendingDone = null
            activeDone = null
            cancelTimeoutLocked()
            tts.also { tts = null }
        }
        runCatching { engine?.shutdown() }
    }

    private fun notifyCompleted() {
        val done = synchronized(lock) {
            val callback = activeDone
            activeDone = null
            callback
        }
        if (done != null) mainHandler.post { runCatching { done() } }
    }

    private fun speakNow(text: String): Boolean {
        return try {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "hyperbrief-${UUID.randomUUID()}") == TextToSpeech.SUCCESS
        } catch (_: Throwable) {
            false
        }
    }

    private fun failPending() {
        var fallback: (() -> Unit)? = null
        synchronized(lock) {
            if (state == State.RELEASED) return
            state = State.FAILED
            pendingText = null
            pendingDone = null
            activeDone = null
            cancelTimeoutLocked()
            fallback = pendingFallback
            pendingFallback = null
        }
        fallback?.invoke()
    }

    private fun cancelTimeoutLocked() {
        initTimeout?.let { mainHandler.removeCallbacks(it) }
        initTimeout = null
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

    private companion object {
        const val TAG = "HyperBrief-TTS"
        const val INIT_TIMEOUT_MS = 5_000L
    }
}
