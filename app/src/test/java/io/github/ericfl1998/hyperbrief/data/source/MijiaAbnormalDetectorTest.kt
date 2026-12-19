package io.github.ericfl1998.hyperbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MijiaAbnormalDetectorTest {
    private val now = 1_800_000_000_000L

    @Test
    fun `正常设备和普通米家建议不会生成异常提醒`() {
        val devices = """[{"did":"d1","name":"客厅空调","online":true,"subtitle":"已开启","properties":{"brightness":80}}]"""
        val normalSuggestion = SuggestionEntry(
            category = SuggestionCategory.DEVICE,
            title = "关闭客厅电脑",
            body = "关闭客厅电脑",
            packageName = "com.xiaomi.smarthome",
            timestamp = now - 60_000
        )
        assertTrue(MijiaAbnormalDetector.detect(devices, listOf(normalSuggestion), now).isEmpty())
        assertTrue(MijiaAbnormalDetector.detect(null, listOf(normalSuggestion), now).isEmpty())
    }

    @Test
    fun `离线设备只在两天时间窗口内提示异常`() {
        val devices = """[{"did":"d1","name":"客厅空调","online":false}]"""
        val recent = MijiaAbnormalDetector.detect(
            devices, now = now, offlineSince = mapOf("d1" to now - 60 * 60_000L)
        )
        assertEquals("客厅空调", recent.single().deviceName)
        assertTrue(recent.single().issue.contains("离线"))

        val stale = MijiaAbnormalDetector.detect(
            devices,
            now = now,
            offlineSince = mapOf("d1" to now - MijiaAbnormalDetector.OFFLINE_ALERT_WINDOW_MS - 1)
        )
        assertTrue(stale.isEmpty())
    }

    @Test
    fun `低电量低滤芯寿命和故障属性会生成异常提醒`() {
        val devices = """[
            {"did":"d1","name":"卧室门锁","online":true,"properties":{"battery_level":5}},
            {"did":"d2","name":"厨房净水器","online":true,"properties":{"filter_life":3}},
            {"did":"d3","name":"客厅插座","online":true,"properties":{"fault":true}}
        ]"""
        val alerts = MijiaAbnormalDetector.detect(devices, now = now)
        assertEquals(3, alerts.size)
        assertTrue(alerts.any { it.deviceName == "卧室门锁" && it.issue.contains("电量不足") })
        assertTrue(alerts.any { it.deviceName == "厨房净水器" && it.issue.contains("耗材") })
        assertTrue(alerts.any { it.deviceName == "客厅插座" && it.issue.contains("异常") })
    }

    @Test
    fun `米家异常通知会提取设备并合并提醒`() {
        val suggestion = SuggestionEntry(
            category = SuggestionCategory.DEVICE,
            title = "米家",
            body = "净水器滤芯即将到期，请及时更换",
            packageName = "com.xiaomi.smarthome",
            timestamp = now - 60_000
        )
        val alerts = MijiaAbnormalDetector.detect(
            """[{"did":"d2","name":"净水器","online":true}]""",
            listOf(suggestion),
            now
        )
        assertEquals(1, alerts.size)
        assertEquals("净水器", alerts.single().deviceName)
        assertTrue(alerts.single().issue.contains("滤芯"))
    }

    @Test
    fun `离线设备恢复后离线状态会被清除`() {
        val devices = """[{"did":"d1","name":"客厅空调","online":false},{"did":"d2","name":"卧室门锁","online":true}]"""
        val states = MijiaAbnormalDetector.onlineStates(devices)
        assertEquals(2, states.size)
        assertFalse(states.first { it.key == "d1" }.online!!)
        assertTrue(states.first { it.key == "d2" }.online!!)
    }
}
