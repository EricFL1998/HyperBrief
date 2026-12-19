package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import io.github.ericfl1998.hyperbrief.data.model.CarData
import java.io.File

/**
 * 通过 root 读取车厂 App 本地缓存的通用扫描器。
 * 覆盖 SharedPreferences、MMKV、SQLite 和小型缓存文件；同时优先读取 Hook 写入的缓存文件。
 */
internal object CarRootReader {
    private const val MAX_JSON_BYTES = 2 * 1024 * 1024
    private const val MAX_SMALL_FILES = 40
    private const val MAX_PREFS_FILES = 30
    private const val MAX_MMKV_FILES = 24
    private const val MAX_DATABASES = 12
    private val SMALL_FILE_EXTENSIONS = setOf("json", "txt", "xml", "dat", "cache", "mmkv", "bin")

    fun read(
        context: Context,
        provider: CarProvider,
        hints: List<String>,
        parse: (String, Long) -> CarData?,
        cacheSubdir: String = "${provider.key}_databases",
    ): CarData? {
        val packages = provider.packages.filter { ServiceProviderDetector.isInstalled(context, listOf(it)) }
        if (packages.isEmpty()) return null
        val now = System.currentTimeMillis()
        val candidates = mutableListOf<CarData>()
        packages.forEach { packageName ->
            val base = "/data/user/0/$packageName"
            readHookCache(provider, candidates)
            scanSharedPreferences(base, hints, parse, candidates, now)
            scanMmkv(base, hints, parse, candidates, now)
            scanDatabases(context, base, cacheSubdir, hints, parse, candidates, now)
            scanSmallFiles(base, hints, parse, candidates, now)
        }
        var merged: CarData? = null
        candidates.forEach { merged = CarJsonSupport.merge(merged, it) }
        merged?.let { data ->
            RootFileAccess.resetAvailability()
            BriefingPreferences(context).rootGranted = true
            Log.i(
                "HyperBrief-Car",
                "${provider.displayName} root read: battery=${data.batteryPercent}, range=${data.remainingRangeKm}, " +
                    "mileage=${data.totalMileageKm}, tire=${data.frontLeftTireKpa}/${data.frontRightTireKpa}/${data.rearLeftTireKpa}/${data.rearRightTireKpa}"
            )
        }
        return merged
    }

    private fun readHookCache(provider: CarProvider, out: MutableList<CarData>) {
        for (packageName in provider.packages) {
            val path = "/data/user/0/$packageName/cache/hyperbrief_${provider.key}_car.json"
            val raw = RootFileAccess.readText(path, 64 * 1024) ?: continue
            CarDataCodec.decode(raw)?.let { out += it }
        }
    }

    private fun scanSharedPreferences(
        base: String,
        hints: List<String>,
        parse: (String, Long) -> CarData?,
        out: MutableList<CarData>,
        now: Long
    ) {
        RootFileAccess.list("$base/shared_prefs")
            .filter { it.endsWith(".xml") }
            .take(MAX_PREFS_FILES)
            .forEach { name ->
                val raw = RootFileAccess.readText("$base/shared_prefs/$name", MAX_JSON_BYTES) ?: return@forEach
                val unescaped = raw
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&quot;", "\"")
                    .replace("&apos;", "'")
                    .replace("&amp;", "&")
                parseAndAdd(unescaped, hints, parse, out, now)
            }
    }

    private fun scanMmkv(
        base: String,
        hints: List<String>,
        parse: (String, Long) -> CarData?,
        out: MutableList<CarData>,
        now: Long
    ) {
        val dirs = listOf(
            "$base/files/mmkv",
            "$base/mmkv",
            "$base/app_mmkv",
            "$base/files/mmkv_xp",
            "$base/files/mmkv_multi",
            "$base/files/xpmmkv",
            "$base/files/xp_mmkv"
        )
        dirs.forEach { dir ->
            RootFileAccess.list(dir)
                .filter { !it.endsWith(".crc") && !it.endsWith(".lock") && !it.startsWith(".") }
                .take(MAX_MMKV_FILES)
                .forEach { name ->
                    val bytes = RootFileAccess.readBytes("$dir/$name", MAX_JSON_BYTES) ?: return@forEach
                    parseAndAdd(String(bytes, Charsets.UTF_8), hints, parse, out, now)
                }
        }
    }

    private fun scanDatabases(
        context: Context,
        base: String,
        cacheSubdir: String,
        hints: List<String>,
        parse: (String, Long) -> CarData?,
        out: MutableList<CarData>,
        now: Long
    ) {
        val dir = File(context.cacheDir, cacheSubdir).apply { mkdirs() }
        RootFileAccess.list("$base/databases")
            .filterNot { it.endsWith("-wal") || it.endsWith("-shm") || it.endsWith("-journal") }
            .take(MAX_DATABASES)
            .forEach { name ->
                val bytes = RootFileAccess.readBytes("$base/databases/$name", 4 * 1024 * 1024) ?: return@forEach
                val file = File(dir, name)
                runCatching { file.writeBytes(bytes) }.getOrElse { return@forEach }
                var db: SQLiteDatabase? = null
                try {
                    db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
                    val tables = mutableListOf<String>()
                    db.rawQuery(
                        "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'",
                        null
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { tables += it }
                        }
                    }
                    tables.take(20).forEach { table ->
                        val escaped = table.replace("\"", "\"\"")
                        runCatching {
                            db.rawQuery("SELECT * FROM \"$escaped\" LIMIT 80", null).use { cursor ->
                                collectCursor(cursor, hints, parse, out, now)
                            }
                        }
                    }
                } catch (_: Throwable) {
                    // 加密数据库或损坏数据库，忽略。
                } finally {
                    runCatching { db?.close() }
                }
            }
    }

    private fun collectCursor(
        cursor: Cursor,
        hints: List<String>,
        parse: (String, Long) -> CarData?,
        out: MutableList<CarData>,
        now: Long
    ) {
        val columnCount = cursor.columnCount
        while (cursor.moveToNext()) {
            for (i in 0 until columnCount) {
                val type = runCatching { cursor.getType(i) }.getOrDefault(Cursor.FIELD_TYPE_NULL)
                val text = when (type) {
                    Cursor.FIELD_TYPE_STRING -> runCatching { cursor.getString(i) }.getOrNull()
                    Cursor.FIELD_TYPE_BLOB -> runCatching { cursor.getBlob(i)?.toString(Charsets.UTF_8) }.getOrNull()
                    else -> null
                } ?: continue
                if (text.length <= 250_000) parseAndAdd(text, hints, parse, out, now)
            }
        }
    }

    private fun scanSmallFiles(
        base: String,
        hints: List<String>,
        parse: (String, Long) -> CarData?,
        out: MutableList<CarData>,
        now: Long
    ) {
        var visited = 0
        fun walk(dir: String, depth: Int) {
            if (depth > 2 || visited >= MAX_SMALL_FILES) return
            RootFileAccess.listEntries(dir).forEach { (name, isDir) ->
                if (visited >= MAX_SMALL_FILES) return
                val path = "$dir/$name"
                if (isDir) {
                    if (name == "shared_prefs" || name == "databases" || name == "mmkv" || name == "code_cache") return@forEach
                    walk(path, depth + 1)
                } else {
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext !in SMALL_FILE_EXTENSIONS) return@forEach
                    visited++
                    val text = RootFileAccess.readText(path, MAX_JSON_BYTES) ?: return@forEach
                    parseAndAdd(text, hints, parse, out, now)
                }
            }
        }
        walk("$base/files", 0)
        walk("$base/cache", 0)
    }

    private fun parseAndAdd(
        text: String,
        hints: List<String>,
        parse: (String, Long) -> CarData?,
        out: MutableList<CarData>,
        now: Long
    ) {
        if (text.isBlank()) return
        val lower = text.lowercase()
        if (hints.none { lower.contains(it.lowercase()) }) return
        parse(text, now)?.let { out += it }
    }
}
