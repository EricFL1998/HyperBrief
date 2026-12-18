package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalModelBackendTest {
    @Test
    fun `MiMo uses the installed compatible adapter with Qwen as local fallback`() {
        val routes = LocalModelBackend.candidates(1000L, 0L)
        val expected = if (BuildConfig.QWEN_ONLY) listOf("vlm") else listOf("mimo_lora_offline_xiaoai", "vlm")
        assertEquals(expected, routes.map { it.api })
    }

    @Test
    fun `after a failed or interrupted MiMo load only Qwen is tried during cooldown`() {
        assertEquals(listOf(LocalModelBackend.VLM), LocalModelBackend.candidates(1000L, 2000L))
        val expected = if (BuildConfig.QWEN_ONLY) LocalModelBackend.VLM else LocalModelBackend.MIMO
        assertEquals(expected, LocalModelBackend.candidates(2000L, 2000L).first())
        assertEquals(expected, LocalModelBackend.fromApi("mimo_lora_offline_xiaoai"))
    }

    @Test
    fun `Qwen preference never attempts MiMo even with enough memory`() {
        val routes = LocalModelBackend.candidates(1000L, 0L, preferred = LocalModelBackend.VLM)
        assertEquals(listOf(LocalModelBackend.VLM), routes)
    }

    @Test
    fun `turning off the local engine routes exclusively to XiaoAi cloud`() {
        val routes = LocalModelBackend.candidates(1000L, 0L, lowMemory = true, localEnabled = false)
        assertEquals(listOf("xiaoai_cloud"), routes.map { it.api })
        assertEquals("xiaoai_cloud", LocalModelBackend.fromApi("xiaoai_cloud").api)
    }

    @Test
    fun `low available memory avoids another heavy MiMo initialization`() {
        assertEquals(listOf(LocalModelBackend.VLM), LocalModelBackend.candidates(1000L, 0L, lowMemory = true))
    }
}
