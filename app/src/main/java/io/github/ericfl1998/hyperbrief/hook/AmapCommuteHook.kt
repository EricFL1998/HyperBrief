package io.github.ericfl1998.hyperbrief.hook

import android.app.Application
import android.app.Instrumentation
import android.content.Context
import android.os.Bundle
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import java.io.File
import java.util.concurrent.Executors

/**
 * 高德地图系统定制版（com.autonavi.minimap）通勤数据捕获。
 * 在组件刷新时读取参数与返回值中的通勤文本，送回本应用生成通勤卡片。
 */
internal object CommutePayload {

    private val KEYWORDS = listOf("分钟", "公里", "km", "拥堵", "缓行", "畅通")

    fun extract(raw: String?): String? {
        val text = raw?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (KEYWORDS.none { text.contains(it, ignoreCase = true) }) return null
        return text.take(300)
    }

    fun extractFromAny(value: Any?): String? = when (value) {
        is String -> extract(value)
        is Array<*> -> value.asSequence().mapNotNull { extractFromAny(it) }.firstOrNull()
        is Iterable<*> -> value.asSequence().mapNotNull { extractFromAny(it) }.firstOrNull()
        is CharSequence -> extract(value.toString())
        else -> null
    }
}

internal object CommuteBridge {

    @Volatile
    private var lastPayload: String? = null
    private val bridgeExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "HyperBrief-CommuteBridge").apply { isDaemon = true }
    }

    fun push(payload: String) {
        if (payload == lastPayload) return
        val context: Context = try {
            Lx.currentApplication()
        } catch (_: Throwable) {
            null
        } ?: return

        bridgeExecutor.execute {
            try {
                val result = context.contentResolver.call(
                    VoiceStateProvider.CONTENT_URI,
                    VoiceStateProvider.METHOD_COMMUTE,
                    payload,
                    Bundle().apply { putBoolean("from_hook", true) }
                )
                if (result?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true) lastPayload = payload
            } catch (t: Throwable) {
                Lx.log("[HyperBrief-Hook] Commute push failed: ${t.message}")
            }
        }
    }
}

open class AmapCommuteHook {

    companion object {
        const val WIDGET_PROVIDER = "com.autonavi.bundle.routecommute.desktopwidget.RouteCommuteWidgetProvider"
        val TARGET_METHODS = listOf("onReceive", "onUpdate", "updateWidget", "refreshWidget", "updateCommute")
    }

    private fun publishResponse(raw: String) {
        val data = io.github.ericfl1998.hyperbrief.data.source.CommuteSuggestionParser.parse(null, raw) ?: return
        if (data.durationMinutes > 0) CommuteBridge.push("预计 ${data.durationMinutes} 分钟 · ${data.routeName} · ${data.condition} · ${data.suggestion}")
    }

    open fun hook(classLoader: ClassLoader) {
        try {
            val callbackClass = Lx.requireClass("com.autonavi.bundle.routecommute.desktopwidget.data.RouteCommuteRemoteDataStore$" + "a", classLoader)
            Lx.hookAfterAllMethods(callbackClass, "onSuccess") { chain, _ ->
                val raw = chain.args.firstOrNull() as? String ?: return@hookAfterAllMethods
                publishResponse(raw)
            }
            Lx.findMethod(Instrumentation::class.java, "callApplicationOnCreate", Application::class.java)
                ?.let { method ->
                    Lx.hook(method) { chain ->
                        val result = chain.proceed()
                        val context = chain.args.firstOrNull() as? Context ?: return@hook result
                        runCatching {
                            val cache = File(context.externalCacheDir ?: return@runCatching, "desktopwidget_routecommute_cache")
                            if (cache.isFile && System.currentTimeMillis() - cache.lastModified() in 0..30 * 60_000L && cache.length() <= 100_000L) {
                                publishResponse(cache.readText())
                            }
                        }
                        result
                    }
                }
            Lx.log("[HyperBrief-Hook] Amap commute response hooked")
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] Amap commute hook failed: ${t.message}")
        }
        AmapRouteHook.hook(classLoader)
    }
}
