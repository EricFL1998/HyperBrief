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
            JSONArray(devices.map { JSONObject().put("did", it.did).put("name", it.name) }).toString()
        }.getOrNull()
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
        prefs.edit().putString(KEY_DEVICE_LIST, deviceListJson).putBoolean("service_access", executable).apply()
    }

    fun read(): String? = prefs.getString(KEY_DEVICE_LIST, null)

    fun canExecute(): Boolean = prefs.getBoolean("service_access", false)

    fun resolveDeviceId(deviceName: String): String? = MijiaDeviceResolver.findDeviceId(read(), deviceName)

    companion object {
        const val PREFS_NAME = "hyperbrief_mijia_cache"
        const val KEY_DEVICE_LIST = "device_list"
    }
}
