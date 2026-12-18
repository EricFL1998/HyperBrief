package io.github.ericfl1998.hyperbrief.data.source

import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * 请求运行在高德进程里的 Hook 用高德自己的后台接口计算“家 → 目的地”的实时路线。
 * 广播唤醒高德的桌面组件进程，Hook 在 onReceive 中接管并回传结果。
 */
internal class CommuteRouteRequester(context: Context) {
    private val appContext = context.applicationContext ?: context
    private val prefs = appContext.getSharedPreferences(REQUESTS_PREFS_NAME, Context.MODE_PRIVATE)

    fun request(
        routeKey: String,
        destination: String,
        kind: String,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        if (routeKey.isBlank() || destination.isBlank()) return false
        val last = prefs.getLong("last_$routeKey", 0L)
        if (last > 0L && now - last in 0 until REQUEST_INTERVAL_MS) return false
        val intent = Intent(AmapRouteContract.ACTION_QUERY_ROUTE).apply {
            component = ComponentName(AmapRouteContract.PACKAGE, AmapRouteContract.WAKEUP_RECEIVER)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            putExtra(AmapRouteContract.EXTRA_ROUTE_KEY, routeKey)
            putExtra(AmapRouteContract.EXTRA_DESTINATION, destination)
            putExtra(AmapRouteContract.EXTRA_KIND, kind)
        }
        return try {
            appContext.sendBroadcast(intent)
            prefs.edit().putLong("last_$routeKey", now).apply()
            true
        } catch (_: Throwable) {
            false
        }
    }

    companion object {
        private const val REQUESTS_PREFS_NAME = "hyperbrief_route_requests"
        private const val REQUEST_INTERVAL_MS = 10 * 60_000L
    }
}
