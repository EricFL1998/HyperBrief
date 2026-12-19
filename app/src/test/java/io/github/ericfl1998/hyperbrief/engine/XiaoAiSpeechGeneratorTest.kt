package io.github.ericfl1998.hyperbrief.engine

import io.github.ericfl1998.hyperbrief.data.model.BriefingContext
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XiaoAiSpeechGeneratorTest {
    private val generator = XiaoAiSpeechGenerator()

    @Test
    fun `summary uses actual selected cards in model order throughout the day`() {
        val cards = listOf<io.github.ericfl1998.hyperbrief.data.model.BriefingCard>(
            io.github.ericfl1998.hyperbrief.data.model.RainbowCard(data = io.github.ericfl1998.hyperbrief.data.model.RainbowRingsData(steps = 2101)),
            io.github.ericfl1998.hyperbrief.data.model.SleepCard(data = io.github.ericfl1998.hyperbrief.data.model.SleepRecord(score = 86, durationMinutes = 464)),
            io.github.ericfl1998.hyperbrief.data.model.MusicCard(data = io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData(songTitle = "Close to You", artist = "Klaas", tag = "猜你喜欢", source = io.github.ericfl1998.hyperbrief.data.model.MusicSource.RECOMMENDATION)),
            io.github.ericfl1998.hyperbrief.data.model.NewsCard(data = io.github.ericfl1998.hyperbrief.data.model.NewsItemData(title = "科技报道", source = "IT之家"))
        )
        val afternoonNow = java.time.LocalDateTime.of(2026, 12, 18, 15, 0)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val summary = generator.generateFromCards(TimeSlot.AFTERNOON, cards, afternoonNow)
        assertTrue(summary.startsWith("下午好"))
        assertTrue(summary.contains("2101 步"))
        assertFalse(summary.contains("睡眠"))
        assertTrue(summary.contains("Close to You"))
        assertFalse("简报不应把所有卡片都复述一遍", summary.contains("科技报道"))
        assertTrue(summary.indexOf("2101 步") < summary.indexOf("Close to You"))
        assertFalse(summary.contains("猜你喜欢"))

        val morning = generator.generateFromCards(TimeSlot.MORNING, cards)
        assertTrue(morning.contains("7 小时 44 分钟"))
        assertTrue(morning.contains("86 分"))
        val night = generator.generateFromCards(TimeSlot.NIGHT, cards)
        assertTrue(night.contains("睡前"))
        assertTrue(night.contains("勿扰"))
        assertFalse(night.contains("昨晚"))
        assertFalse(night.contains("86 分"))
        assertTrue(night.contains("2101 步"))
        assertTrue(night.indexOf("睡前") < night.indexOf("2101 步"))
        assertFalse(summary.contains("睡前"))
        assertTrue(generator.generateFromCards(TimeSlot.NIGHT, cards.filterNot { it is io.github.ericfl1998.hyperbrief.data.model.SleepCard }).contains("睡前"))
    }

    @Test
    fun `晨报文案必须有机包含睡眠天气日程新闻与音乐，且绝不能出现置顶字样`() {
        val speech = generator.generateMorningSpeech(
            userName = "轩晨",
            sleepScore = 89,
            sleepHours = 7, sleepMinutes = 48,
            temperature = 18, tempCondition = "晴转多云",
            firstEventTitle = "项目架构终审会", firstEventTime = "09:30",
            trainNo = "G1234",
            songTitle = "Morning Sunlight",
            deviceNotice = "关闭客厅电脑"
        )

        assertTrue("应包含睡眠得分", speech.contains("89 分"))
        assertTrue("应包含当前气温", speech.contains("18℃"))
        assertTrue("应包含首项日程标题", speech.contains("项目架构终审会"))
        assertTrue("应包含差旅车次", speech.contains("G1234"))
        assertTrue("应包含晨间推荐音乐", speech.contains("Morning Sunlight"))
        assertTrue("应包含米家设备关怀", speech.contains("关闭客厅电脑"))
        // 关键审查禁令断言
        assertFalse("严禁包含暴露UI排版的机械字眼：置顶", speech.contains("置顶"))
        assertFalse("严禁包含：为您置顶", speech.contains("为您置顶"))
        assertFalse("严禁包含：已置顶", speech.contains("已置顶"))
    }

    @Test
    fun `全量晨报上下文生成自然助理播报`() {
        val context = BriefingContext(
            timeSlot = TimeSlot.MORNING,
            userName = "轩晨",
            sleepScore = 92,
            sleepHours = 8,
            sleepMinutes = 10,
            temperature = 22,
            tempCondition = "晴朗",
            firstEventTitle = "小米技术年会",
            firstEventTime = "10:00",
            flightNo = "CA1501",
            songTitle = "Viva La Vida",
            deviceNotice = "关闭全屋空调与热水器",
            newsHighlight = "澎湃OS 2.0 正式发布"
        )

        val speech = generator.generateHolisticSpeech(context)

        assertTrue("应亲切称呼用户", speech.contains("轩晨"))
        assertTrue("应包含睡眠信息", speech.contains("92 分"))
        assertTrue("应包含天气气温", speech.contains("22℃"))
        assertTrue("应包含航班号", speech.contains("CA1501"))
        assertTrue("应包含会议日程", speech.contains("小米技术年会"))
        assertTrue("应包含重点新闻", speech.contains("澎湃OS 2.0 正式发布"))
        assertTrue("应包含推荐歌曲", speech.contains("Viva La Vida"))
        assertTrue("应包含米家关怀", speech.contains("关闭全屋空调与热水器"))

        assertFalse("严禁包含置顶", speech.contains("置顶"))
    }

    @Test
    fun `午后与晚间时段的播报文案适应性`() {
        val afternoonContext = BriefingContext(
            timeSlot = TimeSlot.AFTERNOON,
            userName = "轩晨",
            temperature = 26,
            tempCondition = "多云",
            firstEventTitle = "产品评审会",
            firstEventTime = "15:00",
            songTitle = "Afternoon Breeze"
        )
        val afternoonSpeech = generator.generateHolisticSpeech(afternoonContext)
        assertTrue("下午问候", afternoonSpeech.contains("下午好") || afternoonSpeech.contains("中午好") || afternoonSpeech.contains("午后"))
        assertTrue("包含日程", afternoonSpeech.contains("产品评审会"))
        assertTrue("包含歌曲", afternoonSpeech.contains("Afternoon Breeze"))
        assertFalse("严禁出现置顶", afternoonSpeech.contains("置顶"))

        val nightContext = BriefingContext(
            timeSlot = TimeSlot.NIGHT,
            userName = "轩晨",
            temperature = 16,
            tempCondition = "晴",
            songTitle = "Weightless",
            deviceNotice = "已为您将卧室夜灯调至微光"
        )
        val nightSpeech = generator.generateHolisticSpeech(nightContext)
        assertTrue("晚间问候", nightSpeech.contains("晚上好") || nightSpeech.contains("夜深了") || nightSpeech.contains("晚安"))
        assertTrue("包含晚间歌曲", nightSpeech.contains("Weightless"))
        assertFalse("严禁出现置顶", nightSpeech.contains("置顶"))
    }

    @Test
    fun `缺省要素时依然自然流畅无null无空白瑕疵`() {
        val minimalContext = BriefingContext(
            timeSlot = TimeSlot.MORNING,
            userName = "小明",
            temperature = 20,
            tempCondition = "晴"
        )
        val speech = generator.generateHolisticSpeech(minimalContext)

        assertTrue(speech.contains("小明"))
        assertTrue(speech.contains("20℃"))
        assertFalse("严禁泄漏字符串null", speech.contains("null"))
        assertFalse("严禁出现置顶", speech.contains("置顶"))
    }

    @Test
    fun `当外部输入包含置顶词汇时底层净化机制确保严禁输出置顶`() {
        val poisonedContext = BriefingContext(
            timeSlot = TimeSlot.MORNING,
            userName = "轩晨",
            firstEventTitle = "置顶重要紧急会议",
            deviceNotice = "为您置顶关闭智能开关",
            newsHighlight = "已置顶科技新闻"
        )

        val speech = generator.generateHolisticSpeech(poisonedContext)

        assertFalse("必须完全净化：置顶", speech.contains("置顶"))
        assertFalse("必须完全净化：为您置顶", speech.contains("为您置顶"))
        assertFalse("必须完全净化：已置顶", speech.contains("已置顶"))
        assertTrue("内容语义依旧保留", speech.contains("重要紧急会议"))
    }

    @Test
    fun `generateMorningSpeech 支持全部可选参数且表现一致`() {
        val speech = generator.generateMorningSpeech(
            userName = "雷总",
            sleepScore = 95,
            sleepHours = 6,
            sleepMinutes = 30,
            temperature = 24,
            tempCondition = "微风",
            firstEventTitle = "新品发布会",
            firstEventTime = "19:00",
            trainNo = "G1001",
            songTitle = "Are You OK",
            deviceNotice = "开启会场演示模式",
            flightNo = "MU5100",
            newsHighlight = "小米汽车交付破新高"
        )

        assertTrue(speech.contains("雷总"))
        assertTrue(speech.contains("95 分"))
        assertTrue(speech.contains("24℃"))
        assertTrue(speech.contains("新品发布会"))
        assertTrue(speech.contains("19:00"))
        assertTrue(speech.contains("G1001"))
        assertTrue(speech.contains("MU5100"))
        assertTrue(speech.contains("Are You OK"))
        assertTrue(speech.contains("开启会场演示模式"))
        assertTrue(speech.contains("小米汽车交付破新高"))
        assertFalse("严禁置顶", speech.contains("置顶"))
    }

    @Test
    fun `零度气温真实播报不丢失且整点睡眠不输出零分钟`() {
        val zeroDegreeSpeech = generator.generateMorningSpeech(
            userName = "轩晨",
            sleepScore = 90,
            sleepHours = 7,
            sleepMinutes = 0,
            temperature = 0,
            tempCondition = "小雪"
        )

        assertTrue("0℃ 必须作为真实气温正常播报", zeroDegreeSpeech.contains("0℃"))
        assertFalse("整点睡眠不应输出 0 分钟", zeroDegreeSpeech.contains("0 分钟"))
        assertTrue("应输出 7 小时", zeroDegreeSpeech.contains("7 小时"))
    }

    @Test
    fun `温度范围在简报总结里保持为到而不是被合并成38度`() {
        val fromTilde = generator.normalizeModelSpeech("今天气温3~8℃，注意添衣。")
        assertTrue(fromTilde.contains("3到8度"))
        assertFalse(fromTilde.contains("38"))
        val fromHyphen = generator.normalizeModelSpeech("今天气温3-8℃。")
        assertTrue(fromHyphen.contains("3到8度"))
        assertFalse(fromHyphen.contains("38"))
        val negative = generator.normalizeModelSpeech("最低-3~8℃。")
        assertTrue(negative.contains("-3到8度"))
        assertFalse(negative.contains("38"))
    }

    @Test
    fun `目的地天气卡片总结不会把温度范围合并成单温度`() {
        val card = io.github.ericfl1998.hyperbrief.data.model.DestinationWeatherCard(
            destination = "上海",
            travelTime = System.currentTimeMillis(),
            dateLabel = "明日",
            data = io.github.ericfl1998.hyperbrief.data.model.WeatherData(
                condition = "晴",
                tempMin = 3,
                tempMax = 8
            ),
            clothingAdvice = "注意保暖"
        )
        val speech = generator.generateFromCards(
            TimeSlot.MORNING,
            listOf(card),
            System.currentTimeMillis()
        )
        assertTrue(speech.contains("3到8度"))
        assertFalse(speech.contains("38"))
    }

    @Test
    fun `米家设备提示已含建议前缀时不应重复叠加建议二字`() {
        val speech = generator.generateMorningSpeech(
            userName = "轩晨",
            temperature = 18,
            tempCondition = "晴",
            deviceNotice = "建议出门前关闭客厅空调"
        )

        assertFalse("不应出现建议建议", speech.contains("建议建议"))
        assertTrue("设备提醒内容保留", speech.contains("关闭客厅空调"))
    }

    @Test
    fun `简报播报突出出行出发时间并结合地图建议出发`() {
        val dep = java.time.LocalDateTime.of(2026, 12, 19, 17, 26)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val leaveBy = java.time.LocalDateTime.of(2026, 12, 19, 16, 25)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val train = io.github.ericfl1998.hyperbrief.data.model.TrainCard(
            id = "train_TEST",
            trainNo = "TEST",
            depTime = dep,
            fromStation = "奉化",
            toStation = "上海",
            leaveByTime = leaveBy,
            commuteMinutes = 28,
            trafficCondition = "缓行"
        )
        val speech = generator.generateFromCards(TimeSlot.AFTERNOON, listOf(train))
        assertTrue(speech.contains("17:26"))
        assertTrue(speech.contains("高德地图"))
        assertTrue(speech.contains("路况缓行"))
        assertTrue(speech.contains("16:25"))
        assertTrue(speech.contains("从家里出发"))
    }

    @Test
    fun `傍晚的兜底问候不应再使用下午好`() {
        val eveningNow = java.time.LocalDateTime.of(2026, 12, 18, 19, 0)
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val speech = generator.generateFromCards(TimeSlot.AFTERNOON, listOf(
            io.github.ericfl1998.hyperbrief.data.model.WeatherCard(
                data = io.github.ericfl1998.hyperbrief.data.model.WeatherData(temp = 8, condition = "阴")
            )
        ), eveningNow)
        assertTrue(speech.startsWith("晚上好"))
        assertFalse(speech.startsWith("下午好"))
        assertEquals("晚上好。今天的重要事项都在这里", GreetingClock.normalizeGreeting("下午好。今天的重要事项都在这里", 19))
    }

    @Test
    fun `快递与日程的兜底总结使用自然口语`() {
        val exp = io.github.ericfl1998.hyperbrief.data.model.ExpressCard(
            parcels = listOf(io.github.ericfl1998.hyperbrief.data.model.ExpressParcel(
                "ZTO1", "中通快递", status = "快递状态已更新", displayOnCard = true
            ))
        )
        val text = generator.generateFromCards(TimeSlot.AFTERNOON, listOf(exp))
        assertTrue(text.contains("你有 1 个中通快递在路上"))
        assertTrue(text.contains("留意取件"))

        val normalized = generator.normalizeModelSpeech("  ## 你有2个快递在路上，明天要去看电影 ")
        assertTrue(normalized.contains("你有2个快递在路上"))
        assertFalse(normalized.contains("##"))
        assertTrue(normalized.endsWith("。"))
    }

    @Test
    fun `小数版本号不应被列表序号清洗规则误删`() {
        val speech = generator.generateMorningSpeech(
            userName = "轩晨",
            temperature = 18,
            tempCondition = "晴",
            newsHighlight = "澎湃OS 2.0 正式发布"
        )

        assertTrue("小数版本号必须完整保留", speech.contains("2.0"))
    }
}
