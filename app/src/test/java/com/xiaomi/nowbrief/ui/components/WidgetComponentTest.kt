package com.xiaomi.nowbrief.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.xiaomi.nowbrief.data.model.CommuteData
import com.xiaomi.nowbrief.data.model.RainbowRingsData
import com.xiaomi.nowbrief.data.model.SleepRecord
import com.xiaomi.nowbrief.data.model.WeatherData
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class WidgetComponentTest {

    @Test
    fun `官方主题色值与圆角规格必须严格对齐澎湃HyperMaterial标准`() {
        assertEquals(Color(0xFF32B567), NowBriefColors.EmeraldGreen)
        assertEquals(Color(0xFFFF6724), NowBriefColors.RingOrange)
        assertEquals(Color(0xFF28D066), NowBriefColors.RingLime)
        assertEquals(Color(0xFF00B2FE), NowBriefColors.RingSky)
        assertEquals(Color(0xFF8A60FF), NowBriefColors.SleepDeepPurple)
        assertEquals(Color(0xFF33A1FD), NowBriefColors.SleepLightBlue)
        assertEquals(Color(0xFF00E5C9), NowBriefColors.SleepRemCyan)

        assertEquals(26.dp, NowBriefDimensions.CardCornerRadius)
        assertEquals(16.dp, NowBriefDimensions.NestedBoxCornerRadius)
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
            standHoursTarget = 40
        )
        val calProgress = activeData.calories.toFloat() / activeData.caloriesTarget
        val stepsProgress = activeData.steps.toFloat() / activeData.stepsTarget
        val standProgress = activeData.standHours.toFloat() / activeData.standHoursTarget

        assertEquals(0.014f, calProgress, 0.001f)
        assertEquals(0.0225f, stepsProgress, 0.001f)
        assertEquals(0.0f, standProgress, 0.001f)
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
}
