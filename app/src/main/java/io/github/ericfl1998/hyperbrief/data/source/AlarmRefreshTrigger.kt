package io.github.ericfl1998.hyperbrief.data.source

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.util.Log

/**
 * 主页简报刷新统一调度：
 * - 主页自动刷新只由周期任务驱动，间隔来自设置里的「主页刷新间隔」（默认 1 小时）。
 * - 数据源变化只更新各自的缓存，不立即重算主页；下次周期刷新或下拉刷新时生效。
 * - 提醒/闹钟等通知类触发的即时刷新仍走 REMINDER_JOB_ID，独立于主页周期设置。
 */
internal object AlarmRefreshTrigger {
    const val PASSIVE_JOB_ID = 5421
    const val REMINDER_JOB_ID = 5422
    const val PERIODIC_JOB_ID = 5423
    const val CAR_REFRESH_JOB_ID = 5424
    private const val LEGACY_CAR_WAKE_JOB_ID = 5425
    private const val MIN_PERIOD_FLEX_MS = 10 * 60_000L
    private val running = mutableSetOf<Int>()
    private val dirty = mutableSetOf<Int>()

    @Synchronized
    fun ensurePeriodic(context: Context) {
        val appContext = context.applicationContext ?: context
        val scheduler = appContext.getSystemService(JobScheduler::class.java) ?: return
        scheduler.cancel(LEGACY_CAR_WAKE_JOB_ID)
        scheduler.cancel(PASSIVE_JOB_ID)
        val interval = homeRefreshIntervalMs(appContext)
        val existing = scheduler.getPendingJob(PERIODIC_JOB_ID)
        if (existing != null && existing.intervalMillis == interval) return
        if (existing != null) scheduler.cancel(PERIODIC_JOB_ID)
        val flex = minOf(MIN_PERIOD_FLEX_MS, interval / 4).coerceAtLeast(5 * 60_000L)
        schedule(scheduler, builder(appContext, PERIODIC_JOB_ID)
            .setPeriodic(interval, flex)
            .build())
    }

    @Synchronized
    fun rescheduleHomeRefresh(context: Context) {
        val appContext = context.applicationContext ?: context
        val scheduler = appContext.getSystemService(JobScheduler::class.java) ?: return
        scheduler.cancel(PERIODIC_JOB_ID)
        ensurePeriodic(appContext)
    }

    @Synchronized
    fun request(context: Context, notify: Boolean = true) {
        val appContext = context.applicationContext ?: context
        if (!notify) {
            ensurePeriodic(appContext)
            return
        }
        val id = REMINDER_JOB_ID
        if (id in running) {
            dirty.add(id)
            return
        }
        val scheduler = appContext.getSystemService(JobScheduler::class.java) ?: return
        if (scheduler.getPendingJob(id) != null) return
        schedule(scheduler, builder(appContext, id)
            .setMinimumLatency(0L)
            .setOverrideDeadline(5_000L)
            .build())
    }

    fun homeRefreshIntervalMs(context: Context): Long =
        BriefingPreferences(context).homeRefreshIntervalMinutes.toLong() * 60_000L

    @Synchronized
    fun scheduleCarRefresh(context: Context, delayMs: Long) {
        val appContext = context.applicationContext ?: context
        val scheduler = appContext.getSystemService(JobScheduler::class.java) ?: return
        if (scheduler.getPendingJob(CAR_REFRESH_JOB_ID) != null) return
        schedule(scheduler, builder(appContext, CAR_REFRESH_JOB_ID)
            .setMinimumLatency(delayMs.coerceAtLeast(1_000L))
            .setOverrideDeadline(delayMs + 20_000L)
            .build())
    }

    private fun builder(context: Context, id: Int): JobInfo.Builder =
        JobInfo.Builder(id, ComponentName(context, PassiveBriefingRefreshService::class.java)).setPersisted(true)

    private fun schedule(scheduler: JobScheduler, job: JobInfo) {
        if (scheduler.schedule(job) != JobScheduler.RESULT_SUCCESS) {
            Log.w("HyperBrief-Refresh", "Unable to schedule refresh job ${job.id}")
        }
    }

    @Synchronized
    fun started(id: Int) {
        running.add(id)
        dirty.remove(id)
    }

    @Synchronized
    fun finished(context: Context, id: Int, retry: Boolean) {
        running.remove(id)
        if (dirty.remove(id) && !retry && id == REMINDER_JOB_ID) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (scheduler.getPendingJob(id) == null) {
                schedule(scheduler, builder(context, id)
                    .setMinimumLatency(0L)
                    .setOverrideDeadline(5_000L)
                    .build())
            }
        }
    }
}
