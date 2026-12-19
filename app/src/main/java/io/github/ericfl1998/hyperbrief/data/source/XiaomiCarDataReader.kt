package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import io.github.ericfl1998.hyperbrief.data.model.CarData
import org.json.JSONObject
import java.io.File

/**
 * 通过 root 读取小米汽车 App 自己的缓存，避免 LSPosed 注入被加固的小米汽车进程导致原生崩溃。
 * 读取 FlutterSharedPreferences（车辆属性与车型）以及 home_widget_database（电量、续航、充电状态）。
 */
internal object XiaomiCarDataReader {
    private const val PACKAGE = "com.mi.car.mobile"
    private const val PREFS_PATH = "/data/data/$PACKAGE/shared_prefs/FlutterSharedPreferences.xml"
    private const val DB_PATH = "/data/data/$PACKAGE/databases/home_widget_database.db"
    private const val DB_WAL_PATH = "$DB_PATH-wal"
    private const val DB_SHM_PATH = "$DB_PATH-shm"
    private const val KEY_CACHE_PREFIX = "flutter.car_model_cache"

    fun read(context: Context, now: Long = System.currentTimeMillis()): CarData? {
        val prefsXml = readRootFile(PREFS_PATH)
        val widget = readWidgetDatabase(context)
        if (prefsXml == null && widget.isEmpty()) {
            Log.w("HyperBrief-Car", "Xiaomi car root read unavailable")
            return null
        }
        val data = buildCarData(prefsXml, widget, now)
        if (data != null) {
            RootFileAccess.resetAvailability()
            BriefingPreferences(context).rootGranted = true
            Log.i(
                "HyperBrief-Car",
                "Xiaomi car read: battery=${data.batteryPercent}, range=${data.remainingRangeKm}, " +
                    "mileage=${data.totalMileageKm}, tire=${data.frontLeftTireKpa}/${data.frontRightTireKpa}/${data.rearLeftTireKpa}/${data.rearRightTireKpa}"
            )
        }
        return data
    }

    internal fun buildCarData(
        prefsXml: String?,
        widget: Map<String, String>,
        now: Long
    ): CarData? {
        val prefs = parseFlutterPrefs(prefsXml.orEmpty())
        val properties = readCarProperties(prefs)
        val battery = widget["dumpEnergy"]?.toDoubleOrNull()?.toInt()
            ?: properties["4.4.1"]?.toDoubleOrNull()?.toInt()
        val remaining = widget["remainingMileage"]?.toIntOrNull()
            ?: properties["4.4.3"]?.toIntOrNull()
        val cltc = widget["cltcEstimatedRange"]?.toIntOrNull()
            ?: properties["4.4.18"]?.toIntOrNull()
        val real = widget["evRealMileage"]?.toIntOrNull()
            ?: properties["4.7.16"]?.toIntOrNull()
        val totalMileage = properties["13.2.1"]?.toDoubleOrNull()
        val chargeState = widget["chargeState"]?.toIntOrNull()
        val model = readCarName(prefs).orEmpty().ifBlank { widget["carModel"].orEmpty() }
        val insideTemp = parseTemp(
            widget["insideTempC"] ?: widget["insideTemperature"] ?: widget["hvacInsideTemperature"]
        )
        val outsideTemp = parseTemp(
            widget["outsideTempC"] ?: widget["outsideTemperature"] ?: widget["hvacOutsideTemperature"]
        )
        val widgetTires = TirePressureParser.parseMap(widget)
        val propertyTires = TirePressureReading(
            frontLeftKpa = properties["9.1.1"]?.toDoubleOrNull()?.let { TirePressureParser.toKpa(it, PressureUnit.BAR) },
            frontRightKpa = properties["9.2.1"]?.toDoubleOrNull()?.let { TirePressureParser.toKpa(it, PressureUnit.BAR) },
            rearLeftKpa = properties["9.3.1"]?.toDoubleOrNull()?.let { TirePressureParser.toKpa(it, PressureUnit.BAR) },
            rearRightKpa = properties["9.4.1"]?.toDoubleOrNull()?.let { TirePressureParser.toKpa(it, PressureUnit.BAR) }
        )
        val tires = widgetTires.merge(propertyTires)
        return CarData(
            model = model.take(20),
            batteryPercent = battery?.takeIf { it in 0..100 },
            remainingRangeKm = remaining?.takeIf { it >= 0 },
            cltcRangeKm = cltc?.takeIf { it >= 0 },
            realRangeKm = real?.takeIf { it >= 0 },
            totalMileageKm = totalMileage?.takeIf { it >= 0 },
            insideTempC = insideTemp,
            outsideTempC = outsideTemp,
            chargeState = chargeState,
            frontLeftTireKpa = tires.frontLeftKpa,
            frontRightTireKpa = tires.frontRightKpa,
            rearLeftTireKpa = tires.rearLeftKpa,
            rearRightTireKpa = tires.rearRightKpa,
            updatedAt = now
        ).takeIf { it.hasData }
    }

    internal fun parseFlutterPrefs(xml: String): Map<String, String> {
        if (xml.isBlank()) return emptyMap()
        val regex = Regex("""<string name="([^"]+)">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        return regex.findAll(xml).associate { match ->
            match.groupValues[1] to unescapeXml(match.groupValues[2])
        }
    }

    private fun unescapeXml(raw: String): String {
        var text = raw
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
        text = Regex("""&#(\d+);""").replace(text) { match ->
            match.groupValues[1].toIntOrNull()?.let { it.toChar().toString() } ?: match.value
        }
        text = Regex("""&#x([0-9a-fA-F]+);""").replace(text) { match ->
            match.groupValues[1].toIntOrNull(16)?.let { it.toChar().toString() } ?: match.value
        }
        return text.replace("&amp;", "&")
    }

    private fun readCarProperties(prefs: Map<String, String>): Map<String, String> {
        var best: JSONObject? = null
        var bestTimestamp = 0L
        prefs.forEach { (key, value) ->
            if (!key.startsWith(KEY_CACHE_PREFIX)) return@forEach
            if (!value.contains("\"properties\"")) return@forEach
            val obj = runCatching { JSONObject(value) }.getOrNull() ?: return@forEach
            val ts = obj.optLong("timestamp", 0L)
            if (ts >= bestTimestamp) {
                bestTimestamp = ts
                best = obj
            }
        }
        val array = best?.optJSONArray("properties") ?: return emptyMap()
        val result = mutableMapOf<String, String>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val iid = item.optString("iid").trim()
            if (iid.isBlank()) continue
            result[iid] = item.optString("value").trim()
        }
        return result
    }

    private fun readCarName(prefs: Map<String, String>): String? {
        val raw = prefs.entries.firstOrNull { (key, value) ->
            key.startsWith(KEY_CACHE_PREFIX) && value.contains("ownCarList")
        }?.value ?: return null
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val ownCars = obj.optJSONArray("ownCarList") ?: return null
        val first = ownCars.optJSONObject(0) ?: return null
        return first.optString("carModelSimpleName").ifBlank { first.optString("carModel") }.takeIf { it.isNotBlank() }
    }

    private fun parseTemp(raw: String?): Double? {
        val value = raw?.trim()?.toDoubleOrNull() ?: return null
        return value.takeIf { it in -40.0..70.0 }
    }

    private fun readWidgetDatabase(context: Context): Map<String, String> {
        val dbBytes = readRootBytes(DB_PATH) ?: return emptyMap()
        val dir = File(context.cacheDir, "xiaomi_car_widget").apply { mkdirs() }
        val dbFile = File(dir, "home_widget_database.db")
        val walFile = File(dir, "home_widget_database.db-wal")
        val shmFile = File(dir, "home_widget_database.db-shm")
        runCatching {
            dbFile.writeBytes(dbBytes)
            val walBytes = readRootBytes(DB_WAL_PATH)
            if (walBytes != null && walBytes.isNotEmpty()) {
                walFile.writeBytes(walBytes)
            } else {
                walFile.delete()
            }
            val shmBytes = readRootBytes(DB_SHM_PATH)
            if (shmBytes != null && shmBytes.isNotEmpty()) {
                shmFile.writeBytes(shmBytes)
            } else {
                shmFile.delete()
            }
        }.getOrElse { return emptyMap() }
        var db: SQLiteDatabase? = null
        return try {
            db = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY)
            val result = linkedMapOf<String, Pair<String, Long>>()
            db.rawQuery("SELECT iidKey, iidValue, iidTimeStamp FROM iids ORDER BY iidTimeStamp ASC", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val key = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: continue
                    val value = cursor.getString(1).orEmpty()
                    val ts = cursor.getLong(2)
                    val existing = result[key]
                    if (existing == null || ts >= existing.second) result[key] = value to ts
                }
            }
            result.mapValues { it.value.first }
        } catch (_: Throwable) {
            emptyMap()
        } finally {
            runCatching { db?.close() }
        }
    }

    private fun readRootFile(path: String): String? = RootFileAccess.readText(path)

    private fun readRootBytes(path: String): ByteArray? = RootFileAccess.readBytes(path)
}
