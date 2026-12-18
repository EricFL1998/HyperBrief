package io.github.ericfl1998.hyperbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuggestionParsingTest {

    @Test
    fun `米家包名直接归类为设备建议`() {
        assertEquals(
            SuggestionCategory.DEVICE,
            SuggestionClassifier.classify("com.xiaomi.smarthome", "客厅电脑", "已待机 7 小时")
        )
    }

    @Test
    fun `小爱建议按关键词区分通勤设备音乐新闻`() {
        assertEquals(
            SuggestionCategory.COMMUTE,
            SuggestionClassifier.classify("com.miui.personalassistant", "上班通勤", "四环拥堵，预计 35 分钟")
        )
        assertEquals(
            SuggestionCategory.DEVICE,
            SuggestionClassifier.classify("com.miui.personalassistant", "设备建议", "关闭客厅的电脑")
        )
        assertEquals(
            SuggestionCategory.MUSIC,
            SuggestionClassifier.classify("com.miui.personalassistant", "音乐推荐", "为你播放晨间歌单")
        )
        assertEquals(
            SuggestionCategory.NEWS,
            SuggestionClassifier.classify("com.miui.personalassistant", "要闻", "今日热点新闻")
        )
    }

    @Test
    fun `高德通勤响应识别真实方向及小时分钟`() {
        val raw = """{"result":true,"data":{"direction":"goHome","driveInfo":{"preTitle":"预计","title":"1小时 12分钟","subTitle":"缓行"}}}"""
        val data = CommuteSuggestionParser.parse(null, raw)!!
        assertEquals(72, data.durationMinutes)
        assertEquals("公司 → 家", data.routeName)
        assertEquals("缓行", data.condition)
    }

    @Test
    fun `无法识别的通知不进入收件箱`() {
        assertNull(SuggestionClassifier.classify("com.example.other", "hello", "world"))
        assertNull(SuggestionClassifier.classify(null, null, null))
    }

    @Test
    fun `通勤通知解析耗时路况与路线`() {
        val data = CommuteSuggestionParser.parse(
            "通勤路况",
            "预计 28 分钟 · 西二旗大街-后厂村路 · 缓行"
        )
        assertEquals(28, data?.durationMinutes)
        assertEquals("西二旗大街-后厂村路", data?.routeName)
        assertEquals("缓行", data?.condition)
    }

    @Test
    fun `音乐通知解析歌名与歌手`() {
        val data = MusicSuggestionParser.parse("晨间精选", "晨曦微风 - 轻快木吉他")
        assertEquals("晨曦微风", data?.songTitle)
        assertEquals("轻快木吉他", data?.artist)
    }

    @Test
    fun `米家建议解析设备名与目标状态`() {
        val close = MijiaSuggestionParser.parse("关闭客厅的电脑", "已待机 7 小时")
        assertEquals("电脑", close?.deviceName)
        assertEquals(false, close?.targetState)
        assertEquals("关闭客厅的电脑", close?.actionName)

        val open = MijiaSuggestionParser.parse("打开卧室空调", null)
        assertEquals("卧室空调", open?.deviceName)
        assertEquals(true, open?.targetState)
    }

    @Test
    fun `HyperMind 拼接文本只取第一句作为动作并剥离设备名后的描述`() {
        val parsed = MijiaSuggestionParser.parse("关闭客厅的电脑；已待机 7 小时", "关闭客厅的电脑；已待机 7 小时")
        assertEquals("关闭客厅的电脑", parsed?.actionName)
        assertEquals("电脑", parsed?.deviceName)
        assertEquals(false, parsed?.targetState)
    }

    @Test
    fun `无法识别的动作不生成米家建议`() {
        assertNull(MijiaSuggestionParser.parse("今天天气不错", null))
        assertNull(MijiaSuggestionParser.parse(null, null))
    }

    @Test
    fun `设备列表 JSON 按名称解析 did`() {
        val json = """
            {"devices":[
              {"did":"12345","name":"客厅电脑"},
              {"did":"67890","name":"卧室空调"}
            ]}
        """.trimIndent()

        assertEquals("12345", MijiaDeviceResolver.findDeviceId(json, "客厅电脑"))
        assertEquals("67890", MijiaDeviceResolver.findDeviceId(json, "空调"))
        assertNull(MijiaDeviceResolver.findDeviceId(json, "不存在的设备"))
        assertNull(MijiaDeviceResolver.findDeviceId(null, "客厅电脑"))
    }

    @Test
    fun `设备列表为数组时同样可解析`() {
        val json = """[{"deviceId":"a1","deviceName":"扫地机器人"}]"""
        assertEquals("a1", MijiaDeviceResolver.findDeviceId(json, "扫地机器人"))
        assertTrue(MijiaDeviceResolver.findDeviceId(json, "扫地机器人") == "a1")
    }
}
