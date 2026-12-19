package io.github.ericfl1998.hyperbrief.ui

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import io.github.ericfl1998.hyperbrief.data.source.CarProvider
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import io.github.ericfl1998.hyperbrief.data.source.MusicProvider

enum class HealthPage {
    ACTIVITY,
    SLEEP
}

/**
 * 简报卡片点击后跳转到对应 App 的具体功能页。
 * 优先使用各 App 暴露的深链或页面 Activity，失败时回退到该 App 的启动页。
 */
object AppNavigator {
    private const val XIAOMI_HEALTH_PACKAGE = "com.mi.health"
    private const val SAMSUNG_HEALTH_PACKAGE = "com.sec.android.app.shealth"
    private const val AMAP_PACKAGE = "com.autonavi.minimap"
    private const val PERSONAL_ASSISTANT_PACKAGE = "com.miui.personalassistant"
    private const val MIJIA_PACKAGE = "com.xiaomi.smarthome"
    private const val WEATHER_PACKAGE = "com.miui.weather2"
    private val WEATHER_PACKAGES = listOf(WEATHER_PACKAGE, "com.miui.weather")
    private val CALENDAR_PACKAGES = listOf("com.android.calendar", "com.miui.calendar", "com.xiaomi.calendar")

    fun openHealth(context: Context, provider: HealthProvider, page: HealthPage): Boolean =
        when (provider) {
            HealthProvider.XIAOMI -> openXiaomiHealth(context, page)
            HealthProvider.SAMSUNG -> openSamsungHealth(context, page)
            HealthProvider.OPPO, HealthProvider.VIVO -> launchPackages(context, provider.packages)
        }

    private fun openXiaomiHealth(context: Context, page: HealthPage): Boolean {
        val action = when (page) {
            HealthPage.SLEEP -> "sleep_home"
            HealthPage.ACTIVITY -> "rainbow"
        }
        val deepLink = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("mi.fitness://localhost/d?action=$action")
        ).setPackage(XIAOMI_HEALTH_PACKAGE)
        if (launch(context, deepLink)) return true
        val router = Intent("com.mi.health.action.ROUTER")
            .setPackage(XIAOMI_HEALTH_PACKAGE)
            .putExtra("action", action)
        if (launch(context, router)) return true
        return openPackage(context, XIAOMI_HEALTH_PACKAGE)
    }

    private fun openSamsungHealth(context: Context, page: HealthPage): Boolean {
        val candidates = when (page) {
            HealthPage.SLEEP -> listOf(
                "com.samsung.android.app.shealth.tracker.sleep.main.SleepMainActivity",
                "com.samsung.android.app.shealth.home.HomeMainActivity"
            )
            HealthPage.ACTIVITY -> listOf(
                "com.samsung.android.app.shealth.tracker.sport.recentworkout.view.TrackerSportRecentWorkoutActivity",
                "com.samsung.android.app.shealth.tracker.sport.TrackerSportCardMainActivity",
                "com.samsung.android.app.shealth.tracker.pedometer.activity.TrackerPedometerMainActivity",
                "com.samsung.android.app.shealth.home.HomeMainActivity"
            )
        }
        for (className in candidates) {
            val intent = Intent().setComponent(ComponentName(SAMSUNG_HEALTH_PACKAGE, className))
            if (launch(context, intent)) return true
        }
        return openPackage(context, SAMSUNG_HEALTH_PACKAGE)
    }

    fun openWeather(context: Context, city: String? = null): Boolean {
        val deepLink = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("weather://weather2.miui.com/main")
        ).setPackage(WEATHER_PACKAGE)
        if (launch(context, deepLink)) return true
        val widgetDetail = Intent("com.miui.weather.widget_weather_detail").setPackage(WEATHER_PACKAGE)
        if (launch(context, widgetDetail)) return true
        if (launchPackages(context, WEATHER_PACKAGES)) return true
        val query = city?.trim().orEmpty()
        val url = if (query.isNotEmpty()) {
            "https://weather.mi.com/?city=${Uri.encode(query)}"
        } else {
            "https://weather.mi.com/"
        }
        return launch(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    fun openCalendar(context: Context, time: Long = 0L, eventId: Long? = null): Boolean {
        if (eventId != null && eventId > 0L) {
            val eventUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
            val eventIntent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(eventUri, "vnd.android.cursor.item/event")
            if (launch(context, Intent(eventIntent).setPackage("com.android.calendar"))) return true
            if (launch(context, eventIntent)) return true
        }
        val millis = if (time > 0L) time else System.currentTimeMillis()
        val calendarUri = Uri.parse("content://com.android.calendar/time/$millis")
        if (launch(context, Intent(Intent.ACTION_VIEW, calendarUri).setPackage("com.android.calendar"))) return true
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

    fun openMijia(context: Context): Boolean {
        val deepLink = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("mihome://home.mi.com/main")
        ).setPackage(MIJIA_PACKAGE)
        if (launch(context, deepLink)) return true
        return openPackage(context, MIJIA_PACKAGE)
    }

    fun openCar(context: Context, provider: CarProvider = CarProvider.XIAOMI): Boolean =
        launchPackages(context, provider.packages)

    fun openCarClimate(context: Context, provider: CarProvider = CarProvider.XIAOMI): Boolean {
        if (provider == CarProvider.XIAOMI) {
            val deepLink = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("micar://mi.car.deepLink/car/control/hvac")
            ).setPackage(CarProvider.XIAOMI.packages.first())
            if (launch(context, deepLink)) return true
        }
        return openCar(context, provider)
    }

    fun openMusic(context: Context, provider: MusicProvider): Boolean =
        launchPackages(context, provider.packages)

    fun openPersonalAssistant(context: Context): Boolean =
        openPackage(context, PERSONAL_ASSISTANT_PACKAGE) ||
            openPackage(context, "com.miui.voiceassist")

    fun openTravel(context: Context): Boolean {
        val travelList = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("pa://travel/list")
        ).setPackage(PERSONAL_ASSISTANT_PACKAGE)
        if (launch(context, travelList)) return true
        val assistant = Intent().setComponent(
            ComponentName(
                PERSONAL_ASSISTANT_PACKAGE,
                "com.miui.personalassistant.service.travel.page.TravelAssistantActivity"
            )
        )
        if (launch(context, assistant)) return true
        return openPersonalAssistant(context)
    }

    fun openExpress(context: Context): Boolean {
        val express = Intent("com.miui.personalassistant.service.express").setPackage(PERSONAL_ASSISTANT_PACKAGE)
        if (launch(context, express)) return true
        val expressUri = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("express://com.miui.personalassistant/setting")
        ).setPackage(PERSONAL_ASSISTANT_PACKAGE)
        if (launch(context, expressUri)) return true
        return openPersonalAssistant(context)
    }

    fun openWeb(context: Context, url: String): Boolean {
        if (url.isBlank()) return false
        return launch(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    internal fun parseMeetingEventId(cardId: String): Long? =
        Regex("^meeting_(\\d+)_\\d+$").find(cardId)?.groupValues?.getOrNull(1)?.toLongOrNull()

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
