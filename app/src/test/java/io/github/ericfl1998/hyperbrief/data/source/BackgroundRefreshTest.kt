package io.github.ericfl1998.hyperbrief.data.source

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.Context
import io.mockk.*
import org.junit.After
import org.junit.Before
import org.junit.Test

class BackgroundRefreshTest {
    private val context = mockk<Context>(relaxed = true)
    private val scheduler = mockk<JobScheduler>(relaxed = true)
    private val job = mockk<JobInfo>()

    @Before
    fun setUp() {
        every { context.applicationContext } returns context
        every { context.getSystemService(JobScheduler::class.java) } returns scheduler
        every { context.packageName } returns "io.github.ericfl1998.hyperbrief"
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
    fun `passive refresh is persisted by the system across process death`() {
        AlarmRefreshTrigger.request(context, notify = false)
        verify { anyConstructed<JobInfo.Builder>().setPersisted(true) }
        verify { scheduler.schedule(job) }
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
        verify { anyConstructed<JobInfo.Builder>().setPeriodic(30 * 60_000L, 10 * 60_000L) }
        verify { anyConstructed<JobInfo.Builder>().setPersisted(true) }
        verify(exactly = 1) { scheduler.schedule(job) }
    }
}
