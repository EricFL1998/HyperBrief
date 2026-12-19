package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarCard
import io.github.ericfl1998.hyperbrief.data.model.CarData
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteData
import io.github.ericfl1998.hyperbrief.data.model.MijiaCard
import io.github.ericfl1998.hyperbrief.data.model.MijiaActionData
import io.github.ericfl1998.hyperbrief.data.model.MusicCard
import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import io.github.ericfl1998.hyperbrief.data.model.NewsCard
import io.github.ericfl1998.hyperbrief.data.model.NewsItemData
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingDecisionPolicyTest {

    @Test
    fun `required cards policy is shared by planner`() {
        assertTrue(BriefingDecisionPolicy.required(WeatherCard(data = WeatherData(temp = 10))))
        assertTrue(BriefingDecisionPolicy.required(CommuteCard(data = CommuteData(routeName = "家 → 公司"), targetId = "meeting_1")))
        assertEquals(false, BriefingDecisionPolicy.required(CommuteCard(data = CommuteData(routeName = "家 → 公园"))))
        assertEquals(false, BriefingDecisionPolicy.required(MijiaCard(data = MijiaActionData(deviceName = "灯", actionName = "关灯"))))
    }

    @Test
    fun `global and per-card prompts share one rule set`() {
        val card = WeatherCard(data = WeatherData(temp = 15, condition = "晴"))
        val now = 1_799_999_000_000L
        val global = BriefingAiPlanner.buildPrompt(listOf(card), TimeSlot.AFTERNOON, now)
        val single = BriefingAiPlanner.buildCardPrompt(listOf(card), 0, TimeSlot.AFTERNOON, now)
        assertTrue(global.contains("个人简报决策规则"))
        assertTrue(global.contains("区分出行方式"))
        assertTrue(global.contains("火车出行"))
        assertTrue(global.contains("飞机出行"))
        assertTrue(global.contains("异常优先：异常天气"))
        assertTrue(global.contains("小米汽车"))
        assertTrue(single.contains("优先级评分标准"))
        assertTrue(single.contains("该卡片为必选卡"))
        assertTrue(single.contains("\"cardId\":\"c0\""))
    }

    @Test
    fun `card output schema and retry instruction vary by card type`() {
        val car = CarCard(data = CarData(batteryPercent = 50))
        val music = MusicCard(data = MusicRecommendData(songTitle = "歌"))
        val news = NewsCard(data = NewsItemData(title = "要闻"))
        assertTrue(BriefingDecisionPolicy.cardOutputSchema(car).contains("carClimate"))
        assertTrue(BriefingDecisionPolicy.cardOutputSchema(music).contains("music"))
        assertTrue(BriefingDecisionPolicy.cardOutputSchema(news).contains("news"))
        assertTrue(BriefingDecisionPolicy.retryInstruction(car).contains("carClimate"))
        assertTrue(BriefingDecisionPolicy.retryInstruction(music).contains("music"))
        assertTrue(BriefingDecisionPolicy.retryInstruction(news).contains("news"))
    }

    @Test
    fun `situation prompt only describes facts while rules live in policy`() {
        val now = 1_799_999_000_000L
        val situation = BriefingSituation(
            leavingSoon = true,
            leaveBy = now + 30 * 60_000L,
            leaveWithinMinutes = 30,
            leaveReason = "通勤",
            atHome = true,
            homeReason = "晚间居家时段",
            pendingParcels = 1,
            arrivedParcels = 1,
            parcelStatusSummary = "中通快递：已到可取",
            weatherSummary = "晴，10℃"
        )
        val facts = situation.promptText(now)
        assertTrue(facts.contains("场景信号（事实）"))
        assertTrue(facts.contains("即将出门：是"))
        assertTrue(facts.contains("可能已到家"))
        assertTrue(facts.contains("未取快递：1 个"))
        assertTrue(!facts.contains("天气卡明显前移"))
    }
}
