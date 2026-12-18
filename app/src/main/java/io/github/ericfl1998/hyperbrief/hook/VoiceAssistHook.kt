package io.github.ericfl1998.hyperbrief.hook

import io.github.libxposed.api.XposedInterface.Chain

sealed interface SpeakAction {
    object Mute : SpeakAction
    data class Override(val text: String) : SpeakAction
    object PassThrough : SpeakAction
}

data class VoiceState(
    val muted: Boolean = false,
    val speechOverride: String = ""
)

/**
 * 进程内直接配置（测试 / hook 自己使用）。
 */
object VoiceAssistHookConfig {
    @Volatile
    var isMuted: Boolean = false

    @Volatile
    var speechOverride: String? = null

    @Volatile
    var speechInterceptor: ((String) -> String?)? = null

    fun reset() {
        isMuted = false
        speechOverride = null
        speechInterceptor = null
    }
}

/**
 * hook 侧缓存的远端状态：由 ContentObserver 更新，speak 路径不再做跨进程查询。
 */
object RemoteVoiceState {
    @Volatile
    var current: VoiceState = VoiceState()
}

class VoiceAssistSpeechHandler(
    private val config: VoiceAssistHookConfig = VoiceAssistHookConfig,
    private val remoteState: () -> VoiceState = { RemoteVoiceState.current }
) {
    fun processSpeak(text: String?): SpeakAction {
        val remote = runCatching { remoteState() }.getOrDefault(VoiceState())
        if (config.isMuted || remote.muted) return SpeakAction.Mute

        val localOverride = config.speechOverride?.takeIf { it.isNotBlank() }
        if (localOverride != null) return SpeakAction.Override(localOverride)

        val remoteOverride = remote.speechOverride.takeIf { it.isNotBlank() }
        if (remoteOverride != null) return SpeakAction.Override(remoteOverride)

        val intercepted = text?.let { config.speechInterceptor?.invoke(it) }
        if (intercepted != null) return SpeakAction.Override(intercepted)
        return SpeakAction.PassThrough
    }
}

private fun Chain.interceptSpeak(handler: VoiceAssistSpeechHandler): Any? {
    val text = getArg(0) as? String
    return when (val action = handler.processSpeak(text)) {
        is SpeakAction.Mute -> null
        is SpeakAction.Override -> proceed(arrayOf<Any?>(action.text))
        is SpeakAction.PassThrough -> proceed()
    }
}

open class VoiceAssistHook(
    private val handler: VoiceAssistSpeechHandler = VoiceAssistSpeechHandler(),
    private val ttsHook: XiaoAiTtsHook = XiaoAiTtsHook()
) {

    open fun hook(classLoader: ClassLoader) {
        hookSpeechSynthesizer(classLoader)
        hookVoiceAssistFallback(classLoader)
        // 真正的小爱发声实现（混淆类）由 TTS hook 接管
        ttsHook.hook(classLoader)
        LocalModelHook().hook(classLoader)
    }

    private fun hookSpeechSynthesizer(classLoader: ClassLoader) {
        try {
            Lx.hookMethod("com.xiaomi.ai.api.SpeechSynthesizer", classLoader, "speak", arrayOf(String::class.java)) { chain ->
                val text = chain.getArg(0) as? String
                Lx.log("[HyperBrief-Hook] SpeechSynthesizer.speak: length=${text?.length}")
                chain.interceptSpeak(handler)
            } ?: throw NoSuchMethodException("SpeechSynthesizer#speak")
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] SpeechSynthesizer hook failed: ${t.message}")
        }
    }

    private fun hookVoiceAssistFallback(classLoader: ClassLoader) {
        try {
            Lx.hookMethod("com.xiaomi.voiceassist.tts.TtsManager", classLoader, "speak", arrayOf(String::class.java)) { chain ->
                val text = chain.getArg(0) as? String
                Lx.log("[HyperBrief-Hook] TtsManager.speak: length=${text?.length}")
                chain.interceptSpeak(handler)
            } ?: throw NoSuchMethodException("TtsManager#speak")
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] TtsManager fallback hook failed: ${t.message}")
        }
    }
}
