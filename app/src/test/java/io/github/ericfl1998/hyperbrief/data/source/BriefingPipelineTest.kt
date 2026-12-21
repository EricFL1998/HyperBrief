package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import io.github.ericfl1998.hyperbrief.data.model.*
import io.github.ericfl1998.hyperbrief.engine.ProximityRankingEngine
import io.github.ericfl1998.hyperbrief.engine.TimeSlotManager
import io.github.ericfl1998.hyperbrief.engine.XiaoAiSpeechGenerator
import io.mockk.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class BriefingPipelineTest {

    private val sharedPrefsMap = mutableMapOf<String, Any>()
    private val mockEditor = mockk<SharedPreferences.Editor>(relaxed = true)
    private val mockPrefs = mockk<SharedPreferences>(relaxed = true)
    private val mockContext = mockk<Context>(relaxed = true)

    @Before
    fun setUp() {
        sharedPrefsMap.clear()

        every { mockContext.applicationContext } returns mockContext
        every { mockContext.getSharedPreferences(any(), any()) } returns mockPrefs
        every { mockContext.packageManager.getPackageInfo("com.miui.voiceassist", 0) } throws android.content.pm.PackageManager.NameNotFoundException()

        every { mockPrefs.getString(any<String>(), any()) } answers {
            val key = firstArg<String>()
            val def = secondArg<String?>()
            (sharedPrefsMap[key] as? String) ?: def
        }
        every { mockPrefs.getBoolean(any<String>(), any()) } answers {
            val key = firstArg<String>()
            val def = secondArg<Boolean>()
            (sharedPrefsMap[key] as? Boolean) ?: def
        }
        every { mockEditor.putString(any(), any()) } answers {
            val key = firstArg<String>()
            val v = secondArg<String>()
            sharedPrefsMap[key] = v
            mockEditor
        }
        every { mockEditor.putBoolean(any(), any()) } answers {
            val key = firstArg<String>()
            val v = secondArg<Boolean>()
            sharedPrefsMap[key] = v
            mockEditor
        }
        every { mockEditor.putLong(any(), any()) } answers {
            sharedPrefsMap[firstArg<String>()] = secondArg<Long>()
            mockEditor
        }
        every { mockEditor.remove(any()) } answers {
            sharedPrefsMap.remove(firstArg<String>())
            mockEditor
        }
        every { mockEditor.apply() } answers { }
        every { mockPrefs.edit() } returns mockEditor
    }

    @Test
    fun `PreRenderCache 空缓存时返回空简报而不是假数据`() {
        val cache = PreRenderCache(mockContext)
        val data = cache.getLatestBriefingData()

        assertNotNull(data)
        assertTrue("没有真实数据时不得生成卡片", data.cards.isEmpty())
        assertTrue("没有真实数据时不得生成播报稿", data.speechText.isBlank())
    }

    @Test
    fun `PreRenderCache 全量卡片序列化与反序列化数据完整性`() {
        val cache = PreRenderCache(mockContext)
        val now = System.currentTimeMillis()

        val cards = listOf(
            RainbowCard(id = "rainbow_test", data = RainbowRingsData(calories = 420, caloriesTarget = 600, steps = 8800, standHours = 10)),
            SleepCard(id = "sleep_test", data = SleepRecord(score = 92, durationMinutes = 480, deepSleepMinutes = 120, lightSleepMinutes = 260, remSleepMinutes = 100, restingHeartRate = 56)),
            WeatherCard(id = "weather_test", data = WeatherData(temp = 22, condition = "多云 ⛅", city = "朝阳区", aqi = 32, aqiText = "优")),
            CommuteCard(id = "commute_test", data = CommuteData(durationMinutes = 28, routeName = "四环辅路", condition = "通畅 🟢", suggestion = "建议 08:15 前出发")),
            TrainCard(id = "train_test", trainNo = "G1234", depTime = now + 7200000L, arrTime = now + 14400000L, fromStation = "北京南", toStation = "上海虹桥", checkInGate = "14B"),
            FlightCard(id = "flight_test", flightNo = "MU5101", depTime = now + 10800000L, arrTime = now + 18000000L, depAirport = "大兴", arrAirport = "虹桥", boardingGate = "B26"),
            MijiaCard(id = "mijia_test", data = MijiaActionData(actionName = "设备守护", suggestionText = "书房加湿器缺水", deviceId = "humidifier_1", targetState = false)),
            MusicCard(id = "music_test", data = MusicRecommendData(songTitle = "阳光灿烂", artist = "自然声", tag = "活力精选")),
            NewsCard(id = "news_test", data = NewsItemData(title = "科技新突破", source = "小米新闻", publishTimeAgo = "10分钟前"))
        )

        val originalData = BriefingData(
            timeSlot = TimeSlot.MORNING,
            cards = cards,
            speechText = "测试小爱播报词",
            generatedTimestamp = now
        )

        cache.saveBriefingData(originalData)

        val restored = cache.getLatestBriefingData()
        assertNotNull(restored)
        assertEquals(TimeSlot.MORNING, restored.timeSlot)
        assertEquals("测试小爱播报词", restored.speechText)
        assertEquals(9, restored.cards.size)

        // 验证关键卡片字段
        val rainbow = restored.cards.find { it is RainbowCard } as? RainbowCard
        assertNotNull(rainbow)
        assertEquals(420, rainbow?.data?.calories)
        assertEquals(8800, rainbow?.data?.steps)

        val sleep = restored.cards.find { it is SleepCard } as? SleepCard
        assertNotNull(sleep)
        assertEquals(92, sleep?.data?.score)
        assertEquals(56, sleep?.data?.restingHeartRate)

        val train = restored.cards.find { it is TrainCard } as? TrainCard
        assertNotNull(train)
        assertEquals("G1234", train?.trainNo)
        assertEquals("14B", train?.checkInGate)

        val flight = restored.cards.find { it is FlightCard } as? FlightCard
        assertNotNull(flight)
        assertEquals("MU5101", flight?.flightNo)
        assertEquals("B26", flight?.boardingGate)
    }

    @Test
    fun `BriefingPreferences 偏好配置正常读写与卡片可见性控制`() {
        val prefs = BriefingPreferences(mockContext)

        assertTrue("默认开启闹钟联动", prefs.alarmLinkageEnabled)
        prefs.alarmLinkageEnabled = false
        assertFalse(prefs.alarmLinkageEnabled)

        assertEquals("07:00", prefs.morningTime)
        prefs.morningTime = "06:45"
        assertEquals("06:45", prefs.morningTime)

        assertEquals("茉莉", prefs.voice)
        prefs.voice = "甜美女声"
        assertEquals("甜美女声", prefs.voice)

        assertTrue(prefs.isCardVisible(BriefingPreferences.CARD_RINGS))
        prefs.setCardVisible(BriefingPreferences.CARD_RINGS, false)
        assertFalse(prefs.isCardVisible(BriefingPreferences.CARD_RINGS))

        assertFalse("本地模型默认关闭", prefs.localModelEnabled)
        prefs.localModelEnabled = true
        assertTrue(prefs.localModelEnabled)

        assertEquals(HealthProvider.XIAOMI, prefs.healthProvider)
        prefs.healthProvider = HealthProvider.SAMSUNG
        assertEquals(HealthProvider.SAMSUNG, prefs.healthProvider)

        assertEquals(MusicProvider.QQ_MUSIC, prefs.musicProvider)
        prefs.musicProvider = MusicProvider.NETEASE
        assertEquals(MusicProvider.NETEASE, prefs.musicProvider)
    }

    @Test
    fun `BriefingRepository 刷新流水线生成卡片并依据时效动态排序且成功存入预排缓存`() = runBlocking {
        val mockHealthDb = mockk<HealthDbHelper>(relaxed = true)
        val mockAssistantDb = mockk<PersonalAssistantDb>(relaxed = true)
        val mockWeather = mockk<WeatherProviderClient>(relaxed = true)
        val rankingEngine = ProximityRankingEngine()
        val speechGen = XiaoAiSpeechGenerator()
        val cache = PreRenderCache(mockContext)
        // 固定时段为晨间，避免测试受运行时刻影响
        val timeSlotMgr = mockk<TimeSlotManager>()
        every { timeSlotMgr.getTimeSlot(any<Long>()) } returns TimeSlot.MORNING

        every { mockHealthDb.readLatestSleep() } returns SleepRecord(score = 88, durationMinutes = 460)
        every { mockHealthDb.readTodayActivityRings() } returns RainbowRingsData(calories = 300, steps = 5000)
        every { mockWeather.getWeather() } returns WeatherData(temp = 20, condition = "晴朗 ☀️", city = "海淀区")
        every { mockAssistantDb.readActiveTravels(any()) } returns emptyList()

        val repository = BriefingRepository(
            context = mockContext,
            healthDbHelper = mockHealthDb,
            assistantDb = mockAssistantDb,
            weatherClient = mockWeather,
            preRenderCache = cache,
            timeSlotManager = timeSlotMgr,
            rankingEngine = rankingEngine,
            speechGenerator = speechGen
        )

        val briefingData = repository.refreshBriefing()
        assertNotNull(briefingData)
        assertTrue(briefingData.cards.isNotEmpty())
        assertTrue(briefingData.speechText.contains("睡眠得分 88 分") || briefingData.speechText.contains("88 分"))

        // 验证预排缓存已同步存储，保障 0ms 冷启动闪电首帧
        val expectedGreeting = io.github.ericfl1998.hyperbrief.engine.GreetingClock.greeting(java.time.LocalTime.now().hour)
        val cached = repository.getCachedBriefing()
        assertEquals(io.github.ericfl1998.hyperbrief.engine.GreetingClock.normalizeGreeting(briefingData.speechText, java.time.LocalTime.now().hour), cached.speechText)
        assertEquals(briefingData.cards.size, cached.cards.size)

        every { timeSlotMgr.getTimeSlot(any<Long>()) } returns TimeSlot.AFTERNOON
        val afternoon = repository.getCachedBriefing()
        assertEquals(TimeSlot.AFTERNOON, afternoon.timeSlot)
        assertTrue(afternoon.speechText.startsWith(expectedGreeting))
        assertFalse(afternoon.speechText.contains("睡眠"))
        assertTrue(afternoon.cards.any { it is SleepCard })
    }

    @Test
    fun `提醒列表迁移现有时间并持久化任意时间和空列表`() {
        val prefs = BriefingPreferences(mockContext)
        prefs.morningTime = "06:45"
        assertEquals(listOf("06:45", "17:30", "22:00"), prefs.reminderTimes)
        prefs.reminderTimes = listOf("23:59", "00:00", "12:37", "12:37", "25:00")
        assertEquals(listOf("00:00", "12:37", "23:59"), BriefingPreferences(mockContext).reminderTimes)
        prefs.reminderTimes = emptyList()
        assertTrue(BriefingPreferences(mockContext).reminderTimes.isEmpty())
    }

    @Test
    fun `切换健康提供商后分别更新的睡眠和活动数据均带正确来源`() = runBlocking {
        val mockHealthDb = mockk<HealthDbHelper>(relaxed = true)
        every { mockHealthDb.readLatestSleep() } returns SleepRecord(score = 99)
        val preferences = BriefingPreferences(mockContext)
        preferences.healthProvider = HealthProvider.SAMSUNG
        val hookCache = HookDataCache(mockContext)
        hookCache.saveHealthWidget("步数 6200/8000|活动时间 42/60|活动热量 280/500", HealthProvider.SAMSUNG.key)
        hookCache.saveHealthWidget("睡眠评分 86|睡眠时长 7小时20分", HealthProvider.SAMSUNG.key)
        val repository = BriefingRepository(
            context = mockContext,
            healthDbHelper = mockHealthDb,
            assistantDb = mockk(relaxed = true),
            weatherClient = mockk(relaxed = true),
            preferences = preferences,
            hookDataCache = hookCache
        )
        val updated = repository.refreshBriefing()
        val activity = updated.cards.filterIsInstance<RainbowCard>().single()
        val sleep = updated.cards.filterIsInstance<SleepCard>().single()
        assertEquals(HealthProvider.SAMSUNG, activity.provider)
        assertEquals(6200, activity.data.steps)
        assertEquals(HealthProvider.SAMSUNG, sleep.provider)
        assertEquals(86, sleep.data.score)
        preferences.healthProvider = HealthProvider.VIVO
        assertTrue(repository.getCachedBriefing().cards.none { it is RainbowCard || it is SleepCard })
    }

    @Test
    fun `出行卡片结合高德通勤路况生成建议出发时间并写入简报`() = runBlocking {
        val now = System.currentTimeMillis()
        val dep = now + 6 * 60 * 60_000L
        val mockHealthDb = mockk<HealthDbHelper>(relaxed = true)
        val mockAssistantDb = mockk<PersonalAssistantDb>(relaxed = true)
        val mockWeather = mockk<WeatherProviderClient>(relaxed = true)
        val timeSlotMgr = mockk<TimeSlotManager>()
        every { timeSlotMgr.getTimeSlot(any<Long>()) } returns TimeSlot.AFTERNOON
        every { mockWeather.getWeather() } returns WeatherData(temp = 18, condition = "晴")
        every { mockAssistantDb.readActiveTravels(any()) } returns listOf(TravelTicketData(
            ticketType = "TRAIN",
            code = "TEST",
            depTime = dep,
            fromStation = "奉化",
            toStation = "上海"
        ))
        assertTrue(
            HookDataCache(mockContext).saveCommuteRoute(
                """{"routeKey":"travel:TEST:$dep","originName":"家","destinationName":"奉化站","durationMinutes":28,"condition":"缓行","suggestion":""}""",
                now
            )
        )
        val repository = BriefingRepository(
            context = mockContext,
            healthDbHelper = mockHealthDb,
            assistantDb = mockAssistantDb,
            weatherClient = mockWeather,
            timeSlotManager = timeSlotMgr
        )

        val briefing = repository.refreshBriefing(notify = false)
        val train = briefing.cards.filterIsInstance<TrainCard>().single()
        assertEquals(dep - (25 + 28 + 8) * 60_000L, train.leaveByTime)
        assertEquals(28, train.commuteMinutes)
        assertEquals("缓行", train.trafficCondition)
        val expectedClock = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
            .format(java.util.Date(train.leaveByTime))
        assertTrue(briefing.speechText.contains(expectedClock))
        assertTrue(briefing.speechText.contains("从家里出发"))
    }

    @Test
    fun `多个换乘行程生成多张出行卡片且换乘段不重复计算家到车站通勤`() = runBlocking {
        val now = System.currentTimeMillis()
        val dep1 = now + 5 * 60 * 60_000L
        val dep2 = dep1 + 48 * 60_000L
        val mockHealthDb = mockk<HealthDbHelper>(relaxed = true)
        val mockAssistantDb = mockk<PersonalAssistantDb>(relaxed = true)
        val mockWeather = mockk<WeatherProviderClient>(relaxed = true)
        val timeSlotMgr = mockk<TimeSlotManager>()
        every { timeSlotMgr.getTimeSlot(any<Long>()) } returns TimeSlot.AFTERNOON
        every { mockWeather.getWeather() } returns WeatherData(temp = 18, condition = "晴")
        every { mockAssistantDb.readActiveTravels(any()) } returns listOf(
            TravelTicketData(
                ticketType = "TRAIN",
                code = "T7508",
                depTime = dep1,
                fromStation = "奉化",
                toStation = "宁波"
            ),
            TravelTicketData(
                ticketType = "TRAIN",
                code = "V848",
                depTime = dep2,
                fromStation = "宁波",
                toStation = "衢州"
            )
        )
        assertTrue(
            HookDataCache(mockContext).saveCommuteRoute(
                """{"routeKey":"travel:T7508:$dep1","originName":"家","destinationName":"奉化站","durationMinutes":28,"condition":"缓行","suggestion":""}""",
                now
            )
        )
        val repository = BriefingRepository(
            context = mockContext,
            healthDbHelper = mockHealthDb,
            assistantDb = mockAssistantDb,
            weatherClient = mockWeather,
            timeSlotManager = timeSlotMgr
        )

        val briefing = repository.refreshBriefing(notify = false)
        val trains = briefing.cards.filterIsInstance<TrainCard>()
        assertEquals(listOf("T7508", "V848"), trains.map { it.trainNo })
        assertTrue(trains.first().leaveByTime > 0L)
        assertEquals(0L, trains.last().leaveByTime)
        assertEquals(0, trains.last().commuteMinutes)
    }

    @Test
    fun `AlarmTriggerReceiver 收到闹钟关闭广播时能正常识别 Action`() {
        var callbackInvoked = false
        val testReceiver = object : AlarmTriggerReceiver() {
            override fun onAlarmDismissed(context: Context, intent: Intent) {
                callbackInvoked = true
            }
        }

        val intent = mockk<Intent>(relaxed = true)
        every { intent.action } returns "action.alarm_cancel"
        testReceiver.onReceive(mockContext, intent)
        assertTrue("闹钟取消广播必须触发流水线回调", callbackInvoked)
    }
}
