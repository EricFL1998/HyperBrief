package io.github.ericfl1998.hyperbrief.hook

import android.app.AndroidAppHelper
import android.content.Context
import android.app.Application
import android.app.Instrumentation
import java.io.File
import android.os.Bundle
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.util.concurrent.Executors

/**
 * 高德地图系统定制版（com.autonavi.minimap）通勤数据捕获。
 *
 * 官方组件：com.autonavi.bundle.routecommute.desktopwidget.RouteCommuteWidgetProvider
 * （对应设计中的 IRouteCommuteWidgetService / RouteCommuteWidgetProvider 协议）。
 * 高德把通勤耗时/路况封装在内部数据对象里，这里在组件刷新时读取参数与返回值中的
 * 通勤文本（含“分钟 / 公里 / 拥堵 / 缓行 / 畅通”），送回本应用生成通勤卡片。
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
            AndroidAppHelper.currentApplication()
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
                XposedBridge.log("[HyperBrief-Hook] Commute push failed: ${t.message}")
            }
        }
    }
}

open class CommuteWidgetCallback : XC_MethodHook() {

    override fun afterHookedMethod(param: MethodHookParam) {
        try {
            val fromResult = CommutePayload.extractFromAny(param.result)
            if (fromResult != null) {
                CommuteBridge.push(fromResult)
                return
            }
            val fromArgs = param.args?.asSequence()
                ?.mapNotNull { CommutePayload.extractFromAny(it) }
                ?.firstOrNull()
            if (fromArgs != null) CommuteBridge.push(fromArgs)
        } catch (_: Throwable) {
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
            val callbackClass = XposedHelpers.findClass("com.autonavi.bundle.routecommute.desktopwidget.data.RouteCommuteRemoteDataStore$" + "a", classLoader)
            XposedBridge.hookAllMethods(callbackClass, "onSuccess", object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.hasThrowable()) return
                    val raw = param.args.firstOrNull() as? String ?: return
                    publishResponse(raw)
                }
            })
            XposedHelpers.findAndHookMethod(Instrumentation::class.java, "callApplicationOnCreate", Application::class.java, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val context = param.args.firstOrNull() as? Context ?: return
                    runCatching {
                        val cache = File(context.externalCacheDir ?: return, "desktopwidget_routecommute_cache")
                        if (cache.isFile && System.currentTimeMillis() - cache.lastModified() in 0..30 * 60_000L && cache.length() <= 100_000L) {
                            publishResponse(cache.readText())
                        }
                    }
                }
            })
            XposedBridge.log("[HyperBrief-Hook] Amap commute response hooked")
        } catch (t: Throwable) {
            XposedBridge.log("[HyperBrief-Hook] Amap commute hook failed: ${t.message}")
        }
        AmapRouteHook.hook(classLoader)
    }
}
