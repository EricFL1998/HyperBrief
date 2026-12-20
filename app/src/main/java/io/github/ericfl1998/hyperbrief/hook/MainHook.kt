package io.github.ericfl1998.hyperbrief.hook

import android.content.pm.ApplicationInfo
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider

class MainHook(
    internal val systemUiHook: SystemUiHook,
    internal val voiceAssistHook: VoiceAssistHook,
    internal val deskClockHook: DeskClockHook,
    internal val hyperMindHook: HyperMindHook,
    internal val amapHook: AmapCommuteHook,
    internal val healthWidgetHook: HealthWidgetHook,
    internal val localModelHook: LocalModelHook = LocalModelHook()
) {

    constructor() : this(
        SystemUiHook(),
        VoiceAssistHook(),
        DeskClockHook(),
        HyperMindHook(),
        AmapCommuteHook(),
        HealthWidgetHook(),
        LocalModelHook()
    )

    fun handleLoadPackage(lpparam: HookPackage?) {
        if (lpparam == null) return

        when (lpparam.packageName) {
            PACKAGE_SYSTEMUI -> runGuarded("SystemUiHook") {
                Lx.log("[HyperBrief-Hook] Loading hook for SystemUI: ${lpparam.processName}")
                systemUiHook.hook(lpparam.classLoader)
            }
            PACKAGE_VOICEASSIST -> runGuarded("VoiceAssistHook") {
                Lx.log("[HyperBrief-Hook] Loading hook for VoiceAssist: ${lpparam.processName}")
                voiceAssistHook.hook(lpparam.classLoader)
            }
            PACKAGE_DESKCLOCK -> runGuarded("DeskClockHook") {
                Lx.log("[HyperBrief-Hook] Loading hook for DeskClock: ${lpparam.processName}")
                deskClockHook.hook(lpparam.classLoader)
            }
            PACKAGE_AICR -> runGuarded("HyperMindHook") {
                Lx.log("[HyperBrief-Hook] Loading hook for HyperMind: ${lpparam.processName}")
                hyperMindHook.hook(lpparam.classLoader)
            }
            "com.miui.aod" -> runGuarded("KeyguardShortcutHook") {
                Lx.log("[HyperBrief-Hook] Loading hook for AOD shortcuts: ${lpparam.processName}")
                KeyguardShortcutHook.hook(lpparam.classLoader)
            }
            PACKAGE_AI_SERVICE -> runGuarded("LocalModelHook") {
                Lx.log("[HyperBrief-Hook] Loading hook for AIService local model: ${lpparam.processName}")
                localModelHook.hook(lpparam.classLoader)
            }
            "com.miui.personalassistant" -> runGuarded("PersonalAssistantHooks") {
                TravelDataHook.hook(lpparam.classLoader)
                ExpressDataHook.hook(lpparam.classLoader)
            }
            "com.xiaomi.smarthome" -> runGuarded("MijiaDeviceHook") { MijiaDeviceHook.hook(lpparam.classLoader) }
            PACKAGE_BMW_CN, PACKAGE_BMW_ROW -> runGuarded("BmwCarDataHook") {
                if (lpparam.processName == lpparam.packageName) {
                    Lx.log("[HyperBrief-Hook] Loading hook for My BMW: ${lpparam.processName}")
                    BmwCarDataHook.hook(lpparam.classLoader)
                }
            }
            PACKAGE_AMAP -> runGuarded("AmapCommuteHook") {
                Lx.log("[HyperBrief-Hook] Loading hook for Amap commute: ${lpparam.processName}")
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
            PACKAGE_SODA_MUSIC -> runGuarded("SodaMusicRecommendationHook") {
                if (lpparam.processName == lpparam.packageName) {
                    Lx.log("[HyperBrief-Hook] Loading hook for Soda Music: ${lpparam.processName}")
                    SodaMusicRecommendationHook().hook(lpparam.classLoader)
                }
            }
            PACKAGE_HEALTH -> runGuarded("HealthWidgetHook") {
                Lx.log("[HyperBrief-Hook] Loading hook for Health widget: ${lpparam.processName}")
                healthWidgetHook.hook(lpparam.classLoader)
            }
            PACKAGE_SAMSUNG_HEALTH -> runGuarded("HealthWidgetHook") {
                Lx.log("[HyperBrief-Hook] Loading hook for Samsung Health widget: ${lpparam.processName}")
                healthWidgetHook.hook(lpparam.classLoader, HealthProvider.SAMSUNG.key)
            }
            PACKAGE_OPPO_HEALTH, PACKAGE_OPPO_HEALTH_HEYTAP, PACKAGE_OPPO_HEALTH_OPLUS -> runGuarded("HealthWidgetHook") {
                Lx.log("[HyperBrief-Hook] Loading hook for OPPO Health widget: ${lpparam.processName}")
                healthWidgetHook.hook(lpparam.classLoader, HealthProvider.OPPO.key)
            }
            PACKAGE_VIVO_HEALTH -> runGuarded("HealthWidgetHook") {
                Lx.log("[HyperBrief-Hook] Loading hook for vivo Health widget: ${lpparam.processName}")
                healthWidgetHook.hook(lpparam.classLoader, HealthProvider.VIVO.key)
            }
        }
    }

    private inline fun runGuarded(name: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] Error in $name: ${t.message}")
        }
    }

    data class HookPackage(
        val packageName: String,
        val processName: String,
        val classLoader: ClassLoader,
        val appInfo: ApplicationInfo? = null
    )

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
        const val PACKAGE_OPPO_HEALTH_HEYTAP = "com.heytap.health"
        const val PACKAGE_OPPO_HEALTH_OPLUS = "com.oplus.health"
        const val PACKAGE_VIVO_HEALTH = "com.vivo.health"
        const val PACKAGE_QQ_MUSIC = "com.tencent.qqmusic"
        const val PACKAGE_SODA_MUSIC = "com.luna.music"
        const val PACKAGE_BMW_CN = "de.bmw.connected.mobile20.cn"
        const val PACKAGE_BMW_ROW = "de.bmw.connected.mobile20.row"
    }
}
