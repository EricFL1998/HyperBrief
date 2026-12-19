package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 主动轮询 My BMW：通过 root 强制运行它自己的 WorkManager 周期任务
 * （ApiDataUpdateWorker，900 秒、联网条件），让 My BMW 后台拉一次云端车辆状态。
 * Hook 收到新状态后会写入缓存文件，随后再触发一次 HyperBrief 的被动刷新读取新数据。
 */
internal object BmwJobScheduler {
    private const val PREFS_NAME = "hyperbrief_bmw_refresh"
    private const val KEY_LAST_TRIGGER = "last_trigger"
    private const val MIN_TRIGGER_INTERVAL_MS = 5 * 60_000L
    private const val FOLLOW_UP_DELAY_MS = 25_000L
    private val JOB_HEADER = Regex("""JOB #u\d+a\d+/(\d+): [0-9a-fA-F]+ ([^/]+)/androidx\.work\.impl\.background\.systemjob\.SystemJobService""")
    private val running = AtomicBoolean(false)

    fun triggerIfDue(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST_TRIGGER, 0L)
        if (now - last in 0 until MIN_TRIGGER_INTERVAL_MS) return false
        val packageName = CarProvider.BMW.packages.firstOrNull {
            ServiceProviderDetector.isInstalled(context, listOf(it))
        } ?: return false
        prefs.edit().putLong(KEY_LAST_TRIGGER, now).apply()
        if (!running.compareAndSet(false, true)) return true
        Thread({
            try {
                val dump = RootFileAccess.run(
                    "dumpsys jobscheduler",
                    timeoutMs = 6_000L,
                    maxBytes = 12 * 1024 * 1024
                )?.toString(Charsets.UTF_8) ?: return@Thread
                val jobId = findPeriodicNetworkJob(dump, packageName) ?: return@Thread
                RootFileAccess.run(
                    "cmd jobscheduler run -f -u 0 $packageName $jobId",
                    timeoutMs = 5_000L
                )
                AlarmRefreshTrigger.scheduleCarRefresh(context, FOLLOW_UP_DELAY_MS)
            } finally {
                running.set(false)
            }
        }, "HyperBrief-BmwTrigger").apply { isDaemon = true }.start()
        return true
    }

    /** 从 dumpsys jobscheduler 文本中找到 My BMW 的 WorkManager 联网周期任务 ID。 */
    internal fun findPeriodicNetworkJob(dump: String, packageName: String): Int? {
        var currentId: Int? = null
        var periodic = false
        var networked = false

        fun matchesCurrent(): Boolean = currentId != null && periodic && networked

        for (line in dump.lineSequence()) {
            val header = JOB_HEADER.find(line)
            if (header != null) {
                if (matchesCurrent()) return currentId
                currentId = if (header.groupValues[2] == packageName) {
                    header.groupValues[1].toIntOrNull()
                } else null
                periodic = false
                networked = false
                continue
            }
            if (currentId == null) continue
            if (line.contains("EXTRA_IS_PERIODIC=true")) periodic = true
            if (line.contains("Network type:")) networked = true
        }
        return if (matchesCurrent()) currentId else null
    }
}
