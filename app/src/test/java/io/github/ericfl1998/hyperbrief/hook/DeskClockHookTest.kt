package io.github.ericfl1998.hyperbrief.hook

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeskClockHookTest {

    @Test
    fun `小米时钟的关闭闹钟广播都能被识别`() {
        assertTrue(AlarmActionMatcher.isDismissAction("action.alarm_cancel"))
        assertTrue(AlarmActionMatcher.isDismissAction("action.alarm_dismiss"))
        assertTrue(AlarmActionMatcher.isDismissAction("action.alarm_snooze_sub_back_screen"))
        assertTrue(AlarmActionMatcher.isDismissAction("android.intent.action.DISMISS_ALARM"))
    }

    @Test
    fun `无关广播不会被误触发`() {
        assertFalse(AlarmActionMatcher.isDismissAction("android.intent.action.TIME_SET"))
        assertFalse(AlarmActionMatcher.isDismissAction(null))
        assertFalse(AlarmActionMatcher.isDismissAction("action.alarm_set"))
    }
}
