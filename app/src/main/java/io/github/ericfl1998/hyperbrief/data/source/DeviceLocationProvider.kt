package io.github.ericfl1998.hyperbrief.data.source

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class DeviceLocation(
    val latitude: Double,
    val longitude: Double,
    val city: String = "",
    val district: String = "",
    val address: String = "",
    val updatedAt: Long = 0L,
)

internal object LocationPermission {
    val permissions: Array<String> = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    fun hasPermission(context: Context): Boolean {
        val fine = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }
}

/**
 * 读取设备定位并反向地理编码为城市 / 区县，供天气和当前位置使用。
 * 仅在有定位权限时访问 LocationManager / Geocoder，结果缓存到本地。
 */
class DeviceLocationProvider(private val context: Context) {
    private val appContext = context.applicationContext ?: context
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun cached(): DeviceLocation? = runCatching {
        val raw = prefs.getString(KEY_LOCATION, null) ?: return@runCatching null
        val json = JSONObject(raw)
        val lat = json.optDouble("latitude", Double.NaN)
        val lon = json.optDouble("longitude", Double.NaN)
        if (lat.isNaN() || lon.isNaN()) return@runCatching null
        DeviceLocation(
            latitude = lat,
            longitude = lon,
            city = json.optString("city").trim(),
            district = json.optString("district").trim(),
            address = json.optString("address").trim(),
            updatedAt = json.optLong("updatedAt", 0L),
        )
    }.getOrNull()

    fun getLocation(forceRefresh: Boolean = false, now: Long = System.currentTimeMillis()): DeviceLocation? {
        val cached = cached()
        if (!forceRefresh && cached != null && now - cached.updatedAt in 0..CACHE_TTL_MS) return cached
        if (!LocationPermission.hasPermission(appContext)) return cached
        val location = readLocation() ?: return cached
        val geo = reverseGeocode(location.latitude, location.longitude)
        val result = DeviceLocation(
            latitude = location.latitude,
            longitude = location.longitude,
            city = geo?.city?.takeIf { it.isNotBlank() } ?: cached?.city.orEmpty(),
            district = geo?.district?.takeIf { it.isNotBlank() } ?: cached?.district.orEmpty(),
            address = geo?.address?.takeIf { it.isNotBlank() } ?: cached?.address.orEmpty(),
            updatedAt = now,
        )
        save(result)
        return result
    }

    @SuppressLint("MissingPermission")
    private fun readLocation(): Location? {
        val manager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = runCatching { manager.getProviders(true) }.getOrDefault(emptyList())
        val lastKnown = providers.mapNotNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }.filter { it.latitude != 0.0 || it.longitude != 0.0 }.maxByOrNull { it.time }
        val now = System.currentTimeMillis()
        if (lastKnown != null && lastKnown.time > 0L && now - lastKnown.time in 0..FRESH_LAST_KNOWN_MS) {
            return lastKnown
        }
        val preferred = listOfNotNull(
            LocationManager.NETWORK_PROVIDER,
            if (Build.VERSION.SDK_INT >= 31) LocationManager.FUSED_PROVIDER else null,
            LocationManager.GPS_PROVIDER,
        ).filter { it in providers }
        val deadline = SystemClock.elapsedRealtime() + TOTAL_LOCATION_TIMEOUT_MS
        for (provider in preferred) {
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0L) break
            val current = awaitCurrentLocation(manager, provider, minOf(PROVIDER_TIMEOUT_MS, remaining))
            if (current != null && (current.latitude != 0.0 || current.longitude != 0.0)) return current
        }
        return lastKnown
    }

    @SuppressLint("MissingPermission")
    private fun awaitCurrentLocation(manager: LocationManager, provider: String, timeoutMs: Long): Location? {
        val latch = CountDownLatch(1)
        val result = AtomicReference<Location?>()
        val executor = Executors.newSingleThreadExecutor()
        val cancellation = CancellationSignal()
        return try {
            manager.getCurrentLocation(provider, cancellation, executor) { location ->
                result.set(location)
                latch.countDown()
            }
            if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                cancellation.cancel()
                null
            } else {
                result.get()
            }
        } catch (failure: Throwable) {
            Log.w(TAG, "getCurrentLocation($provider) failed: ${failure.message}")
            null
        } finally {
            runCatching { cancellation.cancel() }
            executor.shutdownNow()
        }
    }

    private fun reverseGeocode(latitude: Double, longitude: Double): ReverseGeo? {
        if (!Geocoder.isPresent()) return null
        val addresses: List<Address>? = runCatching {
            @Suppress("DEPRECATION")
            Geocoder(appContext, Locale.getDefault()).getFromLocation(latitude, longitude, 1)
        }.onFailure { Log.w(TAG, "reverse geocode failed: ${it.message}") }.getOrNull()
        val address = addresses?.firstOrNull() ?: return null
        val city = listOf(address.locality, address.subAdminArea, address.adminArea)
            .firstNotNullOfOrNull { it?.trim()?.takeIf(String::isNotBlank) }
            .orEmpty()
            .removeSuffix("市")
        val district = listOf(address.subLocality, address.featureName)
            .firstNotNullOfOrNull { it?.trim()?.takeIf(String::isNotBlank) }
            .orEmpty()
        val fullAddress = listOf(
            address.adminArea, address.locality, address.subLocality,
            address.thoroughfare, address.subThoroughfare
        ).mapNotNull { it?.trim()?.takeIf(String::isNotBlank) }
            .distinct()
            .joinToString("")
        return ReverseGeo(city, district, fullAddress)
    }

    private fun save(location: DeviceLocation) {
        val json = JSONObject().apply {
            put("latitude", location.latitude)
            put("longitude", location.longitude)
            put("city", location.city)
            put("district", location.district)
            put("address", location.address)
            put("updatedAt", location.updatedAt)
        }
        prefs.edit().putString(KEY_LOCATION, json.toString()).apply()
    }

    private data class ReverseGeo(val city: String, val district: String, val address: String)

    companion object {
        private const val TAG = "HyperBrief-Location"
        private const val PREFS_NAME = "hyperbrief_location"
        private const val KEY_LOCATION = "current_location"
        private const val CACHE_TTL_MS = 15 * 60_000L
        private const val FRESH_LAST_KNOWN_MS = 10 * 60_000L
        private const val PROVIDER_TIMEOUT_MS = 4_000L
        private const val TOTAL_LOCATION_TIMEOUT_MS = 6_000L
    }
}
