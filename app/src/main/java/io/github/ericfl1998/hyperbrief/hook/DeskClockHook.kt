package io.github.ericfl1998.hyperbrief.hook

import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider

/**
 * 小米时钟（com.android.deskclock）在关闭闹钟时会发出 action.alarm_cancel /
 * action.alarm_dismiss 等隐式广播。Android 8+ 隐式广播不会投递到清单里的接收器，
 * 所以这里 hook 时钟进程的 sendBroadcast，改成定向广播发给 HyperBrief。
 */
internal object AlarmActionMatcher {

    val DISMISS_ACTIONS = setOf(
        "action.alarm_cancel",
        "action.alarm_dismiss",
        "action.alarm_dismiss_sub_back_screen",
        "action.snooze_cancel",
        "action.alarm_snooze_sub_back_screen",
        "action.alarm_dismiss_additions",
        "android.intent.action.DISMISS_ALARM"
    )

    fun isDismissAction(action: String?): Boolean = action != null && action in DISMISS_ACTIONS
}

internal object AlarmForwarder {

    fun forward(context: Context?, sourceAction: String?) {
        val ctx = context ?: return
        try {
            // 目标 receiver 不导出（防止任意应用触发刷新），跨 UID 只能走导出的 Provider
            ctx.contentResolver.call(
                VoiceStateProvider.CONTENT_URI,
                VoiceStateProvider.METHOD_ALARM_DISMISSED,
                sourceAction,
                Bundle().apply { putBoolean("from_hook", true) }
            )
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] DeskClock forward failed: ${t.message}")
        }
    }
}

open class DeskClockHook {

    companion object {
        const val TARGET_RECEIVER = "io.github.ericfl1998.hyperbrief"
    }

    open fun hook(classLoader: ClassLoader) {
        // 1. 主路径：拦截时钟自身发出的隐式广播
        try {
            Lx.hookMethod(
                "android.content.ContextWrapper",
                classLoader,
                "sendBroadcast",
                arrayOf(Intent::class.java)
            ) { chain ->
                val intent = chain.getArg(0) as? Intent
                if (intent != null && AlarmActionMatcher.isDismissAction(intent.action)) {
                    AlarmForwarder.forward(chain.thisObject as? Context, intent.action)
                }
                chain.proceed()
            } ?: throw NoSuchMethodException("ContextWrapper#sendBroadcast")
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] DeskClock sendBroadcast hook failed: ${t.message}")
        }

        // 2. 兜底：直接 hook 闹钟服务的停止逻辑（该版本类名已确认存在）
        try {
            Lx.hookMethod(
                "com.android.deskclock.alarm.alert.AlarmService",
                classLoader,
                "stopAlarmKlaxon"
            ) { chain ->
                AlarmForwarder.forward(chain.thisObject as? Context, "stopAlarmKlaxon")
                chain.proceed()
            } ?: throw NoSuchMethodException("AlarmService#stopAlarmKlaxon")
        } catch (_: Throwable) {
            // 不同版本签名不同，主路径已经覆盖大部分场景
        }
    }
}
