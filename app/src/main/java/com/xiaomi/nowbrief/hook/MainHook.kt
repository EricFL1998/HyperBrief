package com.xiaomi.nowbrief.hook

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage

class MainHook(
    internal val systemUiHook: SystemUiHook,
    internal val voiceAssistHook: VoiceAssistHook,
    internal val deskClockHook: DeskClockHook,
    internal val hyperMindHook: HyperMindHook,
    internal val amapHook: AmapCommuteHook
) : IXposedHookLoadPackage {

    constructor() : this(SystemUiHook(), VoiceAssistHook(), DeskClockHook(), HyperMindHook(), AmapCommuteHook())

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam?) {
        if (lpparam == null) return

        when (lpparam.packageName) {
            PACKAGE_SYSTEMUI -> runGuarded("SystemUiHook") {
                XposedBridge.log("[NowBrief-Hook] Loading hook for SystemUI: ${lpparam.processName}")
                systemUiHook.hook(lpparam.classLoader)
            }
            PACKAGE_VOICEASSIST -> runGuarded("VoiceAssistHook") {
                XposedBridge.log("[NowBrief-Hook] Loading hook for VoiceAssist: ${lpparam.processName}")
                voiceAssistHook.hook(lpparam.classLoader)
            }
            PACKAGE_DESKCLOCK -> runGuarded("DeskClockHook") {
                XposedBridge.log("[NowBrief-Hook] Loading hook for DeskClock: ${lpparam.processName}")
                deskClockHook.hook(lpparam.classLoader)
            }
            PACKAGE_AICR -> runGuarded("HyperMindHook") {
                XposedBridge.log("[NowBrief-Hook] Loading hook for HyperMind: ${lpparam.processName}")
                hyperMindHook.hook(lpparam.classLoader)
            }
            PACKAGE_AMAP -> runGuarded("AmapCommuteHook") {
                XposedBridge.log("[NowBrief-Hook] Loading hook for Amap commute: ${lpparam.processName}")
                amapHook.hook(lpparam.classLoader)
            }
        }
    }

    private inline fun runGuarded(name: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            XposedBridge.log("[NowBrief-Hook] Error in $name: ${t.message}")
        }
    }

    companion object {
        const val PACKAGE_SYSTEMUI = "com.android.systemui"
        const val PACKAGE_VOICEASSIST = "com.miui.voiceassist"
        const val PACKAGE_DESKCLOCK = "com.android.deskclock"
        const val PACKAGE_AICR = "com.xiaomi.aicr"
        const val PACKAGE_AMAP = "com.autonavi.minimap"
    }
}
