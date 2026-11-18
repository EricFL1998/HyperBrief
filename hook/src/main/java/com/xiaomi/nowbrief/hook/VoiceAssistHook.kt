package com.xiaomi.nowbrief.hook

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

sealed interface SpeakAction {
    object Mute : SpeakAction
    data class Override(val text: String) : SpeakAction
    object PassThrough : SpeakAction
}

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

class VoiceAssistSpeechHandler(
    private val config: VoiceAssistHookConfig = VoiceAssistHookConfig
) {
    fun processSpeak(text: String?): SpeakAction {
        if (config.isMuted) return SpeakAction.Mute
        config.speechOverride?.let { return SpeakAction.Override(it) }
        val intercepted = text?.let { config.speechInterceptor?.invoke(it) }
        if (intercepted != null) return SpeakAction.Override(intercepted)
        return SpeakAction.PassThrough
    }
}

open class SpeechSynthesizerHookCallback(
    private val handler: VoiceAssistSpeechHandler = VoiceAssistSpeechHandler()
) : XC_MethodHook() {

    override fun beforeHookedMethod(param: MethodHookParam) {
        val text = param.args?.getOrNull(0) as? String
        XposedBridge.log("[NowBrief-Hook] SpeechSynthesizer.speak: length=${text?.length}")

        when (val action = handler.processSpeak(text)) {
            is SpeakAction.Mute -> {
                param.result = null
            }
            is SpeakAction.Override -> {
                param.args?.let { args ->
                    if (args.isNotEmpty()) {
                        args[0] = action.text
                    }
                }
            }
            is SpeakAction.PassThrough -> {
                // Keep original
            }
        }
    }
}

open class TtsManagerHookCallback(
    private val handler: VoiceAssistSpeechHandler = VoiceAssistSpeechHandler()
) : XC_MethodHook() {

    override fun beforeHookedMethod(param: MethodHookParam) {
        val text = param.args?.getOrNull(0) as? String
        XposedBridge.log("[NowBrief-Hook] TtsManager.speak: length=${text?.length}")

        when (val action = handler.processSpeak(text)) {
            is SpeakAction.Mute -> {
                param.result = null
            }
            is SpeakAction.Override -> {
                param.args?.let { args ->
                    if (args.isNotEmpty()) {
                        args[0] = action.text
                    }
                }
            }
            is SpeakAction.PassThrough -> {
                // Keep original
            }
        }
    }
}

open class VoiceAssistHook(
    private val handler: VoiceAssistSpeechHandler = VoiceAssistSpeechHandler()
) {

    open fun hook(classLoader: ClassLoader) {
        hookSpeechSynthesizer(classLoader)
        hookVoiceAssistFallback(classLoader)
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
            XposedBridge.log("[NowBrief-Hook] SpeechSynthesizer hook failed: ${t.message}")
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
            XposedBridge.log("[NowBrief-Hook] TtsManager fallback hook failed: ${t.message}")
        }
    }
}
