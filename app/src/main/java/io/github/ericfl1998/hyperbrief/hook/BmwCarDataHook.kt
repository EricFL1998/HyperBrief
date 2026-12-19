package io.github.ericfl1998.hyperbrief.hook

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import io.github.ericfl1998.hyperbrief.data.model.CarData
import io.github.ericfl1998.hyperbrief.data.source.BmwCarDataParser
import io.github.ericfl1998.hyperbrief.data.source.BmwCarDataReader
import io.github.ericfl1998.hyperbrief.data.source.CarDataCodec
import io.github.ericfl1998.hyperbrief.data.source.CarProvider
import java.io.File
import java.util.concurrent.Executors

/**
 * My BMW（Flutter）车辆状态采集。
 *
 * My BMW 把车辆状态保存在 androidx.security.crypto.EncryptedSharedPreferences 中，
 * root 直接读 XML 只能拿到密文。本 Hook 在 My BMW 进程内挂 getString / getAll /
 * Editor.putString，拿到解密后的 JSON 后解析为 CarData，再通过 HyperBrief 的
 * VoiceStateProvider 回传，避免把车控凭据写到第三方应用可读的位置。
 */
internal object BmwCarDataHook {
    private const val PREF_CLASS = "androidx.security.crypto.EncryptedSharedPreferences"
    private const val EDITOR_CLASS = "androidx.security.crypto.EncryptedSharedPreferences\$EditorImpl"

    @Volatile
    private var lastPayload: String? = null
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "HyperBrief-BmwCarBridge").apply { isDaemon = true }
    }

    fun hook(classLoader: ClassLoader) {
        val prefClass = Lx.findClass(PREF_CLASS, classLoader)
        if (prefClass == null) {
            Lx.log("[HyperBrief-Hook] My BMW encrypted prefs class unavailable")
            return
        }
        runCatching {
            Lx.hookAfterAllMethods(prefClass, "getString") { _, result ->
                runCatching { publishRaw(result as? String) }
                    .onFailure { Lx.log("[HyperBrief-Hook] BMW getString failed: ${it.message}") }
            }
            Lx.hookAfterAllMethods(prefClass, "getAll") { _, result ->
                runCatching {
                    (result as? Map<*, *>)?.values?.forEach { value ->
                        if (value is String) publishRaw(value)
                    }
                }.onFailure { Lx.log("[HyperBrief-Hook] BMW getAll failed: ${it.message}") }
            }
            Lx.log("[HyperBrief-Hook] My BMW encrypted prefs hooked")
        }.onFailure { Lx.log("[HyperBrief-Hook] My BMW prefs hook failed: ${it.message}") }

        Lx.findClass(EDITOR_CLASS, classLoader)?.let { editorClass ->
            runCatching {
                Lx.hookAfterAllMethods(editorClass, "putString") { chain, _ ->
                    runCatching { publishRaw(chain.args.getOrNull(1) as? String) }
                }
            }.onFailure { Lx.log("[HyperBrief-Hook] BMW editor hook failed: ${it.message}") }
        }
        hookWidgetUpdates(classLoader)
    }

    private fun hookWidgetUpdates(classLoader: ClassLoader) {
        runCatching {
            val clazz = Lx.requireClass("android.appwidget.AppWidgetManager", classLoader)
            Lx.hookAfterAllMethods(clazz, "updateAppWidget") { chain, _ ->
                val remoteViews = chain.args.firstOrNull { it is RemoteViews } as? RemoteViews
                    ?: return@hookAfterAllMethods
                val context = appContext() ?: return@hookAfterAllMethods
                Handler(Looper.getMainLooper()).post {
                    runCatching {
                        val texts = HealthWidgetTextExtractor.extract(
                            context, remoteViews, CarProvider.BMW.key
                        )
                        if (texts.isNotEmpty()) {
                            BmwCarDataParser.parseWidgetTexts(texts)?.let { publish(it) }
                        }
                    }
                }
            }
        }.onFailure { Lx.log("[HyperBrief-Hook] My BMW widget hook failed: ${it.message}") }
    }

    private fun publishRaw(raw: String?) {
        val text = raw?.trim().orEmpty()
        if (!BmwCarDataParser.looksLikeVehicleData(text)) return
        val parsed = runCatching { BmwCarDataParser.parse(text) }.getOrNull() ?: return
        publish(parsed)
    }

    private fun publish(data: CarData) {
        if (!data.hasData) return
        val payload = CarDataCodec.encode(data)
        if (payload == lastPayload) return
        val context = appContext() ?: return
        executor.execute {
            try {
                if (payload == lastPayload) return@execute
                val file = File(context.cacheDir, BmwCarDataReader.CACHE_FILE_NAME)
                val temp = File(context.cacheDir, "${BmwCarDataReader.CACHE_FILE_NAME}.tmp")
                temp.writeText(payload)
                if (!temp.renameTo(file)) {
                    file.writeText(payload)
                    temp.delete()
                }
                lastPayload = payload
            } catch (t: Throwable) {
                Lx.log("[HyperBrief-Hook] BMW car file write failed: ${t.message}")
            }
        }
    }

    private fun appContext(): Context? = try {
        Lx.currentApplication()
    } catch (_: Throwable) {
        null
    }

}
