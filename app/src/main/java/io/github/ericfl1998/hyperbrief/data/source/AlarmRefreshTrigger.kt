package io.github.ericfl1998.hyperbrief.data.source

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.util.Log

internal object AlarmRefreshTrigger {
    const val PASSIVE_JOB_ID = 5421
    const val REMINDER_JOB_ID = 5422
    const val PERIODIC_JOB_ID = 5423
    const val CAR_REFRESH_JOB_ID = 5424
    const val CAR_WAKE_JOB_ID = 5425
    private const val PERIOD_MS = 30 * 60_000L
    private const val CAR_WAKE_PERIOD_MS = 60 * 60_000L
    private const val CAR_WAKE_FLEX_MS = 15 * 60_000L
    private const val PASSIVE_INTERVAL_MS = 120_000L
    private var lastPassiveRefresh = 0L
    private val running = mutableSetOf<Int>()
    private val dirty = mutableSetOf<Int>()

    @Synchronized
    fun ensurePeriodic(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        if (scheduler.getPendingJob(PERIODIC_JOB_ID) != null) return
        schedule(scheduler, builder(context, PERIODIC_JOB_ID)
            .setPeriodic(PERIOD_MS, 10 * 60_000L)
            .build())
    }

    @Synchronized
    fun ensureCarWake(context: Context) {
        val appContext = context.applicationContext ?: context
        val scheduler = appContext.getSystemService(JobScheduler::class.java) ?: return
        val prefs = BriefingPreferences(appContext)
        val hasProviders = prefs.carProviders.any { ServiceProviderDetector.isInstalled(appContext, it.packages) }
        if (!prefs.carAutoWakeEnabled || !hasProviders) {
            scheduler.cancel(CAR_WAKE_JOB_ID)
            return
        }
        if (scheduler.getPendingJob(CAR_WAKE_JOB_ID) != null) return
        schedule(scheduler, builder(appContext, CAR_WAKE_JOB_ID)
            .setPeriodic(CAR_WAKE_PERIOD_MS, CAR_WAKE_FLEX_MS)
            .build())
    }

    @Synchronized
    fun request(context: Context, notify: Boolean = true) {
        val appContext = context.applicationContext ?: context
        val id = if (notify) REMINDER_JOB_ID else PASSIVE_JOB_ID
        if (id in running) {
            dirty.add(id)
            return
        }
        val scheduler = appContext.getSystemService(JobScheduler::class.java) ?: return
        if (scheduler.getPendingJob(id) != null) return
        scheduleRefresh(appContext, scheduler, id)
    }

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

    private fun scheduleRefresh(context: Context, scheduler: JobScheduler, id: Int) {
        val notify = id == REMINDER_JOB_ID
        val wait = if (notify) 0L else maxOf(3_000L, lastPassiveRefresh + PASSIVE_INTERVAL_MS - SystemClock.elapsedRealtime())
        schedule(scheduler, builder(context, id)
            .setMinimumLatency(wait)
            .setOverrideDeadline(wait + if (notify) 5_000L else 120_000L)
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
        if (id != REMINDER_JOB_ID) lastPassiveRefresh = SystemClock.elapsedRealtime()
    }

    @Synchronized
    fun finished(context: Context, id: Int, retry: Boolean) {
        running.remove(id)
        if (dirty.remove(id) && !retry && id != PERIODIC_JOB_ID) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            scheduleRefresh(context, scheduler, id)
        }
    }
}
