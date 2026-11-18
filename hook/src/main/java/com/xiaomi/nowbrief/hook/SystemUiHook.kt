package com.xiaomi.nowbrief.hook

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

open class SystemUiHook {

    open fun hook(classLoader: ClassLoader) {
        hookFocusNotificationController(classLoader)
        hookFallbackManagers(classLoader)
    }

    private fun hookFocusNotificationController(classLoader: ClassLoader) {
        try {
            XposedHelpers.findAndHookMethod(
                "com.android.systemui.statusbar.notification.FocusNotificationController",
                classLoader,
                "isPackageWhitelisted",
                String::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val packageName = param.args?.getOrNull(0) as? String
                        if (TARGET_PACKAGE == packageName) {
                            param.result = true
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("[NowBrief-Hook] FocusNotificationController hook failed: ${t.message}")
        }
    }

    private fun hookFallbackManagers(classLoader: ClassLoader) {
        // Fallback for HyperOS 1.0 / alternate builds
        try {
            XposedHelpers.findAndHookMethod(
                "com.android.systemui.statusbar.notification.FocusNotificationManager",
                classLoader,
                "isPackageWhitelisted",
                String::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val packageName = param.args?.getOrNull(0) as? String
                        if (TARGET_PACKAGE == packageName) {
                            param.result = true
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("[NowBrief-Hook] FocusNotificationManager fallback hook failed: ${t.message}")
        }

        try {
            XposedHelpers.findAndHookMethod(
                "com.android.systemui.statusbar.notification.NotificationEntryManager",
                classLoader,
                "isPackageWhitelisted",
                String::class.java,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val packageName = param.args?.getOrNull(0) as? String
                        if (TARGET_PACKAGE == packageName) {
                            param.result = true
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("[NowBrief-Hook] NotificationEntryManager fallback hook failed: ${t.message}")
        }
    }

    companion object {
        const val TARGET_PACKAGE = "com.xiaomi.nowbrief"
    }
}
