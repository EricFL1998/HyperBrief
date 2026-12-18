package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.content.SharedPreferences
import io.github.ericfl1998.hyperbrief.data.model.*
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PreRenderCacheRoundTripTest {

    private val sharedPrefsMap = mutableMapOf<String, Any>()
    private val mockEditor = mockk<SharedPreferences.Editor>(relaxed = true)
    private val mockPrefs = mockk<SharedPreferences>(relaxed = true)
    private val mockContext = mockk<Context>(relaxed = true)

    @Before
    fun setUp() {
        sharedPrefsMap.clear()
        every { mockContext.getSharedPreferences(any(), any()) } returns mockPrefs
        every { mockPrefs.getString(any<String>(), any()) } answers {
            (sharedPrefsMap[firstArg<String>()] as? String) ?: secondArg<String?>()
        }
        every { mockPrefs.getBoolean(any<String>(), any()) } answers {
            (sharedPrefsMap[firstArg<String>()] as? Boolean) ?: secondArg<Boolean>()
        }
        every { mockPrefs.getLong(any<String>(), any()) } answers {
            (sharedPrefsMap[firstArg<String>()] as? Long) ?: secondArg<Long>()
        }
        every { mockEditor.putLong(any(), any()) } answers {
            sharedPrefsMap[firstArg<String>()] = secondArg<Long>()
            mockEditor
        }
        every { mockEditor.putString(any(), any()) } answers {
            sharedPrefsMap[firstArg<String>()] = secondArg<String>()
            mockEditor
        }
        every { mockEditor.putBoolean(any(), any()) } answers {
            sharedPrefsMap[firstArg<String>()] = secondArg<Boolean>()
            mockEditor
        }
        every { mockEditor.apply() } answers { }
        every { mockPrefs.edit() } returns mockEditor
    }

    @Test
    fun `全部卡片类型逐字段往返不丢数据`() {
        val now = 1730788200000L
        val cards = listOf(
            MeetingCard(
                id = "meeting_1",
                title = "项目终审会",
                startTime = now,
                endTime = now + 5400000L,
                location = "5 号楼 302",
                leaveByTime = now - 20 * 60_000L,
                commuteMinutes = 18,
                trafficCondition = "畅通"
            ),
            TrainCard(
                id = "train_1",
                trainNo = "G1234",
                depTime = now,
                arrTime = now + 7200000L,
                fromStation = "北京南",
                toStation = "上海虹桥",
                checkInGate = "14B",
                waitingRoom = "2F",
                seat = "05车12F",
                leaveByTime = now - 61 * 60_000L,
                commuteMinutes = 28,
                trafficCondition = "缓行"
            ),
            FlightCard(
                id = "flight_1",
                flightNo = "MU5101",
                depTime = now,
                arrTime = now + 7200000L,
                depAirport = "大兴",
                arrAirport = "虹桥",
                boardingGate = "B26",
                counter = "H12",
                seat = "32A",
                leaveByTime = now - 170 * 60_000L,
                commuteMinutes = 35,
                trafficCondition = "拥堵"
            ),
            WeatherCard(
                data = WeatherData(
                    temp = 0,
                    condition = "小雪",
                    feelTemp = -2,
                    wind = "北风 4-5级",
                    tempMin = -5,
                    tempMax = 1,
                    city = "海淀区",
                    aqi = 42,
                    aqiText = "良",
                    alert = "寒潮蓝色预警"
                )
            ),
            DestinationWeatherCard(
                destination = "上海虹桥",
                travelTime = now + 86_400_000L,
                dateLabel = "明天",
                data = WeatherData(
                    temp = 9,
                    condition = "小雨转阴",
                    wind = "东北风 12km/h",
                    tempMin = 4,
                    tempMax = 9,
                    city = "上海市",
                    aqi = 55,
                    aqiText = "良"
                ),
                clothingAdvice = "厚外套或大衣，有雨，记得带伞",
                daysAway = 1
            ),
            SleepCard(
                data = SleepRecord(
                    score = 82,
                    durationMinutes = 430,
                    deepSleepMinutes = 120,
                    remSleepMinutes = 80,
                    lightSleepMinutes = 230,
                    restingHeartRate = 57
                )
            ),
            RainbowCard(data = RainbowRingsData(calories = 120, steps = 3400, standHours = 4)),
            CommuteCard(
                data = CommuteData(
                    durationMinutes = 28,
                    routeName = "四环主路",
                    condition = "缓行",
                    suggestion = "建议 08:35 前出发"
                ),
                purpose = "前往奉化站",
                targetId = "train_1",
                targetTime = now,
                leaveByTime = now - 61 * 60_000L
            ),
            MijiaCard(
                data = MijiaActionData(
                    deviceId = "did_1",
                    deviceName = "电脑",
                    actionName = "关闭客厅的电脑",
                    suggestionText = "已待机 7 小时",
                    isExecutable = true,
                    targetState = false
                )
            ),
            MusicCard(
                data = MusicRecommendData(
                    songTitle = "晨曦微风",
                    artist = "轻快木吉他",
                    coverUrl = "https://example.com/cover.jpg",
                    tag = "晨间精选"
                )
            ),
            NewsCard(
                data = NewsItemData(
                    title = "端侧 AI 提速",
                    source = "澎湃新闻",
                    publishTimeAgo = "20分钟前",
                    relatedHeadlines = listOf("第二条", "第三条")
                )
            ),
            ExpressCard(
                parcels = listOf(
                    ExpressParcel("ZTO200", "中通快递", "ZTO", "菜鸟裹裹", "快递状态已更新", now, true)
                )
            )
        )

        val cache = PreRenderCache(mockContext)
        cache.saveBriefingData(
            BriefingData(
                timeSlot = TimeSlot.AFTERNOON,
                cards = cards,
                speechText = "测试播报",
                generatedTimestamp = now
            )
        )

        val restored = cache.getLatestBriefingData()
        assertEquals(TimeSlot.AFTERNOON, restored.timeSlot)
        assertEquals("测试播报", restored.speechText)
        assertEquals(now, restored.generatedTimestamp)
        assertEquals(cards.size, restored.cards.size)

        val meeting = restored.cards.filterIsInstance<MeetingCard>().single()
        assertEquals("项目终审会", meeting.title)
        assertEquals(now + 5400000L, meeting.endTime)
        assertEquals("5 号楼 302", meeting.location)
        assertEquals(now - 20 * 60_000L, meeting.leaveByTime)
        assertEquals(18, meeting.commuteMinutes)
        assertEquals("畅通", meeting.trafficCondition)
        val commute = restored.cards.filterIsInstance<CommuteCard>().single()
        assertEquals("前往奉化站", commute.purpose)
        assertEquals("train_1", commute.targetId)
        assertEquals(now, commute.targetTime)
        assertEquals(now - 61 * 60_000L, commute.leaveByTime)

        val train = restored.cards.filterIsInstance<TrainCard>().single()
        assertEquals("14B", train.checkInGate)
        assertEquals("2F", train.waitingRoom)
        assertEquals("05车12F", train.seat)
        assertEquals(now - 61 * 60_000L, train.leaveByTime)
        assertEquals(28, train.commuteMinutes)
        assertEquals("缓行", train.trafficCondition)

        val flight = restored.cards.filterIsInstance<FlightCard>().single()
        assertEquals("H12", flight.counter)
        assertEquals("32A", flight.seat)
        assertEquals(now - 170 * 60_000L, flight.leaveByTime)
        assertEquals(35, flight.commuteMinutes)
        assertEquals("拥堵", flight.trafficCondition)

        val weather = restored.cards.filterIsInstance<WeatherCard>().single().data
        assertEquals(0, weather.temp)
        assertEquals(-2, weather.feelTemp)
        assertEquals(42, weather.aqi)
        assertEquals("寒潮蓝色预警", weather.alert)

        val destinationWeather = restored.cards.filterIsInstance<DestinationWeatherCard>().single()
        assertEquals("上海虹桥", destinationWeather.destination)
        assertEquals(now + 86_400_000L, destinationWeather.travelTime)
        assertEquals("明天", destinationWeather.dateLabel)
        assertEquals("上海市", destinationWeather.data.city)
        assertEquals("小雨转阴", destinationWeather.data.condition)
        assertEquals(4, destinationWeather.data.tempMin)
        assertEquals(9, destinationWeather.data.tempMax)
        assertEquals("厚外套或大衣，有雨，记得带伞", destinationWeather.clothingAdvice)
        assertEquals(1, destinationWeather.daysAway)

        val mijia = restored.cards.filterIsInstance<MijiaCard>().single().data
        assertEquals("关闭客厅的电脑", mijia.actionName)
        assertEquals("电脑", mijia.deviceName)
        assertEquals("已待机 7 小时", mijia.suggestionText)
        assertEquals("did_1", mijia.deviceId)
        assertTrue(mijia.isExecutable)
        assertFalse(mijia.targetState)

        val music = restored.cards.filterIsInstance<MusicCard>().single().data
        assertEquals("https://example.com/cover.jpg", music.coverUrl)
        assertEquals("晨间精选", music.tag)

        val news = restored.cards.filterIsInstance<NewsCard>().single().data
        assertEquals(listOf("第二条", "第三条"), news.relatedHeadlines)
        val express = restored.cards.filterIsInstance<ExpressCard>().single()
        assertEquals("ZTO200", express.parcels.single().order)
        assertEquals("中通快递", express.parcels.single().courier)
        assertEquals("快递状态已更新", express.parcels.single().status)
        assertTrue(express.parcels.single().displayOnCard)
    }

    @Test
    fun `音乐提供商和播放标识经过缓存仍完整`() {
        val cards = listOf(
            MusicCard(data = MusicRecommendData(songTitle = "推荐歌曲", tag = "每日推荐", songId = "123", source = MusicSource.RECOMMENDATION)),
            MusicCard(id = "another", data = MusicRecommendData(songTitle = "最近播放", provider = MusicProvider.NETEASE, source = MusicSource.MEDIA_SESSION))
        )
        val cache = PreRenderCache(mockContext)
        cache.saveBriefingData(BriefingData(cards = cards))
        assertEquals(cards, cache.getLatestBriefingData().cards)
    }

    @Test
    fun `音乐快照按服务商和日期读取且每日推荐优先`() {
        val now = 1730788200000L
        val cache = HookDataCache(mockContext)
        val daily = """{"songId":"123","songTitle":"每日歌曲","tag":"每日推荐"}"""
        val guess = """{"songId":"456","songTitle":"猜你喜欢","tag":"猜你喜欢"}"""
        assertTrue(cache.saveMusicRecommendation(daily, now))
        assertTrue(cache.saveMusicRecommendation(guess, now))
        assertFalse(cache.saveMusicRecommendation(daily, now))
        assertEquals("123", cache.readMusicRecommendation(MusicProvider.QQ_MUSIC, now)?.songId)
        val secondGuess = """{"songId":"789","songTitle":"另一首歌","tag":"猜你喜欢"}"""
        assertTrue(cache.saveMusicRecommendation(secondGuess, now))
        assertEquals(listOf("123", "789", "456"), cache.readMusicRecommendations(MusicProvider.QQ_MUSIC, now).map { it.songId })
        assertNull(cache.readMusicRecommendation(MusicProvider.NETEASE, now))
        assertNull(cache.readMusicRecommendation(MusicProvider.QQ_MUSIC, now + 86400000L))
        assertTrue(cache.saveMusicRecommendation(guess, now + 86400000L))
        assertEquals("456", cache.readMusicRecommendation(MusicProvider.QQ_MUSIC, now + 86400000L)?.songId)
    }

    @Test
    fun `健康卡片来源与活动分钟经过缓存仍完整`() {
        val cache = PreRenderCache(mockContext)
        val cards = listOf(
            RainbowCard(data = RainbowRingsData(steps = 6250, activeMinutes = 48, activeMinutesTarget = 60), provider = HealthProvider.SAMSUNG),
            SleepCard(data = SleepRecord(score = 82, durationMinutes = 430), provider = HealthProvider.SAMSUNG)
        )
        cache.saveBriefingData(BriefingData(cards = cards))
        val restored = cache.getLatestBriefingData().cards
        assertEquals(cards, restored)
    }

    @Test
    fun `温度缺省与 0 度在缓存中可区分`() {
        val cache = PreRenderCache(mockContext)
        cache.saveBriefingData(
            BriefingData(
                timeSlot = TimeSlot.MORNING,
                cards = listOf(
                    WeatherCard(id = "w0", data = WeatherData(temp = 0)),
                    WeatherCard(id = "w_null", data = WeatherData(temp = null))
                ),
                speechText = "x"
            )
        )

        val restored = cache.getLatestBriefingData().cards.filterIsInstance<WeatherCard>()
        assertEquals(0, restored.first { it.id == "w0" }.data.temp)
        assertNull(restored.first { it.id == "w_null" }.data.temp)
    }
}
