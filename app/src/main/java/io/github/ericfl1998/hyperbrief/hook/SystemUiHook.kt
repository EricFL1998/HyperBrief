package io.github.ericfl1998.hyperbrief.hook

import io.github.libxposed.api.XposedInterface.Chain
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
        val isBoolean = returnType == Boolean::class.javaPrimitiveType || returnType == Boolean::class.java
        if (!isBoolean) return false
        val packageName = args?.getOrNull(0) as? String ?: return false
        return handler.isWhitelisted(packageName)
    }

    fun shouldShortCircuit(handler: FocusNotificationHandler, chain: Chain): Boolean =
        shouldShortCircuitHandler(handler, chain.executable as? Member, chain.args.toTypedArray())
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
        runCatching { KeyguardAodHook.hook(classLoader) }
            .onFailure { Lx.log("[HyperBrief-Hook] KeyguardAodHook failed: ${it.message}") }
    }

    private fun hookWhitelist(className: String, classLoader: ClassLoader, label: String) {
        try {
            val clazz = Lx.requireClass(className, classLoader)
            Lx.hookMethod(
                className,
                classLoader,
                "isPackageWhitelisted",
                arrayOf(String::class.java)
            ) { chain ->
                if (FocusNotificationShortCircuit.shouldShortCircuit(handler, chain)) true else chain.proceed()
            } ?: throw NoSuchMethodException("$className#isPackageWhitelisted")
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] $label hook failed: ${t.message}")
        }
    }

    private fun hookFocusNotificationController(classLoader: ClassLoader) {
        hookWhitelist(
            "com.android.systemui.statusbar.notification.FocusNotificationController",
            classLoader,
            "FocusNotificationController"
        )
    }

    private fun hookFallbackManagers(classLoader: ClassLoader) {
        hookWhitelist(
            "com.android.systemui.statusbar.notification.FocusNotificationManager",
            classLoader,
            "FocusNotificationManager fallback"
        )
        hookWhitelist(
            "com.android.systemui.statusbar.notification.NotificationEntryManager",
            classLoader,
            "NotificationEntryManager fallback"
        )
    }
}
