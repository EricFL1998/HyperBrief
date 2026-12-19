package io.github.ericfl1998.hyperbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun `version comparison handles prefixes and numeric segments`() {
        assertTrue(InfoVersion.isNewer("1.0.10", "1.0.9"))
        assertTrue(InfoVersion.isNewer("v1.1.0", "1.0.5"))
        assertFalse(InfoVersion.isNewer("1.0.5", "v1.0.5"))
        assertFalse(InfoVersion.isNewer("1.0.4", "1.0.5"))
        assertEquals(0, InfoVersion.compare("v2.0", "2.0.0"))
    }

    @Test
    fun `release json is parsed and only newer versions are returned`() {
        val raw = """{"tag_name":"v1.0.6","html_url":"https://github.com/EricFL1998/HyperBrief/releases/tag/v1.0.6","body":"修复问题","published_at":"2026-12-19T00:00:00Z"}"""
        val info = UpdateChecker.parseLatestRelease(raw, "1.0.5")
        assertNotNull(info)
        assertEquals("1.0.6", info?.versionName)
        assertEquals("修复问题", info?.notes)
        assertNull(UpdateChecker.parseLatestRelease(raw, "1.0.6"))
        assertNull(UpdateChecker.parseLatestRelease("not-json", "1.0.5"))
    }

    @Test
    fun `stress values are parsed from json and plain numeric health records`() {
        assertEquals(72, parseStressValue("""{"avgStress":72,"maxStress":90}"""))
        assertEquals(45, parseStressValue("""{"avg_pressure":"45"}"""))
        assertEquals(63, parseStressValue("压力 63 分"))
        assertNull(parseStressValue("压力 150"))
        assertNull(parseStressValue(""))
    }
}
