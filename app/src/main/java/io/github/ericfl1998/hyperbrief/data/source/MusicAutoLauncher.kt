package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.content.Intent

/**
 * 当所选音乐 App 今天还没有回传推荐数据时，自动拉起对应 App 触发 hook 采集，
 * 避免简报音乐卡长期停留在“打开应用获取推荐”。
 */
internal class MusicAutoLauncher(context: Context) {
    private val appContext = context.applicationContext ?: context
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun launchIfNeeded(provider: MusicProvider, now: Long = System.currentTimeMillis()): Boolean {
        val key = KEY_LAST_LAUNCH_PREFIX + provider.key
        val last = prefs.getLong(key, 0L)
        if (last > 0L && now >= last && now - last < COOLDOWN_MS) return false
        val packageName = ServiceProviderDetector.installedPackage(appContext, provider.packages) ?: return false
        val intent = appContext.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        val launched = runCatching {
            appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (launched) prefs.edit().putLong(key, now).apply()
        return launched
    }

    companion object {
        const val PREFS_NAME = "hyperbrief_music_autolaunch"
        private const val KEY_LAST_LAUNCH_PREFIX = "last_launch_"
        const val COOLDOWN_MS = 30 * 60_000L
    }
}
