package io.github.ericfl1998.hyperbrief.hook

import android.app.AndroidAppHelper
import android.content.Context
import android.database.Cursor
import android.os.Bundle
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.util.concurrent.Executors

/**
 * 澎湃 AI 引擎（com.xiaomi.aicr）HyperMind 意图捕获。
 *
 * 官方类名（4.13.6 实测，未被混淆）：
 * - com.xiaomi.aicr.aireco.intergrator.IntentionContentProvider
 * - com.xiaomi.aicr.aireco.intergrator.AssistantContentProvider
 * - com.xiaomi.aicr.aireco.intergrator.AirecoMainContentProvider
 * - com.xiaomi.aicr.instruction.action.provider.InstructionActionProvider
 * - com.xiaomi.aireco.intention.IntentionContentProvider（入口代理）
 *
 * 这里 hook 这些 provider 的 query/call，把返回的意图文本送回本应用，
 * 从而复用官方的设备使用习惯建议，而不是自己猜设备动作。
 */
internal object HyperMindPayload {

    private val DEVICE_ACTIONS = listOf("关闭", "关掉", "打开", "开启", "启动", "暂停", "调至", "设为", "降低", "提高")

    fun normalize(raw: String?): String? {
        val text = raw?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        if (text.isEmpty()) return null
        if (DEVICE_ACTIONS.none { text.contains(it) }) return null
        return text.take(300)
    }

    fun fromColumns(rows: List<Map<String, String>>): String? {
        val values = rows.asSequence()
            .flatMap { it.values.asSequence() }
            .filter { it.length in 2..120 }
            .distinct()
            .take(12)
            .toList()
        if (values.isEmpty()) return null
        return normalize(values.joinToString("；"))
    }

    fun fromBundle(bundle: Bundle?): String? {
        bundle ?: return null
        val values = mutableListOf<String>()
        for (key in bundle.keySet()) {
            val value = try {
                bundle.get(key)
            } catch (_: Throwable) {
                null
            }
            val text = when (value) {
                is String -> value
                is CharSequence -> value.toString()
                else -> null
            }
            if (!text.isNullOrBlank()) values.add(text)
        }
        if (values.isEmpty()) return null
        return normalize(values.joinToString("；"))
    }

    fun fromCursor(cursor: Cursor): String? {
        val names = cursor.columnNames ?: return null
        // 必须恢复游标位置：afterHookedMethod 里移动游标会让调用方读到空结果
        val originalPosition = try {
            cursor.position
        } catch (_: Throwable) {
            -1
        }
        try {
            return readCursorRows(cursor, names)
        } finally {
            if (originalPosition >= 0) {
                try {
                    cursor.moveToPosition(originalPosition)
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun readCursorRows(cursor: Cursor, names: Array<String>): String? {
        val rows = mutableListOf<Map<String, String>>()
        var count = 0
        while (cursor.moveToNext() && count < 5) {
            val row = mutableMapOf<String, String>()
            names.forEach { name ->
                val index = cursor.getColumnIndex(name)
                if (index >= 0) {
                    try {
                        if (!cursor.isNull(index) && cursor.getType(index) != Cursor.FIELD_TYPE_BLOB) {
                            val value = cursor.getString(index)
                            if (!value.isNullOrBlank()) row[name] = value
                        }
                    } catch (_: Throwable) {
                    }
                }
            }
            if (row.isNotEmpty()) rows.add(row)
            count++
        }
        return fromColumns(rows)
    }

    fun fromAny(result: Any?): String? = when (result) {
        is String -> normalize(result)
        is Cursor -> fromCursor(result)
        is Bundle -> fromBundle(result)
        else -> null
    }
}

internal object HyperMindBridge {

    @Volatile
    private var lastPayload: String? = null
    private val bridgeExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "HyperBrief-HyperMindBridge").apply { isDaemon = true }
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
                val extras = Bundle().apply { putBoolean("from_hook", true) }
                context.contentResolver.call(
                    VoiceStateProvider.CONTENT_URI,
                    VoiceStateProvider.METHOD_HYPERMIND,
                    payload,
                    extras
                )
            } catch (t: Throwable) {
                XposedBridge.log("[HyperBrief-Hook] HyperMind push failed: ${t.message}")
            }
        }
    }
}

open class HyperMindProviderCallback : XC_MethodHook() {

    override fun afterHookedMethod(param: MethodHookParam) {
        try {
            val payload = HyperMindPayload.fromAny(param.result) ?: return
            HyperMindBridge.push(payload)
        } catch (_: Throwable) {
        }
    }
}

open class HyperMindHook {

    companion object {
        val TARGET_CLASSES = listOf(
            "com.xiaomi.aicr.aireco.intergrator.IntentionContentProvider",
            "com.xiaomi.aicr.aireco.intergrator.AssistantContentProvider",
            "com.xiaomi.aicr.aireco.intergrator.AirecoMainContentProvider",
            "com.xiaomi.aicr.instruction.action.provider.InstructionActionProvider",
            "com.xiaomi.aireco.intention.IntentionContentProvider"
        )
        val TARGET_METHODS = listOf("query", "call")
    }

    open fun hook(classLoader: ClassLoader) {
        TARGET_CLASSES.forEach { className ->
            try {
                val clazz = XposedHelpers.findClass(className, classLoader)
                TARGET_METHODS.forEach { methodName ->
                    XposedBridge.hookAllMethods(clazz, methodName, HyperMindProviderCallback())
                }
                XposedBridge.log("[HyperBrief-Hook] HyperMind provider hooked: $className")
            } catch (_: Throwable) {
                // 该版本不存在这个类就跳过，其它类继续
            }
        }
    }
}
