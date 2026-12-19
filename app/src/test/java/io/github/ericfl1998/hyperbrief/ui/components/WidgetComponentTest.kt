package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.ericfl1998.hyperbrief.data.model.CommuteData
import io.github.ericfl1998.hyperbrief.data.model.RainbowRingsData
import io.github.ericfl1998.hyperbrief.data.model.SleepRecord
import io.github.ericfl1998.hyperbrief.data.model.WeatherData
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefDimensions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class WidgetComponentTest {

    @Test
    fun `官方主题色值与圆角规格必须严格对齐澎湃HyperMaterial标准`() {
        assertEquals(Color(0xFF32B567), HyperBriefColors.EmeraldGreen)
        assertEquals(Color(0xFFFF6724), HyperBriefColors.RingOrange)
        assertEquals(Color(0xFF28D066), HyperBriefColors.RingLime)
        assertEquals(Color(0xFF00B2FE), HyperBriefColors.RingSky)
        assertEquals(Color(0xFF8A60FF), HyperBriefColors.SleepDeepPurple)
        assertEquals(Color(0xFF33A1FD), HyperBriefColors.SleepLightBlue)
        assertEquals(Color(0xFF00E5C9), HyperBriefColors.SleepRemCyan)

        assertEquals(22.dp, HyperBriefDimensions.CardCornerRadius)
        assertEquals(16.dp, HyperBriefDimensions.NestedBoxCornerRadius)
    }

    @Test
    fun `活力三环数据默认值与进度比例应正确映射`() {
        val defaultData = RainbowRingsData()
        assertEquals(500, defaultData.caloriesTarget)
        assertEquals(8000, defaultData.stepsTarget)
        assertEquals(12, defaultData.standHoursTarget)

        val activeData = RainbowRingsData(
            calories = 7,
            caloriesTarget = 500,
            steps = 180,
            stepsTarget = 8000,
            standHours = 0,
            standHoursTarget = 12,
            activeMinutes = 0,
            activeMinutesTarget = 40
        )
        val calProgress = activeData.calories.toFloat() / activeData.caloriesTarget
        val stepsProgress = activeData.steps.toFloat() / activeData.stepsTarget
        val activeProgress = activeData.activeMinutes.toFloat() / activeData.activeMinutesTarget

        assertEquals(0.014f, calProgress, 0.001f)
        assertEquals(0.0225f, stepsProgress, 0.001f)
        assertEquals(0.0f, activeProgress, 0.001f)
        assertEquals(40, activeData.activeMinutesTarget)
    }

    @Test
    fun `睡眠小组件时长与分期比例换算应精确`() {
        val record = SleepRecord(
            score = 89,
            durationMinutes = 468, // 7h 48m
            deepSleepMinutes = 154,
            lightSleepMinutes = 243,
            remSleepMinutes = 71
        )

        val hours = record.durationMinutes / 60
        val minutes = record.durationMinutes % 60
        assertEquals(7, hours)
        assertEquals(48, minutes)

        val total = record.deepSleepMinutes + record.lightSleepMinutes + record.remSleepMinutes
        val deepPct = (record.deepSleepMinutes.toFloat() / total * 100f).roundToInt()
        val lightPct = (record.lightSleepMinutes.toFloat() / total * 100f).roundToInt()
        val remPct = (record.remSleepMinutes.toFloat() / total * 100f).roundToInt()

        assertEquals(33, deepPct)
        assertEquals(52, lightPct)
        assertEquals(15, remPct)
        assertEquals(100, deepPct + lightPct + remPct)
    }

    @Test
    fun `天气紧凑小组件数据模型正常解构`() {
        val weather = WeatherData(
            temp = 18,
            condition = "晴转多云 ⛅",
            feelTemp = 17,
            wind = "东北风 2级",
            tempMin = 12,
            tempMax = 20
        )

        assertEquals(18, weather.temp)
        assertEquals(17, weather.feelTemp)
        assertEquals("东北风 2级", weather.wind)
        assertTrue(weather.condition.contains("多云"))
        assertEquals(12, weather.tempMin)
        assertEquals(20, weather.tempMax)
    }

    @Test
    fun `通勤路况数据模型与耗时正确呈现`() {
        val commute = CommuteData(
            durationMinutes = 28,
            routeName = "四环主路",
            condition = "畅通",
            suggestion = "建议 08:35 前出发，避开早高峰"
        )

        assertEquals(28, commute.durationMinutes)
        assertEquals("四环主路", commute.routeName)
        assertEquals("畅通", commute.condition)
        assertTrue(commute.suggestion.contains("08:35"))
    }

    @Test
    fun `差旅出行卡片应同时支持高铁与航班数据模型`() {
        val trainCard = io.github.ericfl1998.hyperbrief.data.model.TrainCard(
            id = "train_1",
            trainNo = "G1234",
            depTime = 1700000000000L,
            fromStation = "北京南",
            toStation = "上海虹桥",
            checkInGate = "14B"
        )
        assertEquals("G1234", trainCard.trainNo)
        assertEquals("14B", trainCard.checkInGate)
        assertEquals("北京南", trainCard.fromStation)
        assertEquals("上海虹桥", trainCard.toStation)

        val flightCard = io.github.ericfl1998.hyperbrief.data.model.FlightCard(
            id = "flight_1",
            flightNo = "CA1234",
            depTime = 1700000000000L,
            depAirport = "首都 T3",
            arrAirport = "虹桥 T2",
            boardingGate = "B26"
        )
        assertEquals("CA1234", flightCard.flightNo)
        assertEquals("B26", flightCard.boardingGate)

        val ticketData = io.github.ericfl1998.hyperbrief.data.model.TravelTicketData(
            ticketType = "TRAIN",
            code = "G1234",
            depTime = 1700000000000L,
            gate = "14B"
        )
        assertEquals("TRAIN", ticketData.ticketType)
        assertEquals("14B", ticketData.gate)
    }

    @Test
    fun `米家建议卡片数据与执行状态应符合规范`() {
        val actionData = io.github.ericfl1998.hyperbrief.data.model.MijiaActionData(
            deviceId = "living_room_pc",
            deviceName = "客厅电脑",
            actionName = "关闭客厅电脑",
            suggestionText = "关闭客厅电脑",
            isExecutable = true
        )
        assertEquals("客厅电脑", actionData.deviceName)
        assertEquals("关闭客厅电脑", actionData.actionName)
        assertTrue(actionData.isExecutable)
    }

    @Test
    fun `音乐与要闻数据模型正确解构`() {
        val musicData = io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData(
            songTitle = "Morning Sunlight",
            artist = "轻快木吉他",
            tag = "晨间唤醒 · 元气开启"
        )
        assertEquals("Morning Sunlight", musicData.songTitle)
        assertEquals("轻快木吉他", musicData.artist)
        assertEquals("晨间唤醒 · 元气开启", musicData.tag)

        val newsData = io.github.ericfl1998.hyperbrief.data.model.NewsDigestData(
            headlines = listOf(
                "澎湃 AI 认知引擎完成新一代端侧优化",
                "京沪高铁复兴号列车全面升级 5G 智能车厢",
                "早间健康贴士：晨起适量饮水唤醒新陈代谢"
            )
        )
        assertEquals(3, newsData.headlines.size)
        assertTrue(newsData.headlines[0].contains("澎湃 AI"))
        assertTrue(newsData.headlines[1].contains("京沪高铁"))
        assertTrue(newsData.headlines[2].contains("健康贴士"))
    }

    @Test
    fun `cards auto group into 2x2 pairs only when both are compact`() {
        val weather = io.github.ericfl1998.hyperbrief.data.model.WeatherCard(
            data = WeatherData(temp = 8, condition = "多云")
        )
        val sleep = io.github.ericfl1998.hyperbrief.data.model.SleepCard(
            data = SleepRecord(score = 90, durationMinutes = 480)
        )
        val express = io.github.ericfl1998.hyperbrief.data.model.ExpressCard(
            parcels = listOf(io.github.ericfl1998.hyperbrief.data.model.ExpressParcel("1", "顺丰", status = "待取件", displayOnCard = true))
        )
        val commute = io.github.ericfl1998.hyperbrief.data.model.CommuteCard(
            data = CommuteData(durationMinutes = 25, routeName = "家 → 公司", condition = "缓行")
        )
        val rows = groupCardsForLayout(listOf(sleep, weather, express, commute))
        assertEquals(3, rows.size)
        assertEquals(listOf("sleep", "weather"), rows[0].map { it.id })
        assertEquals(listOf("express"), rows[1].map { it.id })
        assertEquals(listOf("commute"), rows[2].map { it.id })
        // 带明确目的地的通勤属于重要卡片，即使和普通通勤相邻也保持整行
        val targeted = commute.copy(id = "commute_target", targetId = "meeting_1")
        val rows2 = groupCardsForLayout(listOf(commute, targeted, weather))
        assertEquals(1, rows2[0].size)
        assertEquals(1, rows2[1].size)
        assertEquals(1, rows2[2].size)
    }
}
