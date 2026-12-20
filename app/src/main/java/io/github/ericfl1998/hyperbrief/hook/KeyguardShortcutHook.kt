package io.github.ericfl1998.hyperbrief.hook

import android.content.Context

/**
 * HyperOS 锁屏快捷方式（com.miui.aod）只展示白名单内的条目。
 * 应用侧的 miui_keyguard_shortcuts 元数据让系统能解析到条目，
 * 这里把 HyperBrief 自己的 uniqueTag 注入白名单，让设置列表能选到它。
 */
object KeyguardShortcutHook {
    private const val TARGET_PACKAGE = "io.github.ericfl1998.hyperbrief"
    private const val TARGET_TAG = "HYPERBRIEF_BRIEFING"
    private const val UNIQUE_TAG = "$TARGET_PACKAGE-$TARGET_TAG"

    fun hook(classLoader: ClassLoader) {
        hookWhiteListLoader(classLoader)
        hookWhiteListGetter(classLoader)
    }

    private fun hookWhiteListLoader(classLoader: ClassLoader) {
        val hooked = Lx.hookMethod(
            "com.miui.keyguard.shortcuts.utils.DataUtils",
            classLoader,
            "loadWhiteItems",
            arrayOf(Context::class.java)
        ) { chain ->
            inject(chain.proceed())
        } != null
        if (hooked) {
            Lx.log("[HyperBrief-Hook] Hooked AOD loadWhiteItems")
        } else {
            Lx.log("[HyperBrief-Hook] AOD loadWhiteItems hook failed")
        }
    }

    private fun hookWhiteListGetter(classLoader: ClassLoader) {
        val hooked = Lx.hookMethod(
            "com.miui.keyguard.shortcuts.manager.ShortcutWhiteListManager",
            classLoader,
            "getWhiteList"
        ) { chain ->
            inject(chain.proceed())
        } != null
        if (hooked) {
            Lx.log("[HyperBrief-Hook] Hooked AOD getWhiteList")
        } else {
            Lx.log("[HyperBrief-Hook] AOD getWhiteList hook failed")
        }
    }

    private fun inject(result: Any?): Any? {
        val list = result as? List<*> ?: return result
        if (UNIQUE_TAG in list) return result
        Lx.log("[HyperBrief-Hook] Injecting $UNIQUE_TAG into AOD shortcut whitelist")
        return ArrayList<Any?>(list.size + 1).apply {
            addAll(list)
            add(UNIQUE_TAG)
        }
    }
}
