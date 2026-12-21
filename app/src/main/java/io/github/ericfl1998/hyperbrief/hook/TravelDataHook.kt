package io.github.ericfl1998.hyperbrief.hook

import android.app.Application
import android.app.Instrumentation
import io.github.ericfl1998.hyperbrief.data.source.PersonalAssistantDb
import io.github.ericfl1998.hyperbrief.data.source.TravelRowMapper
import io.github.ericfl1998.hyperbrief.data.source.TravelSnapshotCodec
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import io.github.libxposed.api.XposedInterface.Chain
import java.util.concurrent.Executors

internal object TravelDataHook {
    private val executor = Executors.newSingleThreadExecutor()
    private var last: String? = null

    fun hook(loader: ClassLoader) {
        val refreshHook: (Chain) -> Any? = { chain ->
            val result = chain.proceed()
            refresh()
            result
        }
        val dao = Lx.findClass("com.miui.personalassistant.travelservice.datacenter.datasource.crgt.g", loader)
        if (dao != null) listOf("a", "b", "c", "d", "deleteAll").forEach { Lx.hookAllMethods(dao, it, refreshHook) }
        val manual = Lx.findClass(
            "com.miui.personalassistant.travelservice.datacenter.datasource.local.manual.ManualDataManager",
            loader
        )
        if (manual != null) {
            manual.declaredMethods.filterNot { it.isSynthetic }.forEach { method ->
                runCatching { Lx.hook(method, interceptor = refreshHook) }
            }
            Lx.log("[HyperBrief-Hook] Manual travel database hooked")
        }
        Lx.findMethod(Instrumentation::class.java, "callApplicationOnCreate", Application::class.java)
            ?.let { Lx.hook(it, interceptor = refreshHook) }
        Lx.log("[HyperBrief-Hook] Personal assistant travel database hooked")
    }

    private fun refresh() {
        val context = Lx.currentApplication() ?: return
        executor.execute {
            runCatching {
                val db = PersonalAssistantDb(context.getDatabasePath("pa_travel.db").absolutePath)
                val rows = db.queryTravelRows() ?: return@execute
                val raw = TravelSnapshotCodec.encode(TravelRowMapper.selectActiveList(rows, System.currentTimeMillis()))
                if (raw == last) return@execute
                if (context.contentResolver.call(VoiceStateProvider.CONTENT_URI, VoiceStateProvider.METHOD_TRAVEL, raw, null)
                        ?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true) {
                    last = raw
                    Lx.log("[HyperBrief-Hook] Personal assistant travel snapshot received (${rows.size} rows)")
                }
            }.onFailure { Lx.log("[HyperBrief-Hook] Travel snapshot failed: ${it.message}") }
        }
    }
}
