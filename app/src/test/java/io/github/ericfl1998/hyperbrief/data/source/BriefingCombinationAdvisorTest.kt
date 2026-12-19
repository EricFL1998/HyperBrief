package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.*
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class BriefingCombinationAdvisorTest {

    private fun time(hour: Int): Long =
        LocalDateTime.of(2026, 12, 19, hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun `home with parcel and low car battery combines both priorities`() {
        val now = time(20)
        val cards = listOf<BriefingCard>(
            ExpressCard(parcels = listOf(ExpressParcel("SF1", "顺丰速运", status = "待取件", displayOnCard = true))),
            CarCard(data = CarData(model = "YU7", batteryPercent = 8, remainingRangeKm = 25, chargeState = 0))
        )
        val situation = BriefingSituation.from(cards, now)
        val signals = situation.combinationSignals
        assertTrue(signals.any { it.contains("回家/居家 + 待取快递") })
        assertTrue(signals.any { it.contains("回家/居家 + 车辆状态偏低") && it.contains("到家后尽快充电") })
        assertTrue(situation.promptText(now).contains("组合信号"))
    }

    @Test
    fun `leaving soon with bad weather and low battery combines warnings`() {
        val now = time(8)
        val cards = listOf<BriefingCard>(
            WeatherCard(data = WeatherData(temp = 2, condition = "小雨", city = "宁波")),
            CommuteCard(
                id = "commute_work",
                data = CommuteData(durationMinutes = 25, routeName = "家 → 公司", condition = "拥堵"),
                purpose = "去公司",
                targetId = "work",
                targetTime = now + 40 * 60_000L,
                leaveByTime = now + 10 * 60_000L
            ),
            CarCard(data = CarData(model = "YU7", batteryPercent = 12, remainingRangeKm = 30, chargeState = 0))
        )
        val situation = BriefingSituation.from(cards, now)
        val signals = situation.combinationSignals
        assertTrue(signals.any { it.contains("即将出发 + 车辆状态偏低") })
        assertTrue(signals.any { it.contains("即将出门 + 天气风险") })
    }

    @Test
    fun `home charging car does not repeat battery anxiety`() {
        val now = time(21)
        val car = CarCard(data = CarData(batteryPercent = 35, remainingRangeKm = 120, chargeState = 1))
        val situation = BriefingSituation.from(listOf(car), now)
        assertTrue(situation.combinationSignals.any { it.contains("正在充电") && it.contains("不必重复制造电量焦虑") })
    }

    @Test
    fun `high stress at night suggests calming content`() {
        val now = time(22)
        val cards = listOf<BriefingCard>(
            MusicCard(data = MusicRecommendData(songTitle = "歌")),
            NewsCard(data = NewsItemData(title = "要闻", source = "IT之家"))
        )
        val situation = BriefingSituation.from(cards, now, stressLevel = 82)
        assertTrue(situation.combinationSignals.any { it.contains("舒缓") && it.contains("压力偏高") })
    }
}
