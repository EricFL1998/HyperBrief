package io.github.ericfl1998.hyperbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BmwJobSchedulerTest {
    private val pkg = "de.bmw.connected.mobile20.cn"

    @Test
    fun `finds the periodic network workmanager job for my bmw`() {
        val dump = """
              JOB #u0a365/1: 6156d6a $pkg/androidx.work.impl.background.systemjob.SystemJobService
                Source: uid=u0a365 user=0 pkg=$pkg
                Extras: {EXTRA_WORK_SPEC_ID=05e084af, EXTRA_IS_PERIODIC=false}
                Required constraints: CHARGING
              JOB #u0a365/130: 2385071 $pkg/androidx.work.impl.background.systemjob.SystemJobService
                Source: uid=u0a365 user=0 pkg=$pkg
                Extras: {EXTRA_WORK_SPEC_ID=d9ef90e8, EXTRA_IS_PERIODIC=true}
                Network type: NetworkRequest [ NONE id=0, [ Capabilities: INTERNET&VALIDATED ] ]
              JOB #u0a387/5: abcdef $pkg.something/androidx.work.impl.background.systemjob.SystemJobService
                Extras: {EXTRA_IS_PERIODIC=true}
                Network type: NetworkRequest
        """.trimIndent()
        assertEquals(130, BmwJobScheduler.findPeriodicNetworkJob(dump, pkg))
    }

    @Test
    fun `returns null when the periodic network job is absent`() {
        val dump = """
              JOB #u0a365/1: 6156d6a $pkg/androidx.work.impl.background.systemjob.SystemJobService
                Extras: {EXTRA_IS_PERIODIC=false}
                Required constraints: CHARGING
        """.trimIndent()
        assertNull(BmwJobScheduler.findPeriodicNetworkJob(dump, pkg))
    }
}
