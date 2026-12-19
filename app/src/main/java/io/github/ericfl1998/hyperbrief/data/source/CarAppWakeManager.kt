package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 定时唤醒已启用的汽车 App，让其在后台完成一次车辆状态同步，随后强制停止。
 *
 * 仅通过 root shell 执行 am start / input keyevent HOME / am force-stop，
 * 不向汽车 App 注入任何 Hook。若目标 App 已在用户前台，则跳过本次唤醒和强杀。
 */
internal class CarAppWakeManager(context: Context) {

    private val appContext = context.applicationContext ?: context

    suspend fun wakeAllAndKill(now: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val prefs = BriefingPreferences(appContext)
        if (!prefs.carAutoWakeEnabled) return@withContext 0
        val providers = prefs.carProviders.filter { provider ->
            ServiceProviderDetector.isInstalled(appContext, provider.packages)
        }
        if (providers.isEmpty()) return@withContext 0
        if (!rootAvailable()) {
            Log.w(TAG, "Root unavailable; skip waking car apps")
            return@withContext 0
        }
        var woken = 0
        for (provider in providers) {
            val packageName = ServiceProviderDetector.installedPackage(appContext, provider.packages) ?: continue
            if (currentFocusPackage() == packageName) {
                Log.i(TAG, "Skip ${provider.displayName}: already in foreground")
                continue
            }
            val started = launchApp(packageName)
            if (!started) {
                Log.w(TAG, "Unable to launch ${provider.displayName} ($packageName)")
                continue
            }
            woken++
            // 等应用完成启动与首屏数据同步，期间不要打扰用户。
            delay(1_500L)
            if (currentFocusPackage() == packageName) {
                goHome()
            }
            delay((SYNC_WAIT_MS - 1_500L).coerceAtLeast(0L))
            if (currentFocusPackage() == packageName) {
                // 用户在这期间主动打开了汽车 App，不强制杀掉。
                Log.i(TAG, "Keep ${provider.displayName}: user opened it")
                continue
            }
            forceStop(packageName)
            delay(600L)
        }
        if (woken > 0) delay(1_000L)
        woken
    }

    private fun rootAvailable(): Boolean {
        val output = RootFileAccess.run("id", timeoutMs = 4_000L)?.toString(Charsets.UTF_8).orEmpty()
        val ok = output.contains("uid=0")
        if (ok) BriefingPreferences(appContext).rootGranted = true
        return ok
    }

    private fun launchApp(packageName: String): Boolean {
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(packageName)
        val component = launchIntent?.component?.flattenToShortString()
        val command = if (component != null) {
            "/system/bin/am start --user 0 -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n ${quote(component)}"
        } else {
            "/system/bin/monkey -p ${quote(packageName)} -c android.intent.category.LAUNCHER 1"
        }
        return RootFileAccess.run(command, timeoutMs = 8_000L) != null
    }

    private fun forceStop(packageName: String) {
        RootFileAccess.run("/system/bin/am force-stop ${quote(packageName)}", timeoutMs = 5_000L)
    }

    private fun goHome() {
        RootFileAccess.run("/system/bin/input keyevent KEYCODE_HOME", timeoutMs = 3_000L)
    }

    private fun currentFocusPackage(): String? {
        val dump = RootFileAccess.run(
            "/system/bin/dumpsys window windows",
            timeoutMs = 3_500L,
            maxBytes = 2 * 1024 * 1024
        )?.toString(Charsets.UTF_8) ?: return null
        val match = Regex("""mCurrentFocus=Window\{[^}]*?\s([A-Za-z0-9_.]+)/""").find(dump)
        return match?.groupValues?.getOrNull(1)
    }

    private fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    companion object {
        private const val TAG = "HyperBrief-CarWake"
        const val SYNC_WAIT_MS = 12_000L
    }
}
