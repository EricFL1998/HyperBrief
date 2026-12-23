package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import io.github.ericfl1998.hyperbrief.data.model.CarData
import java.io.File

/**
 * 通过 root 读取比亚迪王朝 / 海洋 App 的本地缓存（SharedPreferences / MMKV / SQLite / 小文件），
 * 避免 LSPosed 注入加固的比亚迪进程导致崩溃。
 */
internal object BydCarDataReader {
    private const val MAX_JSON_BYTES = 4 * 1024 * 1024
    private const val MAX_SMALL_FILES = 60

    private fun mmkvDirs(base: String) = listOf(
        "$base/files/mmkv",
        "$base/mmkv",
        "$base/files/mmkv_byd",
        "$base/app_mmkv"
    )

    fun read(
        context: Context,
        now: Long = System.currentTimeMillis(),
        provider: CarProvider = CarProvider.BYD,
    ): CarData? {
        val packageName = ServiceProviderDetector.installedPackage(context, provider.packages) ?: return null
        val base = "/data/data/$packageName"
        val candidates = mutableListOf<CarData>()
        scanSharedPreferences(candidates, now, base)
        scanMmkv(candidates, now, base)
        scanDatabases(context, candidates, now, base, provider)
        scanSmallFiles(candidates, now, base)
        var merged: CarData? = null
        candidates.forEach { merged = mergeCarData(merged, it) }
        merged?.let { data ->
            RootFileAccess.resetAvailability()
            BriefingPreferences(context).rootGranted = true
            Log.i(
                "HyperBrief-Car",
                "${provider.displayName} read: battery=${data.batteryPercent}, range=${data.remainingRangeKm}, " +
                    "mileage=${data.totalMileageKm}, tire=${data.frontLeftTireKpa}/${data.frontRightTireKpa}/${data.rearLeftTireKpa}/${data.rearRightTireKpa}"
            )
        }
        return merged
    }

    private fun scanSharedPreferences(out: MutableList<CarData>, now: Long, base: String) {
        val prefsDir = "$base/shared_prefs"
        RootFileAccess.list(prefsDir)
            .filter { it.endsWith(".xml") }
            .take(80)
            .forEach { name ->
                val raw = RootFileAccess.readText("$prefsDir/$name", MAX_JSON_BYTES) ?: return@forEach
                val unescaped = raw
                    .replace("&lt;", "<")
                    .replace("&gt;", ">")
                    .replace("&quot;", "\"")
                    .replace("&apos;", "'")
                    .replace("&amp;", "&")
                parseAndAdd(unescaped, out, now)
            }
    }

    private fun scanMmkv(out: MutableList<CarData>, now: Long, base: String) {
        mmkvDirs(base).forEach { dir ->
            RootFileAccess.list(dir)
                .filter { !it.endsWith(".crc") && !it.startsWith(".") }
                .take(60)
                .forEach { name ->
                    val bytes = RootFileAccess.readBytes("$dir/$name") ?: return@forEach
                    val text = String(bytes, Charsets.UTF_8)
                    parseAndAdd(text, out, now)
                }
        }
    }

    private fun scanDatabases(
        context: Context,
        out: MutableList<CarData>,
        now: Long,
        base: String,
        provider: CarProvider,
    ) {
        val dbDir = "$base/databases"
        val dir = File(context.cacheDir, "byd_${provider.key}_databases").apply { mkdirs() }
        RootFileAccess.list(dbDir)
            .filterNot { it.endsWith("-wal") || it.endsWith("-shm") || it.endsWith("-journal") }
            .take(30)
            .forEach { name ->
                val bytes = RootFileAccess.readBytes("$dbDir/$name", 8 * 1024 * 1024) ?: return@forEach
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
                    tables.take(30).forEach { table ->
                        val escaped = table.replace("\"", "\"\"")
                        runCatching {
                            db.rawQuery("SELECT * FROM \"$escaped\" LIMIT 200", null).use { cursor ->
                                collectCursor(cursor, out, now)
                            }
                        }
                    }
                } catch (_: Throwable) {
                    // SQLCipher 加密数据库或损坏数据库，忽略。
                } finally {
                    runCatching { db?.close() }
                }
            }
    }

    private fun collectCursor(cursor: Cursor, out: MutableList<CarData>, now: Long) {
        val columnCount = cursor.columnCount
        while (cursor.moveToNext()) {
            for (i in 0 until columnCount) {
                val type = runCatching { cursor.getType(i) }.getOrDefault(Cursor.FIELD_TYPE_NULL)
                val text = when (type) {
                    Cursor.FIELD_TYPE_STRING -> runCatching { cursor.getString(i) }.getOrNull()
                    Cursor.FIELD_TYPE_BLOB -> runCatching {
                        cursor.getBlob(i)?.toString(Charsets.UTF_8)
                    }.getOrNull()
                    else -> null
                } ?: continue
                if (text.length > 250_000) continue
                parseAndAdd(text, out, now)
            }
        }
    }

    private fun scanSmallFiles(out: MutableList<CarData>, now: Long, base: String) {
        val extensions = setOf("json", "txt", "xml", "dat", "cache", "mmkv")
        var visited = 0
        fun walk(dir: String, depth: Int) {
            if (depth > 2 || visited >= MAX_SMALL_FILES) return
            RootFileAccess.listEntries(dir).forEach { (name, isDir) ->
                if (visited >= MAX_SMALL_FILES) return
                val path = "$dir/$name"
                if (isDir) {
                    if (name == "shared_prefs" || name == "databases" || name == "mmkv") return@forEach
                    walk(path, depth + 1)
                } else {
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext !in extensions) return@forEach
                    visited++
                    val text = RootFileAccess.readText(path, MAX_JSON_BYTES) ?: return@forEach
                    parseAndAdd(text, out, now)
                }
            }
        }
        walk("$base/files", 0)
        walk("$base/cache", 0)
    }

    private fun parseAndAdd(text: String, out: MutableList<CarData>, now: Long) {
        if (text.isBlank()) return
        val lowered = text.lowercase()
        if (!looksLikeCarData(lowered)) return
        BydCarDataParser.parse(text, now)?.let { out += it }
    }

    private fun looksLikeCarData(lower: String): Boolean =
        listOf(
            "batterylevel", "batterypercent", "batteryp", "elecpercent", "\"soc\"", "soc:",
            "remainingrange", "endurance", "endurancemileage", "evendurance",
            "accumulatedmileage", "totalmileage", "currentmileage", "chargestate",
            "charging", "tirepressure", "tyrep", "tpms", "insidetemperature", "outsidetemperature",
            "胎压", "电量", "续航", "里程"
        ).any { lower.contains(it) }

    private fun mergeCarData(base: CarData?, incoming: CarData): CarData {
        if (base == null) return incoming
        return CarData(
            model = incoming.model.ifBlank { base.model },
            batteryPercent = incoming.batteryPercent ?: base.batteryPercent,
            remainingRangeKm = incoming.remainingRangeKm ?: base.remainingRangeKm,
            cltcRangeKm = incoming.cltcRangeKm ?: base.cltcRangeKm,
            realRangeKm = incoming.realRangeKm ?: base.realRangeKm,
            totalMileageKm = incoming.totalMileageKm ?: base.totalMileageKm,
            insideTempC = incoming.insideTempC ?: base.insideTempC,
            outsideTempC = incoming.outsideTempC ?: base.outsideTempC,
            chargeState = incoming.chargeState ?: base.chargeState,
            frontLeftTireKpa = incoming.frontLeftTireKpa ?: base.frontLeftTireKpa,
            frontRightTireKpa = incoming.frontRightTireKpa ?: base.frontRightTireKpa,
            rearLeftTireKpa = incoming.rearLeftTireKpa ?: base.rearLeftTireKpa,
            rearRightTireKpa = incoming.rearRightTireKpa ?: base.rearRightTireKpa,
            updatedAt = incoming.updatedAt.takeIf { it > 0L } ?: base.updatedAt
        )
    }
}
