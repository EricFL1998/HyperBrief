package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingAiPlannerCardTest {

    @Test
    fun `card prompt only contains current card data and scene`() {
        val car = CarCard(
            data = CarData(batteryPercent = 15, remainingRangeKm = 50, insideTempC = 5.0, outsideTempC = -3.0),
            ambientTempC = -3
        )
        val weather = WeatherCard(data = WeatherData(temp = -3, condition = "晴"))
        val meeting = MeetingCard(id = "m", title = "周会", startTime = 1_800_000_000_000L, location = "公司")
        val cards = listOf(car, weather, meeting)
        val prompt = BriefingAiPlanner.buildCardPrompt(cards, 0, TimeSlot.MORNING, 1_799_999_000_000L)
        assertTrue(prompt.contains("c0"))
        assertTrue(prompt.contains("小米汽车"))
        assertTrue(prompt.contains("carClimate"))
        assertTrue(prompt.contains("周会"))
        assertTrue(prompt.contains("15"))
        assertTrue(prompt.contains("outsideTempC"))
    }

    @Test
    fun `applies single card analysis and assembles ordered plan with climate`() {
        val weather = WeatherCard(data = WeatherData(temp = -3, condition = "晴"))
        val car = CarCard(
            data = CarData(batteryPercent = 15, remainingRangeKm = 50, insideTempC = 5.0, outsideTempC = -3.0),
            ambientTempC = -3
        )
        val news = NewsCard(
            data = NewsItemData.fromArticles(listOf(
                NewsArticle("新闻甲", "甲报", "https://a.example/1", 100),
                NewsArticle("新闻乙", "乙报", "https://b.example/2", 200)
            ))
        )
        val cards = listOf(weather, car, news)
        val analyses = mapOf(
            0 to BriefingAiPlanner.applyCardResponse(
                weather,
                """{"cardId":"c0","include":true,"priority":60,"summary":"天气晴朗但很冷。"}"""
            )!!,
            1 to BriefingAiPlanner.applyCardResponse(
                car,
                """{"cardId":"c1","include":true,"priority":95,"summary":"车辆电量偏低，且即将用车，建议提前热车。","carClimate":"heat"}"""
            )!!,
            2 to BriefingAiPlanner.applyCardResponse(
                news,
                """{"cardId":"c2","include":true,"priority":40,"summary":"今日要闻两条。","news":["n1","n0"]}"""
            )!!
        )
        val plan = BriefingAiPlanner.assemblePlan(cards, analyses, TimeSlot.MORNING, 1_799_999_000_000L)
        assertNotNull(plan)
        requireNotNull(plan)
        assertEquals(listOf("car", "weather", "news"), plan.cards.map { it.id })
        val plannedCar = plan.cards.filterIsInstance<CarCard>().first()
        assertEquals(CarClimateMode.HEAT, plannedCar.climate?.mode)
        val plannedNews = plan.cards.filterIsInstance<NewsCard>().first()
        assertEquals(listOf("新闻乙", "新闻甲"), plannedNews.data.items.map { it.title })
        assertTrue(plan.carClimateDecided)
        assertTrue(plan.speech.contains("车辆电量偏低"))
        assertTrue(plan.speech.contains("天气晴朗"))
    }

    @Test
    fun `optional card with include false is removed`() {
        val soft = MijiaCard(id = "m", data = MijiaActionData(deviceName = "灯", actionName = "关灯"))
        val weather = WeatherCard(data = WeatherData(temp = 20))
        val cards = listOf(soft, weather)
        val analyses = mapOf(
            0 to BriefingAiPlanner.applyCardResponse(
                soft,
                """{"cardId":"c0","include":false,"priority":10,"summary":""}"""
            )!!,
            1 to BriefingAiPlanner.applyCardResponse(
                weather,
                """{"cardId":"c1","include":true,"priority":70,"summary":"天气不错。"}"""
            )!!
        )
        val plan = BriefingAiPlanner.assemblePlan(cards, analyses, TimeSlot.AFTERNOON, 1_799_999_000_000L)!!
        assertEquals(listOf("weather"), plan.cards.map { it.id })
    }

    @Test
    fun `extracts single card json only when card shape is complete`() {
        val answer = """{"cardId":"c0","include":true,"priority":80,"summary":"摘要"}"""
        assertEquals(answer, BriefingAiPlanner.extractCardJson("<think>分析</think>\n```json\n$answer\n```"))
        assertEquals(null, BriefingAiPlanner.extractCardJson("""{"cards":["c0"],"music":[],"news":[]}"""))
        assertEquals(null, BriefingAiPlanner.extractCardJson("<think>$answer"))
    }
}
