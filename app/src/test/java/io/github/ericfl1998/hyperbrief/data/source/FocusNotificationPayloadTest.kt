package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingData
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.data.model.SleepCard
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusNotificationPayloadTest {
    @Test
    fun `空简报不产生新内容通知`() {
        assertNull(FocusNotificationPayload.from(BriefingData()))
    }

    @Test
    fun `通知折叠和超级岛正文展示真实简报首条要点`() {
        val payload = requireNotNull(FocusNotificationPayload.from(BriefingData(
            timeSlot = TimeSlot.MORNING,
            cards = listOf(MeetingCard("a", "私人会议", 0), MeetingCard("b", "另一个会议", 0), WeatherCard(), SleepCard()),
            speechText = "早上好。 当前气温 18℃。 昨晚睡了 7 小时。"
        )))
        assertEquals("晨间简报", payload.title)
        assertEquals("当前气温 18℃", payload.summary)
        assertEquals("4 项内容", payload.countText)
        assertEquals("早上好。 当前气温 18℃。 昨晚睡了 7 小时。", payload.detail)
        val baseInfo = JSONObject(payload.toFocusJson()).getJSONObject("param_v2").getJSONObject("baseInfo")
        assertEquals("当前气温 18℃", baseInfo.getString("content"))
        assertFalse(payload.toFocusJson().contains("私人会议"))
    }

    @Test
    fun `晚间通知优先展示睡前建议`() {
        val payload = requireNotNull(FocusNotificationPayload.from(BriefingData(
            timeSlot = TimeSlot.NIGHT,
            cards = listOf(WeatherCard()),
            speechText = "晚上好。 睡前可以开启勿扰，准备休息。 当前天气晴。"
        )))
        assertEquals("睡前可以开启勿扰，准备休息", payload.summary)
    }

    @Test
    fun `超级岛 JSON 含原生展开模板大小岛图标及标题`() {
        val payload = requireNotNull(FocusNotificationPayload.from(BriefingData(timeSlot = TimeSlot.NIGHT, cards = listOf(WeatherCard()))))
        val template = JSONObject(payload.toFocusJson()).getJSONObject("param_v2")
        assertEquals(1, template.getInt("protocol"))
        assertEquals("template_v2", template.getString("scene"))
        assertEquals("睡前简报", template.getString("ticker"))
        assertEquals("睡前简报", template.getJSONObject("baseInfo").getString("title"))
        assertEquals("天气", template.getJSONObject("baseInfo").getString("content"))
        val island = template.getJSONObject("param_island")
        assertTrue(island.has("smallIslandArea"))
        val big = island.getJSONObject("bigIslandArea")
        assertEquals(FocusNotificationPayload.PICTURE_KEY, big.getJSONObject("imageTextInfoLeft").getJSONObject("picInfo").getString("pic"))
        assertEquals("睡前简报", big.getJSONObject("imageTextInfoRight").getJSONObject("textInfo").getString("title"))
    }
}
