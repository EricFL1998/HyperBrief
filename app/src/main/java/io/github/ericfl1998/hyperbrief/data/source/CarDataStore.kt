package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.database.Cursor
import android.net.Uri
import io.github.ericfl1998.hyperbrief.data.model.CarData
import org.json.JSONObject

internal object CarDataCodec {
    fun encode(data: CarData): String = JSONObject().apply {
        put("model", data.model)
        data.batteryPercent?.let { put("batteryPercent", it) }
        data.fuelPercent?.let { put("fuelPercent", it) }
        data.remainingRangeKm?.let { put("remainingRangeKm", it) }
        data.cltcRangeKm?.let { put("cltcRangeKm", it) }
        data.realRangeKm?.let { put("realRangeKm", it) }
        data.totalMileageKm?.let { put("totalMileageKm", it) }
        data.insideTempC?.let { put("insideTempC", it) }
        data.outsideTempC?.let { put("outsideTempC", it) }
        data.chargeState?.let { put("chargeState", it) }
        data.frontLeftTireKpa?.let { put("frontLeftTireKpa", it) }
        data.frontRightTireKpa?.let { put("frontRightTireKpa", it) }
        data.rearLeftTireKpa?.let { put("rearLeftTireKpa", it) }
        data.rearRightTireKpa?.let { put("rearRightTireKpa", it) }
        put("updatedAt", data.updatedAt)
    }.toString()

    fun decode(raw: String?): CarData? = runCatching {
        val obj = JSONObject(raw ?: return null)
        val data = CarData(
            model = obj.optString("model").trim(),
            batteryPercent = obj.optNullableInt("batteryPercent"),
            fuelPercent = obj.optNullableInt("fuelPercent"),
            remainingRangeKm = obj.optNullableInt("remainingRangeKm"),
            cltcRangeKm = obj.optNullableInt("cltcRangeKm"),
            realRangeKm = obj.optNullableInt("realRangeKm"),
            totalMileageKm = obj.optNullableDouble("totalMileageKm"),
            insideTempC = obj.optNullableDouble("insideTempC"),
            outsideTempC = obj.optNullableDouble("outsideTempC"),
            chargeState = obj.optNullableInt("chargeState"),
            frontLeftTireKpa = obj.optNullableInt("frontLeftTireKpa"),
            frontRightTireKpa = obj.optNullableInt("frontRightTireKpa"),
            rearLeftTireKpa = obj.optNullableInt("rearLeftTireKpa"),
            rearRightTireKpa = obj.optNullableInt("rearRightTireKpa"),
            updatedAt = obj.optLong("updatedAt", 0L)
        )
        data.takeIf { it.hasData }
    }.getOrNull()
}

class CarDataStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun dataKey(provider: CarProvider): String =
        if (provider == CarProvider.XIAOMI) KEY_CAR_DATA else "car_data_${provider.key}"

    private fun timeKey(provider: CarProvider): String =
        if (provider == CarProvider.XIAOMI) KEY_CAR_DATA_TIME else "car_data_time_${provider.key}"

    fun save(raw: String, now: Long = System.currentTimeMillis()): Boolean =
        save(raw, CarProvider.XIAOMI, now)

    fun save(raw: String, provider: CarProvider, now: Long = System.currentTimeMillis()): Boolean {
        val parsed = CarDataCodec.decode(raw) ?: return false
        val data = if (parsed.updatedAt > 0L) parsed else parsed.copy(updatedAt = now)
        val encoded = CarDataCodec.encode(data)
        val dataKey = dataKey(provider)
        val timeKey = timeKey(provider)
        val previous = prefs.getString(dataKey, null)
        if (previous == encoded) return false
        prefs.edit().putString(dataKey, encoded).putLong(timeKey, now).apply()
        return true
    }

    fun read(
        now: Long = System.currentTimeMillis(),
        maxAgeMs: Long = MAX_AGE_MS
    ): CarData? = read(CarProvider.XIAOMI, now, maxAgeMs)

    fun read(
        provider: CarProvider,
        now: Long = System.currentTimeMillis(),
        maxAgeMs: Long = MAX_AGE_MS
    ): CarData? {
        val savedAt = prefs.getLong(timeKey(provider), 0L)
        if (savedAt <= 0L || now < savedAt || now - savedAt > maxAgeMs) return null
        return CarDataCodec.decode(prefs.getString(dataKey(provider), null))
    }

    companion object {
        const val PREFS_NAME = "hyperbrief_car_cache"
        const val KEY_CAR_DATA = "car_data"
        const val KEY_CAR_DATA_TIME = "car_data_time"
        const val MAX_AGE_MS = 24 * 60 * 60_000L
    }
}

/**
 * 小米汽车 App 导出的 backScreenProvider 提供电量、续航和部分车况。
 * Provider 可能按调用包校验权限，失败时静默回退到 Hook 缓存。
 */
object CarProviderClient {
    private const val AUTHORITY = "com.mi.car.mobile.backScreenProvider"
    private const val URI = "content://$AUTHORITY/getBaseData?versionCode=251104"

    fun read(context: Context): CarData? = runCatching {
        context.contentResolver.query(Uri.parse(URI), null, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val body = firstJsonColumn(cursor) ?: return@use null
            parse(body)?.also { android.util.Log.i("HyperBrief-Car", "provider read ok: battery=${it.batteryPercent}, range=${it.remainingRangeKm}") }
        }
    }.onFailure { android.util.Log.w("HyperBrief-Car", "provider read failed: ${it.message}") }.getOrNull()

    internal fun parse(raw: String): CarData? = runCatching {
        val root = JSONObject(raw)
        val data = root.optJSONObject("data") ?: root
        val energy = data.optJSONObject("energyInfoBean") ?: data.optJSONObject("energyInfo")
        val car = data.optJSONObject("carModel")
        val battery = energy?.optNullableInt("dumpEnergy")
        val remaining = energy?.optNullableInt("remainingMileage")?.takeIf { it >= 0 }
        val cltc = energy?.optNullableInt("cltcEstimatedRange")?.takeIf { it >= 0 }
        val charging = energy?.optNullableInt("chargeState")
        val model = car?.optString("currCarModel").orEmpty().trim()
        val tires = TirePressureParser.parseJson(root)
        CarData(
            model = model,
            batteryPercent = battery,
            remainingRangeKm = remaining,
            cltcRangeKm = cltc,
            chargeState = charging,
            frontLeftTireKpa = tires.frontLeftKpa,
            frontRightTireKpa = tires.frontRightKpa,
            rearLeftTireKpa = tires.rearLeftKpa,
            rearRightTireKpa = tires.rearRightKpa,
            updatedAt = System.currentTimeMillis()
        ).takeIf { it.hasData }
    }.getOrNull()

    private fun firstJsonColumn(cursor: Cursor): String? {
        for (i in 0 until cursor.columnCount) {
            val value = runCatching { cursor.getString(i) }.getOrNull() ?: continue
            if (value.contains("\"dumpEnergy\"") || value.contains("\"energyInfoBean\"")) return value
        }
        return null
    }
}
