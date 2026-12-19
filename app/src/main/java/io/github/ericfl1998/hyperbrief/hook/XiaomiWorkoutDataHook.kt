package io.github.ericfl1998.hyperbrief.hook

import android.app.Application
import android.app.Instrumentation
import android.os.Handler
import android.os.Looper
import io.github.ericfl1998.hyperbrief.data.source.HealthDbHelper
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import java.util.concurrent.Executors

/**
 * 在小米运动健康进程内读取最近一次运动记录（sport_report），
 * 推送到 HyperBrief 作为简报场景信号。
 */
internal object XiaomiWorkoutDataHook {
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "HyperBrief-WorkoutBridge").apply { isDaemon = true }
    }
    @Volatile
    private var lastReadAt = 0L

    fun hook(loader: ClassLoader) {
        val method = Lx.findMethod(Instrumentation::class.java, "callApplicationOnCreate", Application::class.java)
            ?: return
        Lx.hook(method) { chain ->
            val result = chain.proceed()
            val app = chain.args.firstOrNull() as? Application
            if (app != null) {
                Handler(Looper.getMainLooper()).postDelayed({ pushLatest() }, 3_000L)
            }
            result
        }
        Lx.log("[HyperBrief-Hook] Xiaomi workout hook installed")
    }

    fun pushLatest() {
        val now = System.currentTimeMillis()
        if (now - lastReadAt < 10 * 60_000L) return
        lastReadAt = now
        executor.execute {
            runCatching {
                val record = HealthDbHelper().readLatestWorkout(now) ?: return@runCatching
                HealthWidgetBridge.pushWorkout(record, HealthProvider.XIAOMI.key)
            }.onFailure { Lx.log("[HyperBrief-Hook] Xiaomi workout read failed: ${it.message}") }
        }
    }
}
