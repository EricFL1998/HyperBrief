package com.xiaomi.nowbrief.data.source

import android.content.Context
import com.xiaomi.nowbrief.data.model.*
import com.xiaomi.nowbrief.engine.ProximityRankingEngine
import com.xiaomi.nowbrief.engine.TimeSlotManager
import com.xiaomi.nowbrief.engine.XiaoAiSpeechGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 聚合官方数据源 → 动态排序 → 生成小爱播报 → 写预排缓存。
 *
 * 原则：任何一个数据源读不到，就不生成对应卡片，绝不用虚构数据填空。
 * 当没有任何数据源可用时直接返回空简报，并在 UI 侧呈现规范的空状态引导。
 */
class BriefingRepository(
    private val context: Context,
    private val healthDbHelper: HealthDbHelper = HealthDbHelper(),
    private val assistantDb: PersonalAssistantDb = PersonalAssistantDb(),
    private val weatherClient: WeatherProviderClient = WeatherProviderClient(context),
    private val calendarProvider: CalendarEventProvider = CalendarEventProvider(context),
    private val inbox: SuggestionInbox = SuggestionInbox(context),
    private val preRenderCache: PreRenderCache = PreRenderCache(context),
    private val timeSlotManager: TimeSlotManager = TimeSlotManager(),
    private val rankingEngine: ProximityRankingEngine = ProximityRankingEngine(),
    private val speechGenerator: XiaoAiSpeechGenerator = XiaoAiSpeechGenerator(),
    private val mijiaDeviceCache: MijiaDeviceCache = MijiaDeviceCache(context),
    private val preferences: BriefingPreferences = BriefingPreferences(context),
    private val publisher: BriefingPublisher = BriefingPublisher(context)
) {

    fun getCachedBriefing(): BriefingData {
        return preRenderCache.getLatestBriefingData()
    }

    suspend fun refreshBriefing(): BriefingData = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val currentSlot = timeSlotManager.getTimeSlot(now)

        // 1. 先请求健康 App 同步，再只读数据库
        healthDbHelper.sendSyncBroadcast(context)
        val sleepRecord = healthDbHelper.readLatestSleep()
        val ringsData = healthDbHelper.readTodayActivityRings()

        // 醒来时间只在后台线程读一次，结果缓存给主线程的调度器使用
        val wakeTime = healthDbHelper.readLatestWakeTime()
        preferences.suggestedMorningTime = BedtimeProvider.suggestMorning(
            wakeMillis = wakeTime ?: 0L,
            nowMillis = now,
            fallback = preferences.morningTime
        )

        // 2. 天气
        val weatherData = weatherClient.getWeather()

        // 3. 行程（智能助理 travel_table_crgt）
        val travel = assistantDb.readActiveTravel(now)
        val travelCard: BriefingCard? = travel?.let { ticket ->
            if (ticket.isFlight) {
                FlightCard(
                    id = "flight_${ticket.code}_${ticket.depTime}",
                    flightNo = ticket.code,
                    depTime = ticket.depTime,
                    depAirport = ticket.fromStation,
                    arrAirport = ticket.toStation,
                    boardingGate = ticket.gate,
                    counter = "",
                    seat = ticket.seat
                )
            } else {
                TrainCard(
                    id = "train_${ticket.code}_${ticket.depTime}",
                    trainNo = ticket.code,
                    depTime = ticket.depTime,
                    fromStation = ticket.fromStation,
                    toStation = ticket.toStation,
                    checkInGate = ticket.gate,
                    waitingRoom = ticket.waitingRoom,
                    seat = ticket.seat
                )
            }
        }

        // 4. 日程（系统日历）
        val meeting = calendarProvider.readNextEvent(now)

        // 5. 通知收件箱里的建议（小爱建议 / 米家 / 音乐 / 新闻）
        val commuteCard = inbox.latest(SuggestionCategory.COMMUTE)?.let { entry ->
            CommuteSuggestionParser.parse(entry.title, entry.body)?.let { CommuteCard(data = it) }
        }
        val mijiaCard = buildMijiaCard(inbox.latest(SuggestionCategory.DEVICE))
        val musicCard = inbox.latest(SuggestionCategory.MUSIC)?.let { entry ->
            MusicSuggestionParser.parse(entry.title, entry.body)?.let { MusicCard(data = it) }
        }
        val newsCard = inbox.latest(SuggestionCategory.NEWS)?.let { entry ->
            NewsCard(
                data = NewsItemData(
                    title = entry.title.ifBlank { entry.body },
                    source = entry.packageName,
                    publishTimeAgo = ""
                )
            )
        }

        // 6. 组装并动态排序（权重由 ProximityRankingEngine 统一计算）
        val rawCards = buildList {
            ringsData?.let { add(RainbowCard(data = it)) }
            sleepRecord?.let { add(SleepCard(data = it)) }
            weatherData?.let { add(WeatherCard(data = it)) }
            commuteCard?.let { add(it) }
            travelCard?.let { add(it) }
            meeting?.let { add(it) }
            mijiaCard?.let { add(it) }
            musicCard?.let { add(it) }
            newsCard?.let { add(it) }
        }

        if (rawCards.isEmpty()) {
            // 没有任何真实数据时不编造内容：返回空简报，也不覆盖已有缓存
            return@withContext BriefingData(timeSlot = currentSlot, generatedTimestamp = now)
        }

        val sortedCards = rankingEngine.rankCards(rawCards, now)

        val briefingContext = BriefingContext(
            timeSlot = currentSlot,
            userName = "",
            sleepScore = sleepRecord?.score ?: 0,
            sleepHours = (sleepRecord?.durationMinutes ?: 0) / 60,
            sleepMinutes = (sleepRecord?.durationMinutes ?: 0) % 60,
            temperature = weatherData?.temp,
            tempCondition = weatherData?.condition.orEmpty(),
            firstEventTitle = meeting?.title,
            firstEventTime = meeting?.let { formatTime(it.startTime) },
            trainNo = travelCard?.let { (it as? TrainCard)?.trainNo },
            flightNo = travelCard?.let { (it as? FlightCard)?.flightNo },
            songTitle = musicCard?.data?.songTitle,
            deviceNotice = mijiaCard?.data?.takeIf { it.isExecutable }?.let { buildDeviceNotice(it) },
            newsHighlight = newsCard?.data?.title,
            weatherAlert = weatherData?.alert,
            commuteSummary = commuteCard?.data?.takeIf { it.durationMinutes > 0 }?.let {
                "${it.durationMinutes} 分钟${if (it.condition.isNotBlank()) "，${it.condition}" else ""}"
            }
        )
        val speechText = speechGenerator.generate(briefingContext)

        val newBriefingData = BriefingData(
            timeSlot = currentSlot,
            cards = sortedCards,
            speechText = speechText,
            generatedTimestamp = now
        )

        preRenderCache.saveBriefingData(newBriefingData)
        publisher.publish(newBriefingData)
        newBriefingData
    }

    private fun buildMijiaCard(entry: SuggestionEntry?): MijiaCard? {
        entry ?: return null
        val parsed = MijiaSuggestionParser.parse(entry.title, entry.body) ?: return null
        val deviceId = mijiaDeviceCache.resolveDeviceId(parsed.deviceName)
        return MijiaCard(
            data = parsed.copy(
                deviceId = deviceId.orEmpty(),
                isExecutable = !deviceId.isNullOrBlank()
            )
        )
    }

    private fun buildDeviceNotice(data: MijiaActionData): String {
        val device = data.deviceName.ifBlank { "设备" }
        val action = data.actionName.ifBlank { data.suggestionText }
        return if (action.contains(device)) action else "建议$action（$device）"
    }

    private fun formatTime(timestamp: Long): String {
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
    }
}
