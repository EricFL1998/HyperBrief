package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingData
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.data.model.NewsArticle
import io.github.ericfl1998.hyperbrief.data.model.NewsCard
import io.github.ericfl1998.hyperbrief.data.model.NewsItemData
import io.github.ericfl1998.hyperbrief.data.model.TrainCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherData
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class FocusNotificationPayloadTest {

    private val zone = ZoneId.systemDefault()
    private val now = LocalDateTime.of(2026, 12, 18, 17, 30).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `空简报不产生新内容通知`() {
        assertNull(FocusNotificationPayload.from(BriefingData(), now))
    }

    @Test
    fun `单行摘要压缩为一行内可完整显示的文案`() {
        val line = FocusNotificationPayload.compactLine(
            "晚上好，宁波小雨只有8℃，注意保暖。圆通和中通两个快递都还在路上，留意物流更新；明天18:50去看《复仇者联盟5》，别忘了时间。"
        )
        assertEquals("宁波小雨只有8℃，注意保暖。", line)
    }

    @Test
    fun `存在简报正文时通知内容直接使用简报正文`() {
        val start = LocalDateTime.of(2026, 12, 19, 18, 50).atZone(zone).toInstant().toEpochMilli()
        val end = LocalDateTime.of(2026, 12, 19, 19, 50).atZone(zone).toInstant().toEpochMilli()
        val payload = requireNotNull(FocusNotificationPayload.from(
            BriefingData(
                timeSlot = TimeSlot.AFTERNOON,
                cards = listOf(
                    MeetingCard("a", "观看复仇者联盟5", start, end, "万象影城"),
                    WeatherCard(data = WeatherData(city = "宁波", temp = 18, condition = "晴")),
                    NewsCard(data = NewsItemData.fromArticles(listOf(NewsArticle("要闻标题", "36氪")))),
                ),
                speechText = "下午好。 日程 观看复仇者联盟5 将于 12月19日 18:50 开始。 当前天气晴，气温 18℃。"
            ),
            now
        ))

        val speech = "下午好。 日程 观看复仇者联盟5 将于 12月19日 18:50 开始。 当前天气晴，气温 18℃。"
        assertEquals("午后简报", payload.title)
        assertEquals(speech, payload.summary)
        assertEquals(speech, payload.detail)
        assertEquals(speech, payload.speechText)
        assertEquals("3 项内容", payload.countText)
        val baseInfo = JSONObject(payload.toFocusJson()).getJSONObject("param_v2").getJSONObject("baseInfo")
        assertEquals(payload.title, baseInfo.getString("title"))
        assertEquals(FocusNotificationPayload.compactLine(speech), baseInfo.getString("content"))
    }

    @Test
    fun `出行作为当前最相关事项时展示车次区间和出发时间`() {
        val dep = LocalDateTime.of(2026, 12, 19, 17, 26).atZone(zone).toInstant().toEpochMilli()
        val payload = requireNotNull(FocusNotificationPayload.from(
            BriefingData(
                cards = listOf(
                    TrainCard(
                        id = "train_TEST",
                        trainNo = "TEST",
                        depTime = dep,
                        fromStation = "奉化",
                        toStation = "上海"
                    ),
                    WeatherCard(data = WeatherData(temp = 18, condition = "晴")),
                )
            ),
            now
        ))

        assertEquals("明日出行 · TEST 奉化→上海", payload.title)
        assertTrue(payload.summary.contains("明天 17:26"))
        assertTrue(payload.summary.contains("从奉化出发前往上海"))
    }

    @Test
    fun `出行通知结合地图路况给出建议出发时间`() {
        val dep = LocalDateTime.of(2026, 12, 19, 17, 26).atZone(zone).toInstant().toEpochMilli()
        val leaveBy = LocalDateTime.of(2026, 12, 19, 16, 25).atZone(zone).toInstant().toEpochMilli()
        val payload = requireNotNull(FocusNotificationPayload.from(
            BriefingData(
                cards = listOf(
                    TrainCard(
                        id = "train_TEST",
                        trainNo = "TEST",
                        depTime = dep,
                        fromStation = "奉化",
                        toStation = "上海",
                        leaveByTime = leaveBy,
                        commuteMinutes = 28,
                        trafficCondition = "缓行"
                    )
                )
            ),
            now
        ))
        assertTrue(payload.summary.contains("路况缓行"))
        assertTrue(payload.summary.contains("约 28 分钟"))
        assertTrue(payload.summary.contains("建议 16:25 从家里出发"))
    }

    @Test
    fun `新闻作为当前最相关事项时摘要展示首条要闻标题`() {
        val headline = "国家金融监督管理总局：推动消费投诉处理从被动响应向主动防控转变"
        val payload = requireNotNull(FocusNotificationPayload.from(
            BriefingData(
                cards = listOf(
                    NewsCard(data = NewsItemData.fromArticles(listOf(
                        NewsArticle(headline, "36氪"),
                        NewsArticle("另一条要闻", "IT之家")
                    )))
                )
            ),
            now
        ))

        assertEquals("今日要闻 · 36氪", payload.title)
        assertEquals(headline, payload.summary)
        assertFalse(payload.summary.contains("下午好"))
    }

    @Test
    fun `天气作为当前最相关事项时摘要保留温度和范围`() {
        val payload = requireNotNull(FocusNotificationPayload.from(
            BriefingData(
                cards = listOf(
                    WeatherCard(data = WeatherData(
                        temp = 18,
                        condition = "晴",
                        tempMin = 12,
                        tempMax = 20,
                        city = "宁波",
                        alert = "大风蓝色预警"
                    ))
                )
            ),
            now
        ))

        assertTrue(payload.title.contains("天气"))
        assertTrue(payload.summary.contains("18℃"))
        assertTrue(payload.summary.contains("12到20℃"))
        assertTrue(payload.summary.contains("大风蓝色预警"))
    }

    @Test
    fun `超级岛 JSON 含原生展开模板大小岛图标及动态标题`() {
        val start = LocalDateTime.of(2026, 12, 19, 18, 50).atZone(zone).toInstant().toEpochMilli()
        val payload = requireNotNull(FocusNotificationPayload.from(
            BriefingData(cards = listOf(MeetingCard("a", "观看复仇者联盟5", start))),
            now
        ))
        val template = JSONObject(payload.toFocusJson()).getJSONObject("param_v2")
        assertEquals(1, template.getInt("protocol"))
        assertEquals("template_v2", template.getString("scene"))
        assertEquals(payload.title, template.getString("ticker"))
        assertEquals(payload.title, template.getJSONObject("baseInfo").getString("title"))
        assertEquals("miui.focus.action_speak", template.getJSONObject("hintInfo").getJSONObject("actionInfo").getString("action"))
        assertFalse(template.has("actions"))
        assertEquals(FocusNotificationPayload.compactLine(payload.summary), template.getJSONObject("baseInfo").getString("content"))
        val island = template.getJSONObject("param_island")
        assertTrue(island.has("smallIslandArea"))
        val big = island.getJSONObject("bigIslandArea")
        assertEquals(FocusNotificationPayload.PICTURE_KEY, big.getJSONObject("imageTextInfoLeft").getJSONObject("picInfo").getString("pic"))
        assertEquals(payload.title, big.getJSONObject("imageTextInfoRight").getJSONObject("textInfo").getString("title"))
    }
}
