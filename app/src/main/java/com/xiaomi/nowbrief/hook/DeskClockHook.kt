package com.xiaomi.nowbrief.hook

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

/**
 * 小米时钟（com.android.deskclock）在关闭闹钟时会发出 action.alarm_cancel /
 * action.alarm_dismiss 等隐式广播。Android 8+ 隐式广播不会投递到清单里的接收器，
 * 所以这里 hook 时钟进程的 sendBroadcast，改成定向广播发给 NowBrief。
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
            val intent = Intent().apply {
                action = "com.xiaomi.nowbrief.action.ALARM_DISMISSED"
                component = ComponentName(
                    DeskClockHook.TARGET_RECEIVER,
                    "com.xiaomi.nowbrief.data.source.AlarmTriggerReceiver"
                )
                putExtra("source_action", sourceAction)
            }
            ctx.sendBroadcast(intent)
        } catch (t: Throwable) {
            XposedBridge.log("[NowBrief-Hook] DeskClock forward failed: ${t.message}")
        }
    }
}

open class DeskClockBroadcastCallback : XC_MethodHook() {
    override fun beforeHookedMethod(param: MethodHookParam) {
        val intent = param.args?.getOrNull(0) as? Intent ?: return
        if (!AlarmActionMatcher.isDismissAction(intent.action)) return
        AlarmForwarder.forward(param.thisObject as? Context, intent.action)
    }
}

open class DeskClockDismissCallback : XC_MethodHook() {
    override fun beforeHookedMethod(param: MethodHookParam) {
        AlarmForwarder.forward(param.thisObject as? Context, "stopAlarmKlaxon")
    }
}

open class DeskClockHook {

    companion object {
        const val TARGET_RECEIVER = "com.xiaomi.nowbrief"
    }

    open fun hook(classLoader: ClassLoader) {
        // 1. 主路径：拦截时钟自身发出的隐式广播
        try {
            XposedHelpers.findAndHookMethod(
                "android.content.ContextWrapper",
                classLoader,
                "sendBroadcast",
                Intent::class.java,
                DeskClockBroadcastCallback()
            )
        } catch (t: Throwable) {
            XposedBridge.log("[NowBrief-Hook] DeskClock sendBroadcast hook failed: ${t.message}")
        }

        // 2. 兜底：直接 hook 闹钟服务的停止逻辑（该版本类名已确认存在）
        try {
            XposedHelpers.findAndHookMethod(
                "com.android.deskclock.alarm.alert.AlarmService",
                classLoader,
                "stopAlarmKlaxon",
                DeskClockDismissCallback()
            )
        } catch (_: Throwable) {
            // 不同版本签名不同，主路径已经覆盖大部分场景
        }
    }
}
