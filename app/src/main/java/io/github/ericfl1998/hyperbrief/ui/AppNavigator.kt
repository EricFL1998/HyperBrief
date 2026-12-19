package io.github.ericfl1998.hyperbrief.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import io.github.ericfl1998.hyperbrief.data.source.MusicProvider

/**
 * 简报卡片点击后跳转到对应 App 的页面。
 * 优先尝试各 App 的深链页面，失败时回退到该 App 的启动页。
 */
object AppNavigator {
    private const val AMAP_PACKAGE = "com.autonavi.minimap"
    private const val PERSONAL_ASSISTANT_PACKAGE = "com.miui.personalassistant"
    private const val MIJIA_PACKAGE = "com.xiaomi.smarthome"
    private val WEATHER_PACKAGES = listOf("com.miui.weather2", "com.miui.weather")
    private val CALENDAR_PACKAGES = listOf("com.android.calendar", "com.miui.calendar", "com.xiaomi.calendar")

    fun openHealth(context: Context, provider: HealthProvider): Boolean =
        launchPackages(context, provider.packages)

    fun openWeather(context: Context, city: String? = null): Boolean {
        if (launchPackages(context, WEATHER_PACKAGES)) return true
        val query = city?.trim().orEmpty()
        val url = if (query.isNotEmpty()) {
            "https://weather.mi.com/?city=${Uri.encode(query)}"
        } else {
            "https://weather.mi.com/"
        }
        return launch(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    fun openCalendar(context: Context, time: Long = 0L): Boolean {
        val millis = if (time > 0L) time else System.currentTimeMillis()
        val calendarUri = Uri.parse("content://com.android.calendar/time/$millis")
        if (launch(context, Intent(Intent.ACTION_VIEW, calendarUri))) return true
        return launchPackages(context, CALENDAR_PACKAGES)
    }

    fun openAmap(context: Context, destination: String? = null): Boolean {
        val target = destination?.trim().orEmpty()
        val uri = if (target.isNotEmpty()) {
            Uri.parse("androidamap://keywordNavi?sourceApplication=HyperBrief&keyword=${Uri.encode(target)}&style=2")
        } else {
            Uri.parse("androidamap://route/plan/?sourceApplication=HyperBrief&dev=0&t=0")
        }
        if (launch(context, Intent(Intent.ACTION_VIEW, uri).setPackage(AMAP_PACKAGE))) return true
        return openPackage(context, AMAP_PACKAGE)
    }

    fun openMijia(context: Context): Boolean = openPackage(context, MIJIA_PACKAGE)

    fun openMusic(context: Context, provider: MusicProvider): Boolean =
        launchPackages(context, provider.packages)

    fun openPersonalAssistant(context: Context): Boolean =
        openPackage(context, PERSONAL_ASSISTANT_PACKAGE) ||
            openPackage(context, "com.miui.voiceassist")

    fun openWeb(context: Context, url: String): Boolean {
        if (url.isBlank()) return false
        return launch(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun openPackage(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return launch(context, intent)
    }

    private fun launchPackages(context: Context, packages: List<String>): Boolean =
        packages.any { openPackage(context, it) }

    private fun launch(context: Context, intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
