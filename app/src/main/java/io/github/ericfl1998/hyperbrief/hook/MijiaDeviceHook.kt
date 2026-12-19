package io.github.ericfl1998.hyperbrief.hook

import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

internal object MijiaDeviceHook {
    private val executor = Executors.newSingleThreadExecutor()
    private var last: String? = null

    fun hook(loader: ClassLoader) {
        val task = Lx.findClass("_m_j.cb6", loader) ?: return
        Lx.hookAfterAllMethods(task, "OooO00o") { chain, _ ->
            val rows = chain.getArg(0) as? List<*> ?: return@hookAfterAllMethods
            val devices = rows.mapNotNull { row ->
                runCatching {
                    val device = Lx.getObjectField(row as Any, "OooOoO0") ?: return@runCatching null
                    val id = Lx.callMethod(device, "getDid") as? String ?: return@runCatching null
                    val name = Lx.callMethod(device, "getName") as? String ?: return@runCatching null
                    if (id.isBlank() || name.isBlank()) return@runCatching null
                    JSONObject().put("did", id).put("name", name).apply {
                        (runCatching { Lx.getObjectField(device, "model") as? String }.getOrNull()
                            ?: runCatching { Lx.callMethod(device, "getModel") as? String }.getOrNull())
                            ?.takeIf { it.isNotBlank() }?.let { put("model", it) }
                        (runCatching { Lx.getObjectField(device, "isOnline") as? Boolean }.getOrNull()
                            ?: runCatching { Lx.callMethod(device, "isOnlineAdvance") as? Boolean }.getOrNull())
                            ?.let { put("online", it) }
                    }
                }.getOrNull()
            }.distinctBy { it.optString("did") }
            if (devices.isEmpty()) return@hookAfterAllMethods
            val context = Lx.currentApplication() ?: return@hookAfterAllMethods
            val raw = JSONArray(devices).toString()
            executor.execute {
                if (raw == last) return@execute
                runCatching {
                    if (context.contentResolver.call(VoiceStateProvider.CONTENT_URI, VoiceStateProvider.METHOD_MIJIA_DEVICES, raw, null)
                            ?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true) {
                        last = raw
                        Lx.log("[HyperBrief-Hook] Mijia device list received (${devices.size})")
                    }
                }
            }
        }
        Lx.log("[HyperBrief-Hook] Mijia device list hooked")
    }
}
