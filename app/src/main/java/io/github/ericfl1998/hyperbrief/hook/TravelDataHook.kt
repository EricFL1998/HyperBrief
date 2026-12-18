package io.github.ericfl1998.hyperbrief.hook

import android.app.AndroidAppHelper
import android.app.Application
import android.app.Instrumentation
import io.github.ericfl1998.hyperbrief.data.source.PersonalAssistantDb
import io.github.ericfl1998.hyperbrief.data.source.TravelRowMapper
import io.github.ericfl1998.hyperbrief.data.source.TravelSnapshotCodec
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.util.concurrent.Executors

internal object TravelDataHook {
    private val executor = Executors.newSingleThreadExecutor()
    private var last: String? = null

    fun hook(loader: ClassLoader) {
        val callback = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (!param.hasThrowable()) refresh()
            }
        }
        val dao = XposedHelpers.findClassIfExists("com.miui.personalassistant.travelservice.datacenter.datasource.crgt.g", loader)
        if (dao != null) listOf("a", "b", "c", "d", "deleteAll").forEach { XposedBridge.hookAllMethods(dao, it, callback) }
        val manual = XposedHelpers.findClassIfExists(
            "com.miui.personalassistant.travelservice.datacenter.datasource.local.manual.ManualDataManager",
            loader
        )
        if (manual != null) {
            manual.declaredMethods.filterNot { it.isSynthetic }.forEach { method ->
                runCatching { XposedBridge.hookMethod(method, callback) }
            }
            XposedBridge.log("[HyperBrief-Hook] Manual travel database hooked")
        }
        XposedHelpers.findAndHookMethod(Instrumentation::class.java, "callApplicationOnCreate", Application::class.java, callback)
        XposedBridge.log("[HyperBrief-Hook] Personal assistant travel database hooked")
    }

    private fun refresh() {
        val context = AndroidAppHelper.currentApplication() ?: return
        executor.execute {
            runCatching {
                val db = PersonalAssistantDb(context.getDatabasePath("pa_travel.db").absolutePath)
                val rows = db.queryTravelRows() ?: return@execute
                val raw = TravelSnapshotCodec.encode(TravelRowMapper.selectActive(rows, System.currentTimeMillis()))
                if (raw == last) return@execute
                if (context.contentResolver.call(VoiceStateProvider.CONTENT_URI, VoiceStateProvider.METHOD_TRAVEL, raw, null)
                        ?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true) {
                    last = raw
                    XposedBridge.log("[HyperBrief-Hook] Personal assistant travel snapshot received (${rows.size} rows)")
                }
            }.onFailure { XposedBridge.log("[HyperBrief-Hook] Travel snapshot failed: ${it.message}") }
        }
    }
}
