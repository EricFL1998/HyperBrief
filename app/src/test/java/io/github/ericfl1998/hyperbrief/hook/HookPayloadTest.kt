package io.github.ericfl1998.hyperbrief.hook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HookPayloadTest {

    @Test
    fun `HyperMind 只保留含设备动作的意图文本`() {
        val payload = HyperMindPayload.fromColumns(
            listOf(
                mapOf("title" to "关闭客厅的电脑", "desc" to "已待机 7 小时"),
                mapOf("noise" to "")
            )
        )
        assertEquals("关闭客厅的电脑；已待机 7 小时", payload)
    }

    @Test
    fun `HyperMind 过滤无设备动作的噪声`() {
        assertNull(HyperMindPayload.fromColumns(listOf(mapOf("title" to "今天天气不错"))))
        assertNull(HyperMindPayload.normalize(""))
        assertNull(HyperMindPayload.normalize(null))
    }

    @Test
    fun `HyperMind 超长文本被截断`() {
        val long = "关闭" + "很长的描述".repeat(100)
        assertEquals(300, HyperMindPayload.normalize(long)?.length)
    }

    @Test
    fun `高德通勤只接受含耗时或路况关键词的文本`() {
        assertEquals(
            "预计 28 分钟 · 四环主路 · 缓行",
            CommutePayload.extract("预计 28 分钟 · 四环主路 · 缓行")
        )
        assertNull(CommutePayload.extract("高德地图已启动"))
        assertNull(CommutePayload.extract(null))
    }

    @Test
    fun `高德通勤支持数组与字符串`() {
        assertEquals(
            "12 公里，畅通",
            CommutePayload.extractFromAny(arrayOf("无关", "12 公里，畅通"))
        )
        assertEquals("预计 30 分钟", CommutePayload.extractFromAny("预计 30 分钟"))
    }
}
