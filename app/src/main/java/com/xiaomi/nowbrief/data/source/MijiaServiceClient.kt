package com.xiaomi.nowbrief.data.source

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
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

    fun setDeviceOn(did: String, on: Boolean): Boolean {
        val service = miuiService ?: return false
        return try {
            service.setDeviceOn(did, on)
        } catch (_: Throwable) {
            false
        }
    }

    fun isServiceConnected(): Boolean {
        return isBound && miuiService != null
    }
}
