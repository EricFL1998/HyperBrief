package io.github.ericfl1998.hyperbrief

import org.junit.Assert.assertEquals
import org.junit.Test

class SanityTest {
    @Test
    fun testProjectConfiguration() {
        assertEquals("io.github.ericfl1998.hyperbrief", BuildConfig.APPLICATION_ID)
    }
}
