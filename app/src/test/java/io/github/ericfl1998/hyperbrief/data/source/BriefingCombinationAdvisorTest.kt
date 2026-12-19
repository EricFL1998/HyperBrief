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
        val prompt = BriefingAiPlanner.buildPrompt(cards, TimeSlot.MORNING, now, situation = situation)
        assertTrue(prompt.contains("\"signals\""))
        assertTrue(prompt.contains("pendingParcels"))
        assertTrue(prompt.contains("batteryPercent"))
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
    fun `low battery lock before leaving suggests buying batteries`() {
        val now = time(8)
        val cards = listOf<BriefingCard>(
            MijiaAbnormalCard(alerts = listOf(MijiaDeviceAlert(deviceId = "lock", deviceName = "智能门锁", issue = "电量不足 10%"))),
            CommuteCard(
                id = "commute_work",
                data = CommuteData(durationMinutes = 25, routeName = "家 → 公司", condition = "缓行"),
                purpose = "去公司",
                targetId = "work",
                targetTime = now + 40 * 60_000L,
                leaveByTime = now + 10 * 60_000L
            )
        )
        val situation = BriefingSituation.from(cards, now)
        val hint = BriefingCombinationAdvisor.mijiaSmartHint(
            cards.filterIsInstance<MijiaAbnormalCard>().flatMap { it.alerts }, null, emptyList(), situation
        )
        assertTrue(hint.contains("门锁") && hint.contains("买门锁电池"))
        assertTrue(situation.combinationSignals.any { it.contains("设备低电量 + 即将出门") && it.contains("买") })
    }

    @Test
    fun `abnormal weather and purifier fault combine with going out`() {
        val now = time(8)
        val weather = WeatherAlertCard(
            data = WeatherData(city = "宁波", condition = "暴雨", temp = 12, aqi = 180),
            alerts = listOf("暴雨", "空气污染")
        )
        val cards = listOf<BriefingCard>(
            weather,
            MijiaAbnormalCard(alerts = listOf(MijiaDeviceAlert(deviceName = "空气净化器", issue = "滤芯即将用尽"))),
            CommuteCard(
                id = "commute_work",
                data = CommuteData(durationMinutes = 25, routeName = "家 → 公司", condition = "拥堵"),
                targetId = "work",
                targetTime = now + 45 * 60_000L,
                leaveByTime = now + 15 * 60_000L
            )
        )
        val situation = BriefingSituation.from(cards, now)
        val signals = situation.combinationSignals.joinToString("\n")
        assertTrue(signals.contains("异常天气（降雨/雷电/台风）+ 即将出门"))
        assertTrue(signals.contains("雾霾/污染 + 空气净化设备异常"))
        assertTrue(signals.contains("滤芯/耗材即将用尽 + 即将出门"))
    }

    @Test
    fun `security device alert is always urgent`() {
        val now = time(20)
        val alert = MijiaDeviceAlert(deviceName = "厨房烟雾报警器", issue = "烟雾报警")
        val situation = BriefingSituation.from(listOf<BriefingCard>(MijiaAbnormalCard(alerts = listOf(alert))), now)
        val hint = BriefingCombinationAdvisor.mijiaSmartHint(listOf(alert), null, emptyList(), situation)
        assertTrue(hint.contains("立即") || hint.contains("安全"))
        assertTrue(situation.combinationSignals.any { it.contains("居家安全异常") })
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
