package io.github.ericfl1998.hyperbrief.hook

import android.app.AndroidAppHelper
import android.app.Application
import android.app.Instrumentation
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import io.github.ericfl1998.hyperbrief.data.source.ExpressSnapshotCodec
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import java.util.concurrent.Executors

/**
 * 在智能助理进程内读取小爱建议的 express.db 快递缓存，
 * 将最近的包裹快照回传给 HyperBrief。
 */
internal object ExpressDataHook {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "HyperBrief-Express").apply { isDaemon = true }
    }
    @Volatile
    private var lastRaw: String? = null

    fun hook(classLoader: ClassLoader) {
        try {
            XposedHelpers.findAndHookMethod(
                Instrumentation::class.java,
                "callApplicationOnCreate",
                Application::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val app = param.args.firstOrNull() as? Application ?: return
                        refresh(app)
                    }
                }
            )
            val callback = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val db = param.thisObject as? SQLiteDatabase ?: return
                    val path = runCatching { db.path }.getOrNull().orEmpty()
                    if (!path.endsWith("express.db")) return
                    val context = AndroidAppHelper.currentApplication() ?: return
                    refresh(context)
                }
            }
            listOf(
                "insert", "insertOrThrow", "insertWithOnConflict",
                "replace", "replaceOrThrow", "update", "updateWithOnConflict",
                "delete", "execSQL"
            ).forEach { method ->
                runCatching { XposedBridge.hookAllMethods(SQLiteDatabase::class.java, method, callback) }
            }
            XposedBridge.log("[HyperBrief-Hook] Express database hooked")
        } catch (t: Throwable) {
            XposedBridge.log("[HyperBrief-Hook] Express hook failed: ${t.message}")
        }
    }

    private fun refresh(context: Context) {
        executor.execute {
            runCatching {
                val raw = readSnapshot(context) ?: return@execute
                if (raw == lastRaw) return@execute
                val accepted = context.contentResolver.call(
                    VoiceStateProvider.CONTENT_URI,
                    VoiceStateProvider.METHOD_EXPRESS,
                    raw,
                    null
                )?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true
                if (accepted) {
                    lastRaw = raw
                    val count = ExpressSnapshotCodec.decode(raw).size
                    XposedBridge.log("[HyperBrief-Hook] Express snapshot sent ($count parcels)")
                }
            }.onFailure { XposedBridge.log("[HyperBrief-Hook] Express snapshot failed: ${it.message}") }
        }
    }

    private fun readSnapshot(context: Context): String? {
        val file = context.getDatabasePath("express.db")
        if (!file.exists()) return null
        var db: SQLiteDatabase? = null
        return try {
            db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            val entries = mutableListOf<Triple<String, String, String?>>()
            db.rawQuery(
                "SELECT cache_key, content, etag FROM cache WHERE cache_key LIKE 'inquiry_history_item%'",
                null
            ).use { cursor ->
                val keyIndex = cursor.getColumnIndex("cache_key")
                val contentIndex = cursor.getColumnIndex("content")
                val etagIndex = cursor.getColumnIndex("etag")
                if (keyIndex < 0 || contentIndex < 0) return null
                while (cursor.moveToNext()) {
                    val key = cursor.getString(keyIndex).orEmpty()
                    val content = cursor.getString(contentIndex).orEmpty()
                    val etag = if (etagIndex >= 0 && !cursor.isNull(etagIndex)) cursor.getString(etagIndex) else null
                    entries.add(Triple(key, content, etag))
                }
            }
            val parcels = ExpressSnapshotCodec.parseCacheRows(entries).take(4)
            parcels.takeIf { it.isNotEmpty() }?.let { ExpressSnapshotCodec.encode(it) }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { db?.close() }
        }
    }
}
