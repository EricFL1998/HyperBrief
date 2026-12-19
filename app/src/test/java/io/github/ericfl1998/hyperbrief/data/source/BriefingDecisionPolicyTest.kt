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
    fun `fused prompt carries one shared rule set`() {
        val card = WeatherCard(data = WeatherData(temp = 15, condition = "晴"))
        val now = 1_799_999_000_000L
        val global = BriefingAiPlanner.buildPrompt(listOf(card), TimeSlot.AFTERNOON, now)
        assertTrue(global.contains("个人简报决策规则"))
        assertTrue(global.contains("区分出行方式"))
        assertTrue(global.contains("火车出行"))
        assertTrue(global.contains("飞机出行"))
        assertTrue(global.contains("异常优先：异常天气"))
        assertTrue(global.contains("小米汽车"))
        assertTrue(global.contains("advices"))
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
