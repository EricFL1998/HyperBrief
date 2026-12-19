package io.github.ericfl1998.hyperbrief.data.source

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Bundle
import com.xiaomi.miot.DeviceInfo
import com.xiaomi.miot.service.ICallback
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import org.json.JSONArray
import org.json.JSONObject
import com.xiaomi.miot.service.IMiuiService

class MijiaServiceClient(private val context: Context) {
    @Volatile
    private var miuiService: IMiuiService? = null
    @Volatile
    private var isBound = false
    private var connectionCallback: ((IMiuiService) -> Unit)? = null

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            miuiService = IMiuiService.Stub.asInterface(service)
            isBound = true
            miuiService?.let { connectionCallback?.invoke(it) }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            miuiService = null
            isBound = false
        }
    }

    fun bindService(onConnected: ((IMiuiService) -> Unit)? = null): Boolean {
        if (isBound && miuiService != null) {
            onConnected?.invoke(miuiService!!)
            return true
        }
        connectionCallback = onConnected
        return try {
            val intent = Intent().apply {
                component = ComponentName(
                    "com.xiaomi.smarthome",
                    "com.xiaomi.smarthome.service.MiuiService"
                )
            }
            val bound = context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
            isBound = bound
            bound
        } catch (_: Throwable) {
            isBound = false
            false
        }
    }

    fun unbindService() {
        if (isBound) {
            try {
                context.unbindService(serviceConnection)
            } catch (_: Throwable) {
            } finally {
                isBound = false
                miuiService = null
                connectionCallback = null
            }
        }
    }

    suspend fun setDeviceOn(did: String, on: Boolean): Boolean {
        if (did.isBlank()) return false
        val service = miuiService ?: return false
        return awaitCallback { service.setDeviceOn(did, on, it) } != null
    }

    suspend fun getDeviceList(): String? {
        val service = miuiService ?: return null
        val result = awaitCallback { service.getDeviceList(it) } ?: return null
        return runCatching {
            result.classLoader = DeviceInfo::class.java.classLoader
            @Suppress("DEPRECATION")
            val devices = result.getParcelableArrayList<DeviceInfo>("device_infos") ?: return null
            JSONArray(devices.map { device ->
                JSONObject().apply {
                    put("did", device.did)
                    put("name", device.name)
                    put("model", device.model)
                    put("online", device.online)
                    if (device.subtitle.isNotBlank()) put("subtitle", device.subtitle)
                    bundleToJson(device.properties)?.let { put("properties", it) }
                }
            }).toString()
        }.getOrNull()
    }

    private fun bundleToJson(bundle: Bundle?): JSONObject? {
        if (bundle == null || bundle.isEmpty) return null
        val json = JSONObject()
        bundle.keySet().forEach { key ->
            @Suppress("DEPRECATION")
            val value = runCatching { bundle.get(key) }.getOrNull() ?: return@forEach
            val converted: Any = when (value) {
                is Bundle -> bundleToJson(value) ?: return@forEach
                is Array<*> -> JSONArray(value.map { it?.toString().orEmpty() })
                is Boolean, is Number, is String -> value
                else -> value.toString()
            }
            runCatching { json.put(key, converted) }
        }
        return json.takeIf { it.length() > 0 }
    }

    private suspend fun awaitCallback(request: (ICallback) -> Unit): Bundle? = withTimeoutOrNull(4_000L) {
        suspendCancellableCoroutine { continuation ->
            try {
                request(object : ICallback.Stub() {
                    override fun onSuccess(result: Bundle?) { if (continuation.isActive) continuation.resume(result ?: Bundle()) }
                    override fun onFailure(result: Bundle?) { if (continuation.isActive) continuation.resume(null) }
                })
            } catch (_: Exception) {
                if (continuation.isActive) continuation.resume(null)
            }
        }
    }

    fun isServiceConnected(): Boolean {
        return isBound && miuiService != null
    }
}

/**
 * 米家设备列表在界面层绑定成功后写入缓存，预排流水线（无界面进程）只读缓存，
 * 避免后台刷新时再去绑定一个无法及时回调的远程服务。
 */
class MijiaDeviceCache(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(deviceListJson: String?, executable: Boolean = true) {
        if (deviceListJson.isNullOrBlank()) return
        val merged = mergeDeviceLists(read(), deviceListJson) ?: deviceListJson
        prefs.edit().putString(KEY_DEVICE_LIST, merged).putBoolean("service_access", executable).apply()
    }

    /**
     * hook 回传的精简设备列表（did/name/model/online）与界面层缓存的完整设备列表合并，
     * 保留 subtitle/properties 等异常检测字段，同时更新在线状态。
     */
    private fun mergeDeviceLists(existingJson: String?, incomingJson: String): String? = runCatching {
        val incoming = JSONArray(incomingJson)
        val existing = existingJson?.let { JSONArray(it) }
        if (incoming.length() == 0) return null
        if (existing == null || existing.length() == 0) return incomingJson
        val existingByDid = mutableMapOf<String, JSONObject>()
        for (i in 0 until existing.length()) {
            val obj = existing.optJSONObject(i) ?: continue
            val did = obj.optString("did")
            if (did.isNotBlank()) existingByDid[did] = obj
        }
        val merged = JSONArray()
        for (i in 0 until incoming.length()) {
            val obj = incoming.optJSONObject(i) ?: continue
            val did = obj.optString("did")
            val base = existingByDid[did]?.let { JSONObject(it.toString()) } ?: JSONObject()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.opt(key)
                if (value != null && value != JSONObject.NULL && value.toString().isNotBlank()) {
                    base.put(key, value)
                }
            }
            merged.put(base)
        }
        merged.toString()
    }.getOrNull()

    fun read(): String? = prefs.getString(KEY_DEVICE_LIST, null)

    fun canExecute(): Boolean = prefs.getBoolean("service_access", false)

    fun resolveDeviceId(deviceName: String): String? = MijiaDeviceResolver.findDeviceId(read(), deviceName)

    /**
     * 记录每台设备首次发现离线的时间；设备恢复在线后清除记录，重新离线时重新计时。
     */
    fun reconcileOfflineStates(deviceListJson: String?, now: Long = System.currentTimeMillis()): Map<String, Long> = synchronized(prefs) {
        val states = MijiaAbnormalDetector.onlineStates(deviceListJson)
        val previous = runCatching { JSONObject(prefs.getString(KEY_OFFLINE_STATES, "{}") ?: "{}") }.getOrElse { JSONObject() }
        val updated = JSONObject()
        val result = mutableMapOf<String, Long>()
        states.forEach { state ->
            if (state.online == false) {
                val old = previous.optLong(state.key, 0L).takeIf { it > 0L && it <= now } ?: now
                updated.put(state.key, old)
                result[state.key] = old
            }
        }
        prefs.edit().putString(KEY_OFFLINE_STATES, updated.toString()).apply()
        result
    }

    companion object {
        const val PREFS_NAME = "hyperbrief_mijia_cache"
        const val KEY_DEVICE_LIST = "device_list"
        const val KEY_OFFLINE_STATES = "offline_states"
    }
}
