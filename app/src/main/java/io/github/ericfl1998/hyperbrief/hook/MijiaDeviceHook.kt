package io.github.ericfl1998.hyperbrief.hook

import android.app.AndroidAppHelper
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

internal object MijiaDeviceHook {
    private val executor = Executors.newSingleThreadExecutor()
    private var last: String? = null

    fun hook(loader: ClassLoader) {
        val task = XposedHelpers.findClassIfExists("_m_j.cb6", loader) ?: return
        XposedBridge.hookAllMethods(task, "OooO00o", object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.hasThrowable()) return
                val rows = param.args.firstOrNull() as? List<*> ?: return
                val devices = rows.mapNotNull { row ->
                    runCatching {
                        val device = XposedHelpers.getObjectField(row, "OooOoO0") ?: return@runCatching null
                        val id = XposedHelpers.callMethod(device, "getDid") as? String ?: return@runCatching null
                        val name = XposedHelpers.callMethod(device, "getName") as? String ?: return@runCatching null
                        if (id.isBlank() || name.isBlank()) null else JSONObject().put("did", id).put("name", name)
                    }.getOrNull()
                }.distinctBy { it.optString("did") }
                if (devices.isEmpty()) return
                val context = AndroidAppHelper.currentApplication() ?: return
                val raw = JSONArray(devices).toString()
                executor.execute {
                    if (raw == last) return@execute
                    runCatching {
                        if (context.contentResolver.call(VoiceStateProvider.CONTENT_URI, VoiceStateProvider.METHOD_MIJIA_DEVICES, raw, null)
                                ?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true) {
                            last = raw
                            XposedBridge.log("[HyperBrief-Hook] Mijia device list received (${devices.size})")
                        }
                    }
                }
            }
        })
        XposedBridge.log("[HyperBrief-Hook] Mijia device list hooked")
    }
}
