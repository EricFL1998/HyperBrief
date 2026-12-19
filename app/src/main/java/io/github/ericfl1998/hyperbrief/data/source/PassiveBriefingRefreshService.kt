package io.github.ericfl1998.hyperbrief.data.source

import android.app.job.JobParameters
import android.app.job.JobService
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PassiveBriefingRefreshService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val active = mutableMapOf<Int, Job>()
    private val refreshLock = Mutex()

    override fun onStartJob(params: JobParameters): Boolean {
        val id = params.jobId
        AlarmRefreshTrigger.started(id)
        active[id] = scope.launch {
            var retry = false
            try {
                if (BriefingForegroundState.isForeground) {
                    Log.i("HyperBrief-Refresh", "Skip refresh job $id: briefing UI is in foreground")
                } else {
                    refreshLock.withLock {
                        if (id == AlarmRefreshTrigger.CAR_WAKE_JOB_ID) {
                            val woken = CarAppWakeManager(applicationContext).wakeAllAndKill()
                            Log.i("HyperBrief-Refresh", "Car wake job woke $woken apps")
                        }
                        RecommendationFeedbackStore(applicationContext).consolidateIfDue()
                        BriefingRepository(applicationContext).refreshBriefing(notify = id == AlarmRefreshTrigger.REMINDER_JOB_ID)
                    }
                    Log.i("HyperBrief-Refresh", "Refresh job $id completed")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                retry = true
                Log.w("HyperBrief-Refresh", "Refresh job $id failed", failure)
            } finally {
                if (active[id] == coroutineContext[Job]) {
                    active.remove(id)
                    jobFinished(params, retry)
                    AlarmRefreshTrigger.finished(applicationContext, id, retry)
                }
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        val id = params.jobId
        active.remove(id)?.cancel()
        AlarmRefreshTrigger.finished(applicationContext, id, retry = true)
        return true
    }

    override fun onDestroy() {
        active.keys.toList().forEach { AlarmRefreshTrigger.finished(applicationContext, it, retry = true) }
        active.clear()
        scope.cancel()
        super.onDestroy()
    }
}
