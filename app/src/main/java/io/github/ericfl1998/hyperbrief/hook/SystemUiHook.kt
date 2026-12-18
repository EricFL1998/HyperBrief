package io.github.ericfl1998.hyperbrief.hook

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.reflect.Member

class FocusNotificationHandler(
    private val targetPackage: String = SystemUiHook.TARGET_PACKAGE
) {
    fun isWhitelisted(packageName: String?): Boolean {
        return targetPackage == packageName
    }
}

/**
 * 只有在被 hook 的方法确实返回 boolean / Boolean 时才允许短路，
 * 否则会把 Object/void 方法的结果改成 Boolean，导致 SystemUI ClassCastException。
 */
internal object FocusNotificationShortCircuit {

    fun shouldShortCircuitHandler(handler: FocusNotificationHandler, method: Member?, args: Array<Any?>?): Boolean {
        val javaMethod = method as? java.lang.reflect.Method ?: return false
        val returnType = javaMethod.returnType
        val isBoolean = returnType == Boolean::class.javaPrimitiveType || returnType == java.lang.Boolean::class.java
        if (!isBoolean) return false
        val packageName = args?.getOrNull(0) as? String ?: return false
        return handler.isWhitelisted(packageName)
    }
}

open class FocusNotificationHookCallback(
    private val handler: FocusNotificationHandler = FocusNotificationHandler()
) : XC_MethodHook() {

    override fun beforeHookedMethod(param: MethodHookParam) {
        if (FocusNotificationShortCircuit.shouldShortCircuitHandler(handler, param.method, param.args)) {
            param.result = true
        }
    }
}

open class SystemUiHook(
    private val handler: FocusNotificationHandler = FocusNotificationHandler()
) {

    companion object {
        const val TARGET_PACKAGE = "io.github.ericfl1998.hyperbrief"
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
            XposedBridge.log("[HyperBrief-Hook] FocusNotificationController hook failed: ${t.message}")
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
            XposedBridge.log("[HyperBrief-Hook] FocusNotificationManager fallback hook failed: ${t.message}")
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
            XposedBridge.log("[HyperBrief-Hook] NotificationEntryManager fallback hook failed: ${t.message}")
        }
    }
}
