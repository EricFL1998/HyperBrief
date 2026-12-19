package io.github.ericfl1998.hyperbrief.hook

import android.app.Application
import android.app.Instrumentation
import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.os.Handler
import android.os.Looper
import io.github.ericfl1998.hyperbrief.data.model.CarData
import io.github.ericfl1998.hyperbrief.data.source.CarDataCodec
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/**
 * Hook 小米汽车 App（com.mi.car.mobile）：
 * 读取其 FlutterSharedPreferences 中的车辆属性缓存和 home_widget_database，
 * 把电量、续航、累计里程等推送到 HyperBrief。
 */
internal object XiaomiCarDataHook {
    private const val PREFS_FLUTTER = "FlutterSharedPreferences"
    private const val KEY_CACHE_PREFIX = "flutter.car_model_cache"

    private val executor = Executors.newSingleThreadExecutor()
    private var attached = false
    @Volatile
    private var lastPayload: String? = null

    fun hook(loader: ClassLoader) {
        val method = Lx.findMethod(Instrumentation::class.java, "callApplicationOnCreate", Application::class.java)
            ?: return
        Lx.hook(method) { chain ->
            val result = chain.proceed()
            val app = chain.args.firstOrNull() as? Application
            if (app != null) {
                Handler(Looper.getMainLooper()).post {
                    start(app)
                }
            }
            result
        }
        Lx.log("[HyperBrief-Hook] Xiaomi car app hook installed")
    }

    private fun start(app: Application) {
        if (attached) return
        attached = true
        val context = app.applicationContext ?: app
        val prefs = runCatching { context.getSharedPreferences(PREFS_FLUTTER, Context.MODE_PRIVATE) }.getOrNull()
        prefs?.registerOnSharedPreferenceChangeListener(object : SharedPreferences.OnSharedPreferenceChangeListener {
            override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
                if (key == null || key.startsWith(KEY_CACHE_PREFIX)) {
                    executor.execute { publish(context, prefs) }
                }
            }
        })
        Handler(Looper.getMainLooper()).postDelayed({ executor.execute { publish(context, prefs) } }, 2_500L)
        executor.execute { publish(context, prefs) }
    }

    private fun publish(context: Context, prefs: SharedPreferences?) {
        runCatching {
            val data = readCarData(context, prefs) ?: return
            val payload = CarDataCodec.encode(data)
            if (payload == lastPayload) return
            val accepted = context.contentResolver.call(
                VoiceStateProvider.CONTENT_URI,
                VoiceStateProvider.METHOD_CAR_DATA,
                payload,
                null
            )?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true
            if (accepted) {
                lastPayload = payload
                Lx.log("[HyperBrief-Hook] car data pushed: battery=${data.batteryPercent}, range=${data.remainingRangeKm}, mileage=${data.totalMileageKm}")
            }
        }.onFailure { Lx.log("[HyperBrief-Hook] car data publish failed: ${it.message}") }
    }

    private fun readCarData(context: Context, prefs: SharedPreferences?): CarData? {
        val widget = readWidgetDatabase(context)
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
            updatedAt = System.currentTimeMillis()
        ).takeIf { it.hasData }
    }

    private fun parseTemp(raw: String?): Double? {
        val value = raw?.trim()?.toDoubleOrNull() ?: return null
        return value.takeIf { it in -40.0..70.0 }
    }

    private fun readWidgetDatabase(context: Context): Map<String, String> {
        val file = context.getDatabasePath("home_widget_database.db")
        if (!file.exists()) return emptyMap()
        var db: SQLiteDatabase? = null
        return try {
            db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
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

    private fun readCarProperties(prefs: SharedPreferences?): Map<String, String> {
        if (prefs == null) return emptyMap()
        var best: JSONObject? = null
        var bestTimestamp = 0L
        prefs.all.forEach { (key, value) ->
            if (!key.startsWith(KEY_CACHE_PREFIX)) return@forEach
            val raw = value as? String ?: return@forEach
            if (!raw.contains("\"properties\"")) return@forEach
            val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return@forEach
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

    private fun readCarName(prefs: SharedPreferences?): String? {
        prefs ?: return null
        val raw = prefs.all.entries.firstOrNull { (key, value) ->
            key.startsWith("flutter.car_model_cache") && value is String && value.contains("ownCarList")
        }?.value as? String ?: return null
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val ownCars = obj.optJSONArray("ownCarList") ?: return null
        val first = ownCars.optJSONObject(0) ?: return null
        return first.optString("carModelSimpleName").ifBlank { first.optString("carModel") }.takeIf { it.isNotBlank() }
    }
}
