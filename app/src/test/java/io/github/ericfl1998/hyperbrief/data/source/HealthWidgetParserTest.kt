package io.github.ericfl1998.hyperbrief.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class HealthWidgetParserTest {
    @Test
    fun `structured sleep stages are preserved for both providers`() {
        val raw = "sleep_widget_hour_value=7|sleep_widget_min_value=44|sleep_widget_score=86|sleep_widget_deep_minutes=92|sleep_widget_light_minutes=280|sleep_widget_rem_minutes=92|sleep_widget_awake_minutes=20"
        for (provider in listOf(HealthProvider.SAMSUNG, HealthProvider.XIAOMI)) {
            val sleep = HealthWidgetParser.parse(raw, provider)?.sleep!!
            assertEquals(464, sleep.durationMinutes)
            assertEquals(92, sleep.deepSleepMinutes)
            assertEquals(280, sleep.lightSleepMinutes)
            assertEquals(92, sleep.remSleepMinutes)
            assertEquals(20, sleep.awakeMinutes)
        }
    }


    @Test
    fun `官方三环分体文本可还原为环数据`() {
        val snapshot = HealthWidgetParser.parse("7|/500|180|/8000|0|/40")
        assertNotNull(snapshot)
        assertEquals(7, snapshot?.rings?.calories)
        assertEquals(500, snapshot?.rings?.caloriesTarget)
        assertEquals(180, snapshot?.rings?.steps)
        assertEquals(8000, snapshot?.rings?.stepsTarget)
        assertEquals(0, snapshot?.rings?.activeMinutes)
        assertEquals(40, snapshot?.rings?.activeMinutesTarget)
    }

    @Test
    fun `三环合体文本同样可解析`() {
        val snapshot = HealthWidgetParser.parse("7/500|180/8000|12/40")
        assertEquals(12, snapshot?.rings?.activeMinutes)
        assertEquals(40, snapshot?.rings?.activeMinutesTarget)
    }

    @Test
    fun `睡眠组件文本可解析时长评分与静息心率`() {
        val snapshot = HealthWidgetParser.parse("7h 48m|89 分|静息心率 58 bpm")
        assertEquals(468, snapshot?.sleep?.durationMinutes)
        assertEquals(89, snapshot?.sleep?.score)
        assertEquals(58, snapshot?.sleep?.restingHeartRate)
    }

    @Test
    fun `睡眠分体文本可解析时长`() {
        val snapshot = HealthWidgetParser.parse("7|h|48|m|睡眠得分 89")
        assertEquals(468, snapshot?.sleep?.durationMinutes)
        assertEquals(89, snapshot?.sleep?.score)
    }

    @Test
    fun `三星组件资源 ID 可区分相同零值以及分离的目标和睡眠`() {
        val snapshot = HealthWidgetParser.parse("da_widget_steps=2,007|da_widget_active_time=0|da_widget_calorie=0|da_widget_steps_target=/6000|da_widget_active_time_target=/60|da_widget_calorie_target=/500", HealthProvider.SAMSUNG)
        assertEquals(2007, snapshot?.rings?.steps)
        assertEquals(6000, snapshot?.rings?.stepsTarget)
        assertEquals(0, snapshot?.rings?.calories)
        assertEquals(0, snapshot?.rings?.activeMinutes)
        val sleep = HealthWidgetParser.parse("sleep_widget_hour_value=7|sleep_widget_min_value=30|sleep_widget_score=86", HealthProvider.SAMSUNG)?.sleep
        assertEquals(450, sleep?.durationMinutes)
        assertEquals(86, sleep?.score)
        assertNull(HealthWidgetParser.parse("unrelated=0|da_widget_steps=--", HealthProvider.SAMSUNG))
    }

    @Test
    fun `三星每日活动按步数活动时间热量的顺序解析`() {
        val snapshot = HealthWidgetParser.parse("6,250/8000|48/60|325/500", HealthProvider.SAMSUNG)
        assertEquals(6250, snapshot?.rings?.steps)
        assertEquals(48, snapshot?.rings?.activeMinutes)
        assertEquals(325, snapshot?.rings?.calories)
        assertNull(snapshot?.sleep)
    }

    @Test
    fun `OPPO步数和vivo热量的单项指标不填充其他数据`() {
        val oppo = HealthWidgetParser.parse("今日步数|3,250|步", HealthProvider.OPPO)?.rings
        assertEquals(3250, oppo?.steps)
        assertEquals(-1, oppo?.calories)
        assertEquals(0, oppo?.stepsTarget)
        val vivo = HealthWidgetParser.parse("消耗热量|180 千卡", HealthProvider.VIVO)?.rings
        assertEquals(180, vivo?.calories)
        assertEquals(-1, vivo?.steps)
    }

    @Test
    fun `三星睡眠评分和分期按标签读取而且活动分钟不当作评分`() {
        val record = HealthWidgetParser.parse("睡眠评分17|睡眠时长 7小时30分|深睡 90分钟|浅睡 240分钟|REM 120分钟", HealthProvider.SAMSUNG)?.sleep
        assertEquals(17, record?.score)
        assertEquals(450, record?.durationMinutes)
        assertEquals(90, record?.deepSleepMinutes)
        assertEquals(240, record?.lightSleepMinutes)
        assertEquals(120, record?.remSleepMinutes)
        assertNull(HealthWidgetParser.parse("活动时间 45 分钟", HealthProvider.SAMSUNG)?.sleep)
    }

    @Test
    fun `OPPO和vivo真实模型字段可解析为活动与睡眠数据`() {
        val vivoActivity = HealthCursorFields.fromVivoDaily(
            mapOf("step" to "6321", "stepTarget" to "8000", "calorie" to "245.6", "medHigh" to "32", "medHighTarget" to "60")
        )
        val vivoRings = HealthWidgetParser.parse(vivoActivity.joinToString("|"), HealthProvider.VIVO)?.rings
        assertEquals(6321, vivoRings?.steps)
        assertEquals(8000, vivoRings?.stepsTarget)
        assertEquals(245, vivoRings?.calories)
        assertEquals(32, vivoRings?.activeMinutes)
        assertEquals(60, vivoRings?.activeMinutesTarget)

        val vivoSleep = HealthCursorFields.fromVivoSleep(
            mapOf("TOTAL_DURATION" to "2,7840,000", "DEEP_SLEEP_DURATION" to "67", "LIGHT_SLEEP_DURATION" to "252", "REM_SLEEP_DURATION" to "109", "AWAKE_DURATION" to "20", "SCORE" to "86")
        )
        val sleep = HealthWidgetParser.parse(vivoSleep.joinToString("|"), HealthProvider.VIVO)?.sleep
        assertEquals(464, sleep?.durationMinutes)
        assertEquals(86, sleep?.score)

        val oppoActivity = HealthCursorFields.fromOppoActivity(mapOf("steps" to "5123", "step_goal" to "10000", "calories" to "188"))
        val oppoRings = HealthWidgetParser.parse(oppoActivity.joinToString("|"), HealthProvider.OPPO)?.rings
        assertEquals(5123, oppoRings?.steps)
        assertEquals(10000, oppoRings?.stepsTarget)
        assertEquals(188, oppoRings?.calories)

        val oppoSleep = HealthCursorFields.fromOppoSleep(
            mapOf("total_sleep_time" to "464", "total_deep_sleep_time" to "92", "total_lightly_sleep_time" to "280", "total_rem_time" to "92", "sleep_score" to "88")
        )
        val oppoRecord = HealthWidgetParser.parse(oppoSleep.joinToString("|"), HealthProvider.OPPO)?.sleep
        assertEquals(464, oppoRecord?.durationMinutes)
        assertEquals(92, oppoRecord?.deepSleepMinutes)
        assertEquals(280, oppoRecord?.lightSleepMinutes)
        assertEquals(92, oppoRecord?.remSleepMinutes)
        assertEquals(88, oppoRecord?.score)
    }

    @Test
    fun `压力文本与组件字段可解析为压力值`() {
        assertEquals(68, HealthWidgetParser.parse("压力 68 分")?.stress)
        assertEquals(52, HealthWidgetParser.parse("压力指数: 52")?.stress)
        assertEquals(74, HealthWidgetParser.parse("stress_widget_level=74")?.stress)
        assertEquals(41, HealthWidgetParser.parse("da_widget_stress=41", HealthProvider.SAMSUNG)?.stress)
        assertEquals(55, HealthWidgetParser.parse("今天压力 55", HealthProvider.OPPO)?.stress)
        assertNull(HealthWidgetParser.parse("压力 999")?.stress)
    }

    @Test
    fun `无关文本不生成数据`() {
        assertNull(HealthWidgetParser.parse("小米运动健康|查看详情|去运动"))
        assertNull(HealthWidgetParser.parse(null))
        assertNull(HealthWidgetParser.parse(""))
    }
}
