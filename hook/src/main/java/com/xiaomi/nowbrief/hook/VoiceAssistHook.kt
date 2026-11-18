package com.xiaomi.nowbrief.hook

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

open class VoiceAssistHook {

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
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val text = param.args?.getOrNull(0) as? String
                        XposedBridge.log("[NowBrief-Hook] SpeechSynthesizer.speak: length=${text?.length}")
                    }
                }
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
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val text = param.args?.getOrNull(0) as? String
                        XposedBridge.log("[NowBrief-Hook] TtsManager.speak: length=${text?.length}")
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("[NowBrief-Hook] TtsManager fallback hook failed: ${t.message}")
        }
    }
}
