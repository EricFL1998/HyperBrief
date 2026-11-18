package com.xiaomi.nowbrief.hook

import android.app.AndroidAppHelper
import android.content.Context
import android.os.Bundle
import com.xiaomi.nowbrief.data.source.VoiceStateProvider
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
        Thread(runnable, "NowBrief-CommuteBridge").apply { isDaemon = true }
    }

    fun push(payload: String) {
        if (payload == lastPayload) return
        lastPayload = payload
        val context: Context = try {
            AndroidAppHelper.currentApplication()
        } catch (_: Throwable) {
            null
        } ?: return

        bridgeExecutor.execute {
            try {
                context.contentResolver.call(
                    VoiceStateProvider.CONTENT_URI,
                    VoiceStateProvider.METHOD_COMMUTE,
                    payload,
                    Bundle().apply { putBoolean("from_hook", true) }
                )
            } catch (t: Throwable) {
                XposedBridge.log("[NowBrief-Hook] Commute push failed: ${t.message}")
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

    open fun hook(classLoader: ClassLoader) {
        try {
            val clazz = XposedHelpers.findClass(WIDGET_PROVIDER, classLoader)
            TARGET_METHODS.forEach { methodName ->
                try {
                    XposedBridge.hookAllMethods(clazz, methodName, CommuteWidgetCallback())
                } catch (_: Throwable) {
                }
            }
            // 高德版本间方法名会变：兜底仅 hook 接收 Context/Intent 或返回非空的业务方法，避免滥 hook 基础方法
            clazz.declaredMethods.forEach { method ->
                if (TARGET_METHODS.none { it == method.name }) {
                    val takesContextOrIntent = method.parameterTypes.any { pt ->
                        pt == Context::class.java || pt.name.contains("Intent")
                    }
                    val returnsNonVoid = method.returnType != Void.TYPE
                    if (takesContextOrIntent || returnsNonVoid) {
                        try {
                            XposedBridge.hookMethod(method, CommuteWidgetCallback())
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
            XposedBridge.log("[NowBrief-Hook] Amap commute widget hooked")
        } catch (t: Throwable) {
            XposedBridge.log("[NowBrief-Hook] Amap commute hook failed: ${t.message}")
        }
    }
}
