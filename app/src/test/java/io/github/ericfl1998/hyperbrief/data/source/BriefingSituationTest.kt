package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class BriefingSituationTest {
    private fun time(hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 12, 18, hour, minute)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun `即将出门且有雨时应提示 LLM 提前天气卡并保留行程`() {
        val now = time(15)
        val leaveBy = now + 45 * 60_000L
        val dep = now + 90 * 60_000L
        val cards = listOf<BriefingCard>(
            WeatherCard(data = WeatherData(city = "宁波", condition = "小雨", temp = 8, tempMin = 5, tempMax = 10)),
            ExpressCard(parcels = listOf(ExpressParcel("ZTO1", "中通快递", status = "待取件", displayOnCard = true))),
            CommuteCard(
                id = "commute_travel", targetId = "train_G1", targetTime = dep, leaveByTime = leaveBy,
                purpose = "前往奉化站", data = CommuteData(durationMinutes = 28, routeName = "家 → 奉化站")
            ),
            TrainCard(id = "train_G1", trainNo = "G1", depTime = dep, leaveByTime = leaveBy)
        )
        val situation = BriefingSituation.from(cards, now)
        assertTrue(situation.leavingSoon)
        assertEquals(leaveBy, situation.leaveBy)
        assertEquals(45, situation.leaveWithinMinutes)
        assertTrue(situation.weatherBad)

        val prompt = BriefingAiPlanner.buildPrompt(cards, TimeSlot.AFTERNOON, now, situation = situation)
        assertTrue(prompt.contains("即将出门：是"))
        assertTrue(prompt.contains("天气卡明显前移"))
        assertTrue(prompt.contains("卡片排序必须由你"))
    }

    @Test
    fun `健康压力偏高时提示 LLM 调整音乐和新闻推荐取向`() {
        val now = time(10)
        val cards = listOf<BriefingCard>(
            MusicCard(data = MusicRecommendData(songTitle = "歌")),
            NewsCard(data = NewsItemData(title = "要闻", source = "IT之家"))
        )
        val situation = BriefingSituation.from(cards, now, stressLevel = 88)
        assertTrue(situation.stressHigh)
        val prompt = BriefingAiPlanner.buildPrompt(cards, TimeSlot.MORNING, now, situation = situation)
        assertTrue(prompt.contains("健康压力：88"))
        assertTrue(prompt.contains("舒缓"))
        assertTrue(prompt.contains("新闻候选"))
    }

    @Test
    fun `晚间居家且有待取快递时应提示 LLM 提前快递卡`() {
        val now = time(20)
        val cards = listOf<BriefingCard>(
            WeatherCard(data = WeatherData(city = "宁波", condition = "多云", temp = 10)),
            ExpressCard(parcels = listOf(ExpressParcel("ZTO1", "中通快递", status = "待取件", displayOnCard = true)))
        )
        val situation = BriefingSituation.from(cards, now)
        assertTrue(situation.atHome)
        assertEquals(1, situation.pendingParcels)
        assertEquals(1, situation.arrivedParcels)
        assertTrue(situation.parcelStatusSummary.contains("已到可取"))
        assertFalse(situation.leavingSoon)

        val prompt = BriefingAiPlanner.buildPrompt(cards, TimeSlot.NIGHT, now, situation = situation)
        assertTrue(prompt.contains("可能已到家"))
        assertTrue(prompt.contains("把快递卡提到前面"))
    }

    @Test
    fun `在途快递不能被场景信号描述为已到或待取`() {
        val now = time(19)
        val cards = listOf<BriefingCard>(
            ExpressCard(parcels = listOf(ExpressParcel("ZTO1", "中通快递", status = "快递状态已更新，点击查看>>", displayOnCard = true)))
        )
        val situation = BriefingSituation.from(cards, now)
        assertEquals(1, situation.pendingParcels)
        assertEquals(0, situation.arrivedParcels)
        assertTrue(situation.parcelStatusSummary.contains("在路上"))
        assertFalse(situation.parcelStatusSummary.contains("已到可取"))
        val prompt = BriefingAiPlanner.buildPrompt(cards, TimeSlot.NIGHT, now, situation = situation)
        assertTrue(prompt.contains("路上/运输中"))
        assertTrue(prompt.contains("绝不能对用户说到到了、待取或去驿站取件"))
    }

    @Test
    fun `工作日早起时优先睡眠天气和去单位的通勤卡`() {
        val now = time(7, 30)
        val cards = listOf<BriefingCard>(
            NewsCard(data = NewsItemData(title = "要闻", source = "IT之家")),
            CommuteCard(
                id = "commute_work",
                data = CommuteData(durationMinutes = 28, routeName = "家 → 公司", condition = "畅通"),
                purpose = "去公司",
            ),
            MusicCard(data = MusicRecommendData(songTitle = "Morning")),
            WeatherCard(data = WeatherData(city = "宁波", condition = "晴", temp = 8)),
            SleepCard(data = SleepRecord(score = 86, durationMinutes = 464)),
        )
        val situation = BriefingSituation.from(cards, now)
        assertTrue(situation.morningWakeup)
        assertTrue(situation.workday)
        assertTrue(situation.hasWorkCommute)
        assertEquals("去公司", situation.workCommuteRoute)

        val prompt = BriefingAiPlanner.buildPrompt(cards, TimeSlot.MORNING, now, situation = situation)
        assertTrue(prompt.contains("早起/晨间"))
        assertTrue(prompt.contains("睡眠卡和天气卡"))
        assertTrue(prompt.contains("去公司/单位的通勤卡"))
        assertTrue(prompt.contains("进入前三"))

        val fallbackOrder = BriefingPriority.prioritize(cards, now).map { it.id }
        assertEquals(listOf("sleep", "weather", "commute_work"), fallbackOrder.take(3))
    }

    @Test
    fun `周末早起不会强行插入上班通勤卡`() {
        val now = LocalDateTime.of(2026, 12, 19, 8, 0)
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val cards = listOf<BriefingCard>(
            CommuteCard(id = "commute_out", data = CommuteData(routeName = "家 → 公园")),
            WeatherCard(data = WeatherData(temp = 8, condition = "晴")),
            SleepCard(data = SleepRecord(score = 80, durationMinutes = 450)),
        )
        val situation = BriefingSituation.from(cards, now)
        assertTrue(situation.morningWakeup)
        assertFalse(situation.workday)
        assertFalse(situation.hasWorkCommute)
        val prompt = BriefingAiPlanner.buildPrompt(cards, TimeSlot.MORNING, now, situation = situation)
        assertTrue(prompt.contains("周末晨间"))
    }

    @Test
    fun `返程通勤建议会作为到家信号`() {
        val now = time(19)
        val entry = SuggestionEntry(
            category = SuggestionCategory.COMMUTE,
            title = "通勤路况",
            body = "预计 28 分钟 · 公司 → 家 · 畅通",
            packageName = "com.miui.personalassistant",
            timestamp = now - 10 * 60_000L
        )
        val situation = BriefingSituation.from(
            listOf(ExpressCard(parcels = listOf(ExpressParcel("SF1", "顺丰速运", status = "待取件", displayOnCard = true)))),
            now,
            listOf(entry)
        )
        assertTrue(situation.atHome)
        assertTrue(situation.homeReason.contains("返程"))
    }

    @Test
    fun `LLM 返回的诗顺序不会被兜底通勤规则覆盖`() {
        val now = time(15)
        val dep = now + 20 * 60_000L
        val weather = WeatherCard(data = WeatherData(temp = 8, condition = "小雨"))
        val commute = CommuteCard(id = "commute_1", targetId = "train_1", targetTime = dep, leaveByTime = now - 60_000L)
        val train = TrainCard(id = "train_1", trainNo = "G1", depTime = dep)
        val aiOrder = listOf<BriefingCard>(weather, commute, train)
        val fallback = listOf<BriefingCard>(train, weather, commute)
        assertEquals(aiOrder, BriefingPriority.finalize(aiOrder, fallback, now))
        assertEquals(listOf(commute, train, weather), BriefingPriority.finalize(null, fallback + weather, now))
    }
}
