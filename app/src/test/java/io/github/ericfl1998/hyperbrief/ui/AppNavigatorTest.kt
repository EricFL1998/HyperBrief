package io.github.ericfl1998.hyperbrief.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppNavigatorTest {
    @Test
    fun `meeting card id exposes calendar event id for detail page`() {
        assertEquals(12345L, AppNavigator.parseMeetingEventId("meeting_12345_1797576300000"))
        assertNull(AppNavigator.parseMeetingEventId("meeting_0_1797576300000")?.takeIf { it > 0 })
        assertNull(AppNavigator.parseMeetingEventId("meeting"))
    }
}
