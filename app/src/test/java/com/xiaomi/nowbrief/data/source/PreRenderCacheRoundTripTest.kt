package com.xiaomi.nowbrief.data.source

import android.content.Context
import android.content.SharedPreferences
import com.xiaomi.nowbrief.data.model.*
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
                location = "5 号楼 302"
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
                seat = "05车12F"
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
                seat = "32A"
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
                )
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
            )
        )

        val cache = PreRenderCache(mockContext)
        cache.saveBriefingData(
            BriefingData(
                timeSlot = TimeSlot.AFTERNOON,
                cards = cards,
                speechText = "测试播报",
                generatedTimestamp = now,
                isSampleData = true
            )
        )

        val restored = cache.getLatestBriefingData()
        assertEquals(TimeSlot.AFTERNOON, restored.timeSlot)
        assertEquals("测试播报", restored.speechText)
        assertEquals(now, restored.generatedTimestamp)
        assertTrue(restored.isSampleData)
        assertEquals(cards.size, restored.cards.size)

        val meeting = restored.cards.filterIsInstance<MeetingCard>().single()
        assertEquals("项目终审会", meeting.title)
        assertEquals(now + 5400000L, meeting.endTime)
        assertEquals("5 号楼 302", meeting.location)

        val train = restored.cards.filterIsInstance<TrainCard>().single()
        assertEquals("14B", train.checkInGate)
        assertEquals("2F", train.waitingRoom)
        assertEquals("05车12F", train.seat)

        val flight = restored.cards.filterIsInstance<FlightCard>().single()
        assertEquals("H12", flight.counter)
        assertEquals("32A", flight.seat)

        val weather = restored.cards.filterIsInstance<WeatherCard>().single().data
        assertEquals(0, weather.temp)
        assertEquals(-2, weather.feelTemp)
        assertEquals(42, weather.aqi)
        assertEquals("寒潮蓝色预警", weather.alert)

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
