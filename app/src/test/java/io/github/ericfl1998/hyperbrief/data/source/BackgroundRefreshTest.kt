package io.github.ericfl1998.hyperbrief.data.source

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.Context
import android.content.SharedPreferences
import io.mockk.*
import org.junit.After
import org.junit.Before
import org.junit.Test

class BackgroundRefreshTest {
    private val context = mockk<Context>(relaxed = true)
    private val scheduler = mockk<JobScheduler>(relaxed = true)
    private val job = mockk<JobInfo>()
    private val prefs = mockk<SharedPreferences>(relaxed = true)

    @Before
    fun setUp() {
        every { context.applicationContext } returns context
        every { context.getSystemService(JobScheduler::class.java) } returns scheduler
        every { context.packageName } returns "io.github.ericfl1998.hyperbrief"
        every { context.getSharedPreferences(BriefingPreferences.PREFS_NAME, Context.MODE_PRIVATE) } returns prefs
        every { prefs.getInt(BriefingPreferences.KEY_HOME_REFRESH_INTERVAL_MINUTES, 0) } returns 60
        every { job.intervalMillis } returns 60 * 60_000L
        every { scheduler.getPendingJob(any()) } returns null
        every { scheduler.schedule(any()) } returns JobScheduler.RESULT_SUCCESS
        mockkConstructor(JobInfo.Builder::class)
        every { anyConstructed<JobInfo.Builder>().setMinimumLatency(any()) } answers { self as JobInfo.Builder }
        every { anyConstructed<JobInfo.Builder>().setOverrideDeadline(any()) } answers { self as JobInfo.Builder }
        every { anyConstructed<JobInfo.Builder>().setPersisted(any()) } answers { self as JobInfo.Builder }
        every { anyConstructed<JobInfo.Builder>().setPeriodic(any<Long>(), any<Long>()) } answers { self as JobInfo.Builder }
        every { anyConstructed<JobInfo.Builder>().build() } returns job
    }

    @After
    fun tearDown() {
        unmockkConstructor(JobInfo.Builder::class)
    }

    @Test
    fun `passive event only ensures the unified periodic homepage job`() {
        AlarmRefreshTrigger.request(context, notify = false)
        verify { anyConstructed<JobInfo.Builder>().setPersisted(true) }
        verify { anyConstructed<JobInfo.Builder>().setPeriodic(60 * 60_000L, 10 * 60_000L) }
        verify { scheduler.schedule(job) }
    }

    @Test
    fun `homepage refresh interval follows the user setting in hours`() {
        every { prefs.getInt(BriefingPreferences.KEY_HOME_REFRESH_INTERVAL_MINUTES, 0) } returns 180
        AlarmRefreshTrigger.ensurePeriodic(context)
        verify { anyConstructed<JobInfo.Builder>().setPeriodic(3 * 60 * 60_000L, 10 * 60_000L) }
    }

    @Test
    fun `changing interval replaces the existing periodic job`() {
        every { scheduler.getPendingJob(5423) } returns job
        every { job.intervalMillis } returns 60 * 60_000L
        every { prefs.getInt(BriefingPreferences.KEY_HOME_REFRESH_INTERVAL_MINUTES, 0) } returns 120
        AlarmRefreshTrigger.ensurePeriodic(context)
        verify { scheduler.cancel(5423) }
        verify { anyConstructed<JobInfo.Builder>().setPeriodic(2 * 60 * 60_000L, 10 * 60_000L) }
        verify { scheduler.schedule(job) }
    }

    @Test
    fun `half hour homepage refresh interval is supported`() {
        every { prefs.getInt(BriefingPreferences.KEY_HOME_REFRESH_INTERVAL_MINUTES, 0) } returns 30
        AlarmRefreshTrigger.ensurePeriodic(context)
        verify { anyConstructed<JobInfo.Builder>().setPeriodic(30 * 60_000L, 7 * 60_000L + 30_000L) }
    }

    @Test
    fun `reminder is queued as persistent immediate job`() {
        AlarmRefreshTrigger.request(context)
        verify { scheduler.getPendingJob(5422) }
        verify { anyConstructed<JobInfo.Builder>().setPersisted(true) }
        verify { anyConstructed<JobInfo.Builder>().setMinimumLatency(0L) }
        verify { scheduler.schedule(job) }
    }

    @Test
    fun `periodic refresh uses a low frequency persistent job and avoids duplicate registration`() {
        AlarmRefreshTrigger.ensurePeriodic(context)
        every { scheduler.getPendingJob(5423) } returns job
        AlarmRefreshTrigger.ensurePeriodic(context)
        verify { anyConstructed<JobInfo.Builder>().setPeriodic(60 * 60_000L, 10 * 60_000L) }
        verify { anyConstructed<JobInfo.Builder>().setPersisted(true) }
        verify(exactly = 1) { scheduler.schedule(job) }
    }
}
