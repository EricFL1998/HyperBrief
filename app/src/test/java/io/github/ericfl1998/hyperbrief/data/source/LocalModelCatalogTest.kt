package io.github.ericfl1998.hyperbrief.data.source

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LocalModelCatalogTest {

    @Test
    fun `filters non-model repository files`() {
        assertTrue(LocalModelCatalog.shouldDownloadFile("config.json"))
        assertTrue(LocalModelCatalog.shouldDownloadFile("llm.mnn"))
        assertTrue(LocalModelCatalog.shouldDownloadFile("llm.mnn.weight"))
        assertTrue(LocalModelCatalog.shouldDownloadFile("tokenizer.txt"))
        assertFalse(LocalModelCatalog.shouldDownloadFile("README.md"))
        assertFalse(LocalModelCatalog.shouldDownloadFile(".gitattributes"))
        assertFalse(LocalModelCatalog.shouldDownloadFile("preview.png"))
        assertFalse(LocalModelCatalog.shouldDownloadFile("../secret"))
    }

    @Test
    fun `validates MNN model directory layout`() {
        val dir = Files.createTempDirectory("mnn-model-test").toFile()
        try {
            assertFalse(LocalModelCatalog.isModelDirValid(dir))
            File(dir, "config.json").writeText("{\"llm_model\":\"llm.mnn\"}")
            assertFalse(LocalModelCatalog.isModelDirValid(dir))
            File(dir, "llm.mnn").writeBytes(ByteArray(2048) { 1 })
            assertTrue(LocalModelCatalog.isModelDirValid(dir))
            File(dir, LocalModelCatalog.MARKER_INCOMPLETE).writeText("")
            assertFalse(LocalModelCatalog.isModelDirValid(dir))
        } finally {
            LocalModelCatalog.deleteRecursively(dir)
        }
    }

    @Test
    fun `formats download sizes`() {
        assertTrue(LocalModelCatalog.formatBytes(1_271_728_585L).contains("GB"))
        assertTrue(LocalModelCatalog.formatBytes(512_000L).contains("KB"))
    }
}
