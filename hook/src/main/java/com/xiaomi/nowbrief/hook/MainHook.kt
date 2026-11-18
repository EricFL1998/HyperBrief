package com.xiaomi.nowbrief.hook

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage

class MainHook(
    internal val systemUiHook: SystemUiHook,
    internal val voiceAssistHook: VoiceAssistHook,
) : IXposedHookLoadPackage {

    constructor() : this(SystemUiHook(), VoiceAssistHook())

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam?) {
        if (lpparam == null) return

        when (lpparam.packageName) {
            PACKAGE_SYSTEMUI -> {
                XposedBridge.log("[NowBrief-Hook] Loading hook for SystemUI: ${lpparam.processName}")
                try {
                    systemUiHook.hook(lpparam.classLoader)
                } catch (t: Throwable) {
                    XposedBridge.log("[NowBrief-Hook] Error in SystemUiHook: ${t.message}")
                }
            }
            PACKAGE_VOICEASSIST -> {
                XposedBridge.log("[NowBrief-Hook] Loading hook for VoiceAssist: ${lpparam.processName}")
                try {
                    voiceAssistHook.hook(lpparam.classLoader)
                } catch (t: Throwable) {
                    XposedBridge.log("[NowBrief-Hook] Error in VoiceAssistHook: ${t.message}")
                }
            }
        }
    }

    companion object {
        const val PACKAGE_SYSTEMUI = "com.android.systemui"
        const val PACKAGE_VOICEASSIST = "com.miui.voiceassist"
    }
}
