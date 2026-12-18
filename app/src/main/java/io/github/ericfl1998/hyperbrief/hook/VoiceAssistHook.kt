package io.github.ericfl1998.hyperbrief.hook

import android.content.Context
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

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

private fun XC_MethodHook.MethodHookParam.applyAction(handler: VoiceAssistSpeechHandler) {
    val text = args?.getOrNull(0) as? String
    when (val action = handler.processSpeak(text)) {
        is SpeakAction.Mute -> {
            // 静音：直接拦截本次 speak，不让底层进入音频合成
            result = null
        }
        is SpeakAction.Override -> {
            args?.let { values ->
                if (values.isNotEmpty()) {
                    values[0] = action.text
                }
            }
        }
        is SpeakAction.PassThrough -> Unit
    }
}

open class SpeechSynthesizerHookCallback(
    private val handler: VoiceAssistSpeechHandler = VoiceAssistSpeechHandler()
) : XC_MethodHook() {

    override fun beforeHookedMethod(param: MethodHookParam) {
        val text = param.args?.getOrNull(0) as? String
        XposedBridge.log("[HyperBrief-Hook] SpeechSynthesizer.speak: length=${text?.length}")
        param.applyAction(handler)
    }
}

open class TtsManagerHookCallback(
    private val handler: VoiceAssistSpeechHandler = VoiceAssistSpeechHandler()
) : XC_MethodHook() {

    override fun beforeHookedMethod(param: MethodHookParam) {
        val text = param.args?.getOrNull(0) as? String
        XposedBridge.log("[HyperBrief-Hook] TtsManager.speak: length=${text?.length}")
        param.applyAction(handler)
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
            XposedHelpers.findAndHookMethod(
                "com.xiaomi.ai.api.SpeechSynthesizer",
                classLoader,
                "speak",
                String::class.java,
                SpeechSynthesizerHookCallback(handler)
            )
        } catch (t: Throwable) {
            XposedBridge.log("[HyperBrief-Hook] SpeechSynthesizer hook failed: ${t.message}")
        }
    }

    private fun hookVoiceAssistFallback(classLoader: ClassLoader) {
        try {
            XposedHelpers.findAndHookMethod(
                "com.xiaomi.voiceassist.tts.TtsManager",
                classLoader,
                "speak",
                String::class.java,
                TtsManagerHookCallback(handler)
            )
        } catch (t: Throwable) {
            XposedBridge.log("[HyperBrief-Hook] TtsManager fallback hook failed: ${t.message}")
        }
    }
}
