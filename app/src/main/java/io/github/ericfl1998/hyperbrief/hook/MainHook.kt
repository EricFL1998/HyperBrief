package io.github.ericfl1998.hyperbrief.hook

import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage

class MainHook(
    internal val systemUiHook: SystemUiHook,
    internal val voiceAssistHook: VoiceAssistHook,
    internal val deskClockHook: DeskClockHook,
    internal val hyperMindHook: HyperMindHook,
    internal val amapHook: AmapCommuteHook,
    internal val healthWidgetHook: HealthWidgetHook,
    internal val weatherDataHook: WeatherDataHook,
    internal val localModelHook: LocalModelHook = LocalModelHook()
) : IXposedHookLoadPackage {

    constructor() : this(
        SystemUiHook(),
        VoiceAssistHook(),
        DeskClockHook(),
        HyperMindHook(),
        AmapCommuteHook(),
        HealthWidgetHook(),
        WeatherDataHook(),
        LocalModelHook()
    )

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam?) {
        if (lpparam == null) return

        when (lpparam.packageName) {
            PACKAGE_SYSTEMUI -> runGuarded("SystemUiHook") {
                XposedBridge.log("[HyperBrief-Hook] Loading hook for SystemUI: ${lpparam.processName}")
                systemUiHook.hook(lpparam.classLoader)
            }
            PACKAGE_VOICEASSIST -> runGuarded("VoiceAssistHook") {
                XposedBridge.log("[HyperBrief-Hook] Loading hook for VoiceAssist: ${lpparam.processName}")
                voiceAssistHook.hook(lpparam.classLoader)
            }
            PACKAGE_DESKCLOCK -> runGuarded("DeskClockHook") {
                XposedBridge.log("[HyperBrief-Hook] Loading hook for DeskClock: ${lpparam.processName}")
                deskClockHook.hook(lpparam.classLoader)
            }
            PACKAGE_AICR -> runGuarded("HyperMindHook") {
                XposedBridge.log("[HyperBrief-Hook] Loading hook for HyperMind: ${lpparam.processName}")
                hyperMindHook.hook(lpparam.classLoader)
            }
            PACKAGE_AI_SERVICE -> runGuarded("LocalModelHook") {
                XposedBridge.log("[HyperBrief-Hook] Loading hook for AIService local model: ${lpparam.processName}")
                localModelHook.hook(lpparam.classLoader)
            }
            "com.miui.personalassistant" -> runGuarded("TravelDataHook") { TravelDataHook.hook(lpparam.classLoader) }
            "com.xiaomi.smarthome" -> runGuarded("MijiaDeviceHook") { MijiaDeviceHook.hook(lpparam.classLoader) }
            PACKAGE_AMAP -> runGuarded("AmapCommuteHook") {
                XposedBridge.log("[HyperBrief-Hook] Loading hook for Amap commute: ${lpparam.processName}")
                amapHook.hook(lpparam.classLoader)
            }
            PACKAGE_QQ_MUSIC -> runGuarded("QQMusicRecommendationHook") {
                if (lpparam.processName == PACKAGE_QQ_MUSIC) QQMusicRecommendationHook().hook(lpparam.classLoader)
            }
            "com.netease.cloudmusic" -> runGuarded("NeteaseMusicRecommendationHook") {
                if (lpparam.processName == lpparam.packageName) VendorMusicRecommendationHook().hookNetease(lpparam.classLoader)
            }
            "com.kugou.android" -> runGuarded("KugouMusicRecommendationHook") {
                if (lpparam.processName == lpparam.packageName) VendorMusicRecommendationHook().hookKugou(lpparam.classLoader)
            }
            PACKAGE_WEATHER -> runGuarded("WeatherDataHook") {
                XposedBridge.log("[HyperBrief-Hook] Loading hook for Weather: ${lpparam.processName}")
                weatherDataHook.hook(lpparam.classLoader)
            }
            PACKAGE_HEALTH -> runGuarded("HealthWidgetHook") {
                XposedBridge.log("[HyperBrief-Hook] Loading hook for Health widget: ${lpparam.processName}")
                healthWidgetHook.hook(lpparam.classLoader)
            }
            PACKAGE_SAMSUNG_HEALTH -> runGuarded("HealthWidgetHook") {
                XposedBridge.log("[HyperBrief-Hook] Loading hook for Samsung Health widget: ${lpparam.processName}")
                healthWidgetHook.hook(lpparam.classLoader, HealthProvider.SAMSUNG.key)
            }
            PACKAGE_OPPO_HEALTH -> runGuarded("HealthWidgetHook") {
                XposedBridge.log("[HyperBrief-Hook] Loading hook for OPPO Health widget: ${lpparam.processName}")
                healthWidgetHook.hook(lpparam.classLoader, HealthProvider.OPPO.key)
            }
            PACKAGE_VIVO_HEALTH -> runGuarded("HealthWidgetHook") {
                XposedBridge.log("[HyperBrief-Hook] Loading hook for vivo Health widget: ${lpparam.processName}")
                healthWidgetHook.hook(lpparam.classLoader, HealthProvider.VIVO.key)
            }
        }
    }

    private inline fun runGuarded(name: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            XposedBridge.log("[HyperBrief-Hook] Error in $name: ${t.message}")
        }
    }

    companion object {
        const val PACKAGE_SYSTEMUI = "com.android.systemui"
        const val PACKAGE_VOICEASSIST = "com.miui.voiceassist"
        const val PACKAGE_DESKCLOCK = "com.android.deskclock"
        const val PACKAGE_AICR = "com.xiaomi.aicr"
        const val PACKAGE_AI_SERVICE = "com.xiaomi.aiservice"
        const val PACKAGE_AMAP = "com.autonavi.minimap"
        const val PACKAGE_HEALTH = "com.mi.health"
        const val PACKAGE_SAMSUNG_HEALTH = "com.sec.android.app.shealth"
        const val PACKAGE_OPPO_HEALTH = "com.coloros.health"
        const val PACKAGE_VIVO_HEALTH = "com.vivo.health"
        const val PACKAGE_WEATHER = "com.miui.weather2"
        const val PACKAGE_QQ_MUSIC = "com.tencent.qqmusic"
    }
}
