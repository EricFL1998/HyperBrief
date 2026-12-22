package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class BriefingAiPlannerTest {
    private val songs = listOf(MusicRecommendData(songTitle = "歌曲甲", songId = "12", source = MusicSource.RECOMMENDATION),
        MusicRecommendData(songTitle = "歌曲乙", songId = "34", source = MusicSource.RECOMMENDATION))
    private val news = listOf(NewsArticle("新闻甲", "甲报", "https://a.example/1", 100), NewsArticle("新闻乙", "乙报", "https://b.example/2", 200))
    private val cards = listOf<BriefingCard>(
        WeatherCard(data = WeatherData(temp = 15)),
        MusicCard(data = songs.first(), recommendations = songs.drop(1)),
        NewsCard(data = NewsItemData.fromArticles(news)),
        MijiaCard(id = "device_a", data = MijiaActionData(deviceName = "灯", deviceId = "1", actionName = "关闭灯")),
        MijiaCard(id = "device_b", data = MijiaActionData(deviceName = "空调", deviceId = "2", actionName = "打开空调"))
    )

    @Test
    fun `model decisions select device and determine card music and news order without altering source data`() {
        val response = """{"cards":["c2","c4","c1","c0"],"music":["m1","m0"],"news":["n1","n0"],"speech":"先看新闻，再听音乐。"}"""
        val planned = BriefingAiPlanner.applyResponse(cards, response)!!
        assertEquals(listOf("news", "device_b", "music", "weather"), planned.cards.map { it.id })
        assertEquals(songs.reversed(), planned.cards.filterIsInstance<MusicCard>().single().let { listOf(it.data) + it.recommendations })
        assertEquals(news.reversed(), planned.cards.filterIsInstance<NewsCard>().single().data.items)
        assertEquals("先看新闻，再听音乐。", planned.speech)
        assertTrue(io.github.ericfl1998.hyperbrief.engine.XiaoAiSpeechGenerator().generateFromCards(TimeSlot.AFTERNOON, planned.cards).contains("新闻乙"))
    }

    @Test
    fun `unknown ids and missing required cards reject model response`() {
        assertNull(BriefingAiPlanner.applyResponse(cards, """{"cards":["c999","c0"],"music":[],"news":[],"speech":"内容"}"""))
        assertNull(BriefingAiPlanner.applyResponse(cards, """{"cards":["c1"],"music":["m0"],"news":[],"speech":"内容"}"""))
    }

    @Test
    fun `model retains available music and news and selects multiple media`() {
        assertNull(BriefingAiPlanner.applyResponse(cards, """{"cards":["c0"],"music":[],"news":[],"speech":"内容"}"""))
        assertNull(BriefingAiPlanner.applyResponse(cards, """{"cards":["c0","c1","c2"],"music":["m0","m1"],"news":["n0"],"speech":"内容"}"""))
    }

    @Test
    fun `ranking is accepted without a freeform model summary`() {
        val response = """{"cards":["c2","c1","c0"],"music":["m1","m0"],"news":["n1","n0"]}"""
        val plan = BriefingAiPlanner.applyResponse(cards, response)!!
        assertEquals(listOf("news", "music", "weather"), plan.cards.map { it.id })
        assertEquals("", plan.speech)
    }

    @Test
    fun `fused response parses optional card advices and urgencies`() {
        val response = """{"cards":["c2","c1","c0"],"music":["m1","m0"],"news":["n1","n0"],"advices":{"c2":{"advice":"先看重要新闻","urgency":"high"},"c0":"出门注意天气","c4":{"advice":"不应出现"},"c999":"忽略"},"speech":"简报"}"""
        val plan = BriefingAiPlanner.applyResponse(cards, response)!!
        assertEquals("先看重要新闻", plan.cardAdvices["news"]?.text)
        assertEquals(AdviceUrgency.HIGH, plan.cardAdvices["news"]?.urgency)
        assertEquals("出门注意天气", plan.cardAdvices["weather"]?.text)
        assertTrue("device_b" !in plan.cardAdvices)
    }

    @Test
    fun `fused prompt includes raw signals and combined signals`() {
        val situation = BriefingSituation(
            leavingSoon = true,
            leaveBy = 1797577200000L,
            leaveWithinMinutes = 20,
            leaveReason = "通勤",
            combinationSignals = listOf("设备低电量 + 即将出门：出发前更换电池")
        )
        val prompt = BriefingAiPlanner.buildPrompt(cards, TimeSlot.AFTERNOON, 1797576300000, situation = situation)
        assertTrue(prompt.contains("组合信号"))
        assertTrue(prompt.contains("设备低电量 + 即将出门"))
        assertTrue(prompt.contains("combinationSignals"))
        assertTrue(prompt.contains("advices"))
    }

    @Test
    fun `prompt asks the model for a natural spoken summary`() {
        val prompt = BriefingAiPlanner.buildPrompt(cards, TimeSlot.AFTERNOON, 1797576300000)
        assertTrue(prompt.contains("speech"))
        assertTrue(prompt.contains("口语"))
        assertTrue(prompt.contains("不要逐条复述"))
    }

    @Test
    fun `extracts a completed decision from markdown after reasoning`() {
        val answer = """{"cards":["c0","c1","c2"],"music":["m0","m1"],"news":["n0","n1"],"speech":"简报"}"""
        assertEquals(answer, BriefingAiPlanner.extractPlanJson("<think>选择</think>\n```json\n$answer\n```"))
        assertNull(BriefingAiPlanner.extractPlanJson("<think>$answer"))
        assertNull(BriefingAiPlanner.extractPlanJson(answer.dropLast(1)))
    }

    @Test
    fun `prompt contains actual data candidates and current context`() {
        val prompt = BriefingAiPlanner.buildPrompt(cards, TimeSlot.AFTERNOON, 1797576300000)
        assertTrue(prompt.contains("歌曲乙"))
        assertTrue(prompt.contains("乙报"))
        assertTrue(prompt.contains("打开空调"))
        assertTrue(prompt.contains("c4"))
        assertTrue(prompt.contains("15"))
    }

    @Test
    fun `prompt passes relative departure time for far travel`() {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.of(2026, 12, 21, 21, 0).atZone(zone).toInstant().toEpochMilli()
        val dep = LocalDateTime.of(2026, 12, 30, 10, 8).atZone(zone).toInstant().toEpochMilli()
        val train = TrainCard(id = "train_T7508_$dep", trainNo = "T7508", depTime = dep, fromStation = "奉化", toStation = "宁波")
        val prompt = BriefingAiPlanner.buildPrompt(listOf(train), TimeSlot.NIGHT, now)
        assertTrue(prompt.contains("\"daysUntil\":9"))
        assertTrue(prompt.contains("9天后 10:08"))
        assertTrue(prompt.contains("3 天以上的远期行程"))
    }

    @Test
    fun `prompt marks travel tickets as already booked and forbids buy ticket advice`() {
        val now = 1_790_000_000_000L
        val dep = now + 6 * 60 * 60_000L
        val train = TrainCard(id = "train_T7508_$dep", trainNo = "T7508", depTime = dep, fromStation = "奉化", toStation = "宁波", ticketStatus = "已支付")
        val prompt = BriefingAiPlanner.buildPrompt(listOf(train), TimeSlot.AFTERNOON, now)
        assertTrue(prompt.contains("\"booked\":true"))
        assertTrue(prompt.contains("\"ticketStatus\":\"已支付\""))
        assertTrue(prompt.contains("严禁在 advice 或 speech 中建议买票"))
    }

    @Test
    fun `far travel cards are deferred behind near cards after llm ordering`() {
        val now = 1_000_000_000L
        val nearWeather = WeatherCard(data = WeatherData(temp = 20))
        val farTrain = TrainCard(id = "train_far", trainNo = "T7508", depTime = now + 9 * 24 * 60 * 60_000L)
        val nearTrain = TrainCard(id = "train_near", trainNo = "G1", depTime = now + 3 * 60 * 60_000L)
        val ordered = BriefingPriority.finalize(listOf(farTrain, nearWeather, nearTrain), listOf(nearTrain, nearWeather), now)
        assertEquals(listOf("weather", "train_near", "train_far"), ordered.map { it.id })
    }
}