package com.xiaomi.nowbrief.data.source

import android.content.Context
import com.xiaomi.nowbrief.data.model.*
import com.xiaomi.nowbrief.engine.ProximityRankingEngine
import com.xiaomi.nowbrief.engine.TimeSlotManager
import com.xiaomi.nowbrief.engine.XiaoAiSpeechGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class BriefingRepository(
    private val context: Context,
    private val healthDbHelper: HealthDbHelper = HealthDbHelper(),
    private val assistantDb: PersonalAssistantDb = PersonalAssistantDb(),
    private val weatherClient: WeatherProviderClient = WeatherProviderClient(context),
    private val preRenderCache: PreRenderCache = PreRenderCache(context),
    private val timeSlotManager: TimeSlotManager = TimeSlotManager(),
    private val rankingEngine: ProximityRankingEngine = ProximityRankingEngine(),
    private val speechGenerator: XiaoAiSpeechGenerator = XiaoAiSpeechGenerator()
) {

    fun getCachedBriefing(): BriefingData {
        return preRenderCache.getLatestBriefingData()
    }

    suspend fun refreshBriefing(): BriefingData = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val currentSlot = timeSlotManager.getTimeSlot(now)

        // 1. 读取健康与睡眠数据
        val sleepRecord = healthDbHelper.readLatestSleep() ?: SleepRecord()
        val ringsData = healthDbHelper.readTodayActivityRings() ?: RainbowRingsData(
            calories = 380,
            caloriesTarget = 500,
            steps = 6200,
            stepsTarget = 8000,
            standHours = 9,
            standHoursTarget = 12
        )

        // 2. 读取气象数据
        val weatherData = weatherClient.getWeather() ?: WeatherData(
            temp = 18,
            condition = "晴转多云 ⛅",
            feelTemp = 17,
            wind = "东北风 2级",
            tempMin = 12,
            tempMax = 20,
            city = "海淀区",
            aqi = 28,
            aqiText = "优"
        )

        // 3. 读取行程数据 (高铁/航班)
        val activeTravel = assistantDb.readActiveTravel(minDepTime = now - 7200000L)
        val travelCard: BriefingCard? = if (activeTravel != null) {
            if (activeTravel.isFlight) {
                FlightCard(
                    id = "flight_${activeTravel.number}",
                    flightNo = activeTravel.number,
                    depTime = activeTravel.depTime,
                    depAirport = activeTravel.fromStation,
                    arrAirport = activeTravel.toStation,
                    boardingGate = activeTravel.seatOrGate
                )
            } else {
                TrainCard(
                    id = "train_${activeTravel.number}",
                    trainNo = activeTravel.number,
                    depTime = activeTravel.depTime,
                    fromStation = activeTravel.fromStation,
                    toStation = activeTravel.toStation,
                    checkInGate = activeTravel.seatOrGate
                )
            }
        } else {
            TrainCard(
                id = "train_g1234",
                trainNo = "G1234",
                depTime = now + 3600000L * 3,
                fromStation = "北京南",
                toStation = "上海虹桥",
                checkInGate = "14B"
            )
        }

        // 4. 通勤、米家、音乐、新闻数据
        val commuteCard = CommuteCard()
        val mijiaCard = MijiaCard()
        val musicCard = MusicCard()
        val newsCard = NewsCard()

        // 5. 组合全量卡片并基于时效动态加权排序
        val rawCards = mutableListOf<BriefingCard>()
        rawCards.add(RainbowCard(data = ringsData))
        rawCards.add(SleepCard(data = sleepRecord))
        rawCards.add(WeatherCard(data = weatherData))
        rawCards.add(commuteCard)
        travelCard?.let { rawCards.add(it) }
        rawCards.add(mijiaCard)
        rawCards.add(musicCard)
        rawCards.add(newsCard)

        val sortedCards = rankingEngine.rankCards(rawCards, now)

        // 6. 生成自然生活晨报播报词
        val briefingContext = BriefingContext(
            timeSlot = currentSlot,
            userName = "",
            sleepScore = sleepRecord.score,
            sleepHours = sleepRecord.durationMinutes / 60,
            sleepMinutes = sleepRecord.durationMinutes % 60,
            temperature = weatherData.temp,
            tempCondition = weatherData.condition,
            trainNo = if (travelCard is TrainCard) travelCard.trainNo else null,
            flightNo = if (travelCard is FlightCard) travelCard.flightNo else null,
            firstEventTitle = "产品架构研讨会",
            firstEventTime = "09:30",
            songTitle = musicCard.data.songTitle,
            deviceNotice = mijiaCard.data.summary,
            newsHighlight = newsCard.data.title
        )
        val speechText = speechGenerator.generate(briefingContext)

        val newBriefingData = BriefingData(
            timeSlot = currentSlot,
            cards = sortedCards,
            speechText = speechText,
            generatedTimestamp = now
        )

        // 7. 写入预排缓存，保障下一次冷启动 0ms 闪电展示
        preRenderCache.saveBriefingData(newBriefingData)

        newBriefingData
    }
}
