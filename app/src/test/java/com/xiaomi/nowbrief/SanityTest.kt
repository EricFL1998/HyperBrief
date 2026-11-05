package com.xiaomi.nowbrief

import org.junit.Assert.assertEquals
import org.junit.Test

class SanityTest {
    @Test
    fun testProjectConfiguration() {
        assertEquals("com.xiaomi.nowbrief", BuildConfig.APPLICATION_ID)
    }
}
