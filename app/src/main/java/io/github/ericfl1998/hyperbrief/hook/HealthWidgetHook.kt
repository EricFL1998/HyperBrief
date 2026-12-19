package io.github.ericfl1998.hyperbrief.hook

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import io.github.ericfl1998.hyperbrief.data.model.WorkoutRecord
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import io.github.ericfl1998.hyperbrief.data.source.WorkoutRecordCodec
import java.util.concurrent.Executors

/**
 * 官方小组件本身会把真实数值渲染成文本，这里 hook `AppWidgetManager.updateAppWidget`，
 * 在健康进程内把 RemoteViews 展开后提取文本，回传给 HyperBrief 还原为健康卡片。
 */
internal object HealthWidgetTextExtractor {

    fun extract(context: Context, remoteViews: RemoteViews, providerKey: String): List<String> {
        return try {
            val parent = FrameLayout(context)
            val root = remoteViews.apply(context, parent) ?: return emptyList()
            val texts = mutableListOf<String>()
            walk(root, texts, providerKey == HealthProvider.SAMSUNG.key)
            texts.map { it.trim() }
                .filter { it.isNotEmpty() && it.length <= 100 }
                .take(60)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun walk(view: View, out: MutableList<String>, includeIds: Boolean) {
        if (view.visibility != View.VISIBLE) return
        if (view is TextView) {
            val text = view.text?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) {
                val name = if (includeIds) runCatching { view.resources.getResourceEntryName(view.id) }.getOrNull() else null
                out.add(if (name != null) "$name=$text" else text)
            }
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                walk(view.getChildAt(index), out, includeIds)
            }
        }
    }
}

internal object HealthWidgetBridge {

    @Volatile
    private var lastPayload: String? = null
    @Volatile
    private var lastWorkoutPayload: String? = null

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "HyperBrief-HealthWidgetBridge").apply { isDaemon = true }
    }

    fun push(texts: List<String>, providerKey: String = HealthProvider.XIAOMI.key) {
        if (texts.isEmpty()) return
        val payload = texts.joinToString("|")
        if (payload == lastPayload) return
        val context: Context = try {
            Lx.currentApplication()
        } catch (_: Throwable) {
            null
        } ?: return
        executor.execute {
            try {
                if (payload == lastPayload) return@execute
                val result = context.contentResolver.call(
                    VoiceStateProvider.CONTENT_URI,
                    VoiceStateProvider.METHOD_HEALTH_WIDGET,
                    payload,
                    Bundle().apply { putString(VoiceStateProvider.EXTRA_PROVIDER_KEY, providerKey) }
                )
                if (result?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true) lastPayload = payload
            } catch (t: Throwable) {
                Lx.log("[HyperBrief-Hook] Health widget push failed: ${t.message}")
            }
        }
    }
    fun pushWorkout(record: WorkoutRecord, providerKey: String = HealthProvider.XIAOMI.key) {
        val payload = WorkoutRecordCodec.encode(record)
        if (payload == lastWorkoutPayload) return
        val context: Context = try {
            Lx.currentApplication()
        } catch (_: Throwable) {
            null
        } ?: return
        executor.execute {
            try {
                if (payload == lastWorkoutPayload) return@execute
                val result = context.contentResolver.call(
                    VoiceStateProvider.CONTENT_URI,
                    VoiceStateProvider.METHOD_HEALTH_WORKOUT,
                    payload,
                    Bundle().apply { putString(VoiceStateProvider.EXTRA_PROVIDER_KEY, providerKey) }
                )
                if (result?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true) lastWorkoutPayload = payload
            } catch (t: Throwable) {
                Lx.log("[HyperBrief-Hook] Health workout push failed: ${t.message}")
            }
        }
    }
}

open class HealthWidgetHook {

    open fun hook(classLoader: ClassLoader) {
        hook(classLoader, HealthProvider.XIAOMI.key)
    }

    open fun hook(classLoader: ClassLoader, providerKey: String) {
        if (providerKey == HealthProvider.SAMSUNG.key) SamsungHealthDataHook.hook(classLoader)
        if (providerKey == HealthProvider.XIAOMI.key) {
            XiaomiSleepDataHook.hook(classLoader)
            XiaomiStressDataHook.hook(classLoader)
            XiaomiWorkoutDataHook.hook(classLoader)
        }
        if (providerKey == HealthProvider.OPPO.key) OppoHealthDataHook.hook(classLoader)
        if (providerKey == HealthProvider.VIVO.key) VivoHealthDataHook.hook(classLoader)
        try {
            val clazz = Lx.requireClass("android.appwidget.AppWidgetManager", classLoader)
            Lx.hookAfterAllMethods(clazz, "updateAppWidget") { chain, _ ->
                val remoteViews = chain.args.firstOrNull { it is RemoteViews } as? RemoteViews ?: return@hookAfterAllMethods
                val context: Context = try {
                    Lx.currentApplication()
                } catch (_: Throwable) {
                    null
                } ?: return@hookAfterAllMethods
                Handler(Looper.getMainLooper()).post {
                    val texts = HealthWidgetTextExtractor.extract(context, remoteViews, providerKey)
                    if (texts.isNotEmpty()) {
                        HealthWidgetBridge.push(texts, providerKey)
                    }
                    if (providerKey == HealthProvider.XIAOMI.key) {
                        XiaomiWorkoutDataHook.pushLatest()
                    }
                }
            }
            Lx.log("[HyperBrief-Hook] Health widget update hooked: $providerKey")
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] Health widget hook failed: ${t.message}")
        }
    }
}
