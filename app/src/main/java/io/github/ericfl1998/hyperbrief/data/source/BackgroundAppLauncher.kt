package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * 通过 root shell 在后台拉起目标 App：启动后尽快回到桌面，让 App 在后台继续初始化与同步；
 * 需要强停时再由调用方执行 am force-stop。若确定在用户前台则避免误杀。
 */
internal object BackgroundAppLauncher {
    private const val TAG = "HyperBrief-BgLaunch"

    fun rootAvailable(): Boolean =
        RootFileAccess.run("id", timeoutMs = 4_000L)?.toString(Charsets.UTF_8)?.contains("uid=0") == true

    fun launch(context: Context, packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        val component = launchIntent.component?.flattenToShortString()
        val command = if (component != null) {
            "/system/bin/am start --user 0 -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n ${quote(component)}"
        } else {
            "/system/bin/monkey -p ${quote(packageName)} -c android.intent.category.LAUNCHER 1"
        }
        if (RootFileAccess.run(command, timeoutMs = 8_000L) != null) return true
        return runCatching {
            context.startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.onFailure { Log.w(TAG, "Fallback launch failed for $packageName: ${it.message}") }.getOrDefault(false)
    }

    /** 如果目标 App 抢到了前台，立即 HOME 让它回到后台。 */
    fun minimizeIfForeground(packageName: String): Boolean {
        if (currentFocusPackage() != packageName) return false
        return RootFileAccess.run("/system/bin/input keyevent KEYCODE_HOME", timeoutMs = 3_000L) != null
    }

    fun forceStop(packageName: String) {
        RootFileAccess.run("/system/bin/am force-stop ${quote(packageName)}", timeoutMs = 5_000L)
    }

    fun currentFocusPackage(): String? {
        val dump = RootFileAccess.run(
            "/system/bin/dumpsys window windows",
            timeoutMs = 3_500L,
            maxBytes = 2 * 1024 * 1024
        )?.toString(Charsets.UTF_8) ?: return null
        val match = Regex("""mCurrentFocus=Window\{[^}]*?\s([A-Za-z0-9_.]+)/""").find(dump)
        return match?.groupValues?.getOrNull(1)
    }

    private fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
