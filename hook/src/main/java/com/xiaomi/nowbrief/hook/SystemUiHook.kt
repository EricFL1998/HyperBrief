package com.xiaomi.nowbrief.hook

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

class FocusNotificationHandler(
    private val targetPackage: String = SystemUiHook.TARGET_PACKAGE
) {
    fun isWhitelisted(packageName: String?): Boolean {
        return targetPackage == packageName
    }
}

open class FocusNotificationHookCallback(
    private val handler: FocusNotificationHandler = FocusNotificationHandler()
) : XC_MethodHook() {

    override fun beforeHookedMethod(param: MethodHookParam) {
        val packageName = param.args?.getOrNull(0) as? String
        if (handler.isWhitelisted(packageName)) {
            param.result = true
        }
    }
}

open class SystemUiHook(
    private val handler: FocusNotificationHandler = FocusNotificationHandler()
) {

    companion object {
        const val TARGET_PACKAGE = "com.xiaomi.nowbrief"
    }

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
                FocusNotificationHookCallback(handler)
            )
        } catch (t: Throwable) {
            XposedBridge.log("[NowBrief-Hook] FocusNotificationController hook failed: ${t.message}")
        }
    }

    private fun hookFallbackManagers(classLoader: ClassLoader) {
        try {
            XposedHelpers.findAndHookMethod(
                "com.android.systemui.statusbar.notification.FocusNotificationManager",
                classLoader,
                "isPackageWhitelisted",
                String::class.java,
                FocusNotificationHookCallback(handler)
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
                FocusNotificationHookCallback(handler)
            )
        } catch (t: Throwable) {
            XposedBridge.log("[NowBrief-Hook] NotificationEntryManager fallback hook failed: ${t.message}")
        }
    }
}
