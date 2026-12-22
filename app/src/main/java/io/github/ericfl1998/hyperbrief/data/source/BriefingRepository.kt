package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import io.github.ericfl1998.hyperbrief.data.model.*
import io.github.ericfl1998.hyperbrief.engine.ProximityRankingEngine
import io.github.ericfl1998.hyperbrief.engine.TimeSlotManager
import io.github.ericfl1998.hyperbrief.engine.XiaoAiSpeechGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    private val hookDataCache: HookDataCache = HookDataCache(context),
    private val publisher: BriefingPublisher = BriefingPublisher(context)
) {

    fun getCachedBriefing(): BriefingData {
        val cached = preRenderCache.getLatestBriefingData()
        val provider = preferences.healthProvider
        val cards = cached.cards.filter { card ->
            when (card) {
                is RainbowCard -> card.provider == provider
                is SleepCard -> card.provider == provider
                is MusicCard -> card.data.provider == preferences.musicProvider &&
                    (card.data.source != MusicSource.ENTRY || card.data.songTitle.isBlank())
                else -> true
            }
        }
        val visibleCards = cards.filter(::isVisible)
        val now = System.currentTimeMillis()
        val currentSlot = timeSlotManager.getTimeSlot(now)
        val sameCards = cached.cards.map { it.id } == visibleCards.map { it.id }
        val currentHour = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).hour
        val speechText = if (sameCards && cached.timeSlot == currentSlot && cached.speechText.isNotBlank()) {
            io.github.ericfl1998.hyperbrief.engine.GreetingClock.normalizeGreeting(cached.speechText, currentHour)
        } else {
            speechGenerator.generateFromCards(currentSlot, visibleCards, now)
        }
        return cached.copy(timeSlot = currentSlot, cards = visibleCards, speechText = speechText)
    }

    suspend fun refreshBriefing(notify: Boolean = true): BriefingData = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val currentSlot = timeSlotManager.getTimeSlot(now)

        // 1. 先请求健康 App 同步，再读取所选提供商；读不到时用对应 hook 回传的组件快照
        val healthProvider = preferences.healthProvider
        val useXiaomiHealthDb = healthProvider == HealthProvider.XIAOMI
        if (useXiaomiHealthDb) {
            healthDbHelper.sendSyncBroadcast(context)
        }
        val healthSnapshot = hookDataCache.readHealthSnapshot(healthProvider)
        val standardHealth = HealthConnectReader(context).read(healthProvider, now)
        val stressLevel = (if (useXiaomiHealthDb) healthDbHelper.readLatestStress() else null)
            ?: healthSnapshot?.stress
            ?: standardHealth?.stress
        val vendorSleep = (if (useXiaomiHealthDb) healthDbHelper.readLatestSleep() else null) ?: healthSnapshot?.sleep
        val vendorRings = (if (useXiaomiHealthDb) healthDbHelper.readTodayActivityRings() else null) ?: healthSnapshot?.rings
        val sleepRecord = standardHealth?.sleep?.let { record ->
            val stages = if (record.hasStages) record else vendorSleep?.takeIf {
                it.hasStages && kotlin.math.abs(it.durationMinutes - record.durationMinutes) <= 5
            } ?: record
            record.copy(score = vendorSleep?.score ?: 0, restingHeartRate = vendorSleep?.restingHeartRate ?: 0,
                deepSleepMinutes = stages.deepSleepMinutes, lightSleepMinutes = stages.lightSleepMinutes,
                remSleepMinutes = stages.remSleepMinutes, awakeMinutes = stages.awakeMinutes)
        } ?: vendorSleep
        val ringsData = standardHealth?.rings?.let { record ->
            vendorRings?.copy(
                steps = record.steps.takeIf { it >= 0 } ?: vendorRings.steps,
                calories = record.calories.takeIf { it >= 0 } ?: vendorRings.calories
            ) ?: record
        } ?: vendorRings
        val latestWorkout = (if (useXiaomiHealthDb) healthDbHelper.readLatestWorkout(now) else null)
            ?: standardHealth?.workout
            ?: hookDataCache.readWorkout(healthProvider.key, now)

        // 醒来时间只在后台线程读一次，结果缓存给主线程的调度器使用
        val wakeTime = if (useXiaomiHealthDb) healthDbHelper.readLatestWakeTime() else null
        preferences.suggestedMorningTime = BedtimeProvider.suggestMorning(
            wakeMillis = wakeTime ?: 0L,
            nowMillis = now,
            fallback = preferences.morningTime
        )

        // 2. 天气
        val weatherData = weatherClient.getWeather()
        val weatherAlarms = WeatherAlertClassifier.classify(weatherData)
        val weatherAlertCard = weatherData?.takeIf { weatherAlarms.isNotEmpty() }
            ?.let { WeatherAlertCard(data = it, alerts = weatherAlarms) }

        // 3. 通知收件箱里的建议（高德通勤 / 米家）
        val allSuggestions = inbox.readAll()
        val recentSuggestions = allSuggestions.filter { now - it.timestamp in 0..SuggestionInbox.DEFAULT_MAX_AGE }.sortedByDescending { it.timestamp }
        val mijiaDeviceList = mijiaDeviceCache.read()
        val offlineSince = mijiaDeviceCache.reconcileOfflineStates(mijiaDeviceList, now)
        val mijiaAbnormalCard = MijiaAbnormalDetector.detect(mijiaDeviceList, allSuggestions, now, offlineSince)
            .takeIf { it.isNotEmpty() }
            ?.let { MijiaAbnormalCard(alerts = it) }
        val commuteCandidates = recentSuggestions.filter { it.category == SuggestionCategory.COMMUTE }
            .mapNotNull { CommuteSuggestionParser.parse(it.title, it.body) }.distinct().take(4)
            .mapIndexed { index, data -> CommuteCard(id = "commute_$index", data = data) }
        val mijiaCandidates = recentSuggestions.filter { it.category == SuggestionCategory.DEVICE }
            .mapNotNull { buildMijiaCard(it) }.distinctBy { it.data.deviceName to it.data.actionName }.take(5)
            .mapIndexed { index, card -> card.copy(id = "mijia_$index") }
        val commuteCard = commuteCandidates.firstOrNull()
        val mijiaCard = mijiaCandidates.firstOrNull()

        // 4. 行程（智能助理），用高德注入起终点查询“家 → 出发站/机场”的实时路线
        val routeRequester = CommuteRouteRequester(context)
        val travels = assistantDb.readActiveTravels(now).ifEmpty {
            TravelSnapshotCodec.decodeList(
                context.getSharedPreferences(HookDataCache.PREFS_NAME, Context.MODE_PRIVATE).getString("travel_snapshot", null), now
            )
        }
        data class TravelBundle(
            val ticket: TravelTicketData,
            val id: String,
            val route: CommuteRouteSnapshot?,
            val advice: TravelDepartureAdvice?,
            val card: BriefingCard,
            val commuteCard: CommuteCard?
        )
        val travelEntries = travels.mapIndexed { index, ticket ->
            val previous = travels.getOrNull(index - 1)
            val transferFromPrevious = previous != null &&
                previous.toStation.isNotBlank() && previous.toStation == ticket.fromStation &&
                ticket.depTime > previous.depTime &&
                ticket.depTime - previous.depTime <= TRANSFER_WINDOW_MS
            val id = if (ticket.isFlight) "flight_${ticket.code}_${ticket.depTime}" else "train_${ticket.code}_${ticket.depTime}"
            val routeKey = ticket.takeIf { it.depTime > now }?.let { "travel:${it.code}:${it.depTime}" }
            if (!transferFromPrevious && routeKey != null && ticket.fromStation.isNotBlank() &&
                ticket.depTime - now <= ROUTE_REQUEST_HORIZON_MS) {
                routeRequester.request(
                    routeKey,
                    ticket.fromStation,
                    if (ticket.isFlight) AmapRouteContract.KIND_FLIGHT else AmapRouteContract.KIND_TRAIN,
                    now
                )
            }
            val route = if (transferFromPrevious) null else routeKey?.let { hookDataCache.readCommuteRoute(it, now) }
            val advice = if (transferFromPrevious) null else TravelDepartureAdvisor.advise(
                depTime = ticket.depTime,
                isFlight = ticket.isFlight,
                commutes = listOfNotNull(route?.toCommuteData())
            )
            val leaveBy = advice?.leaveByTime ?: 0L
            val commuteMinutes = advice?.commuteMinutes ?: 0
            val traffic = advice?.trafficCondition.orEmpty()
            val card: BriefingCard = if (ticket.isFlight) {
                FlightCard(
                    id = id,
                    flightNo = ticket.code,
                    depTime = ticket.depTime,
                    depAirport = ticket.fromStation,
                    arrAirport = ticket.toStation,
                    boardingGate = ticket.gate,
                    counter = "",
                    seat = ticket.seat,
                    leaveByTime = leaveBy,
                    commuteMinutes = commuteMinutes,
                    trafficCondition = traffic,
                    ticketStatus = ticket.ticketStatus
                )
            } else {
                TrainCard(
                    id = id,
                    trainNo = ticket.code,
                    depTime = ticket.depTime,
                    fromStation = ticket.fromStation,
                    toStation = ticket.toStation,
                    checkInGate = ticket.gate,
                    waitingRoom = ticket.waitingRoom,
                    seat = ticket.seat,
                    leaveByTime = leaveBy,
                    commuteMinutes = commuteMinutes,
                    trafficCondition = traffic,
                    ticketStatus = ticket.ticketStatus
                )
            }
            TravelBundle(
                ticket = ticket,
                id = id,
                route = route,
                advice = advice,
                card = card,
                commuteCard = travelCommuteCard(ticket, id, route, advice, now)
            )
        }
        val travelCards = travelEntries.map { it.card }
        val travelCommuteCards = travelEntries.mapNotNull { it.commuteCard }
        val destinationWeatherCards = travels.mapIndexedNotNull { index, ticket ->
            if (ticket.depTime <= now || ticket.toStation.isBlank()) return@mapIndexedNotNull null
            val next = travels.getOrNull(index + 1)
            val transferToNext = next != null && ticket.toStation == next.fromStation &&
                next.depTime > ticket.depTime && next.depTime - ticket.depTime <= TRANSFER_WINDOW_MS
            if (transferToNext) return@mapIndexedNotNull null
            weatherClient.getDestinationWeather(ticket.toStation, ticket.depTime, now)?.let { info ->
                DestinationWeatherCard(
                    id = "destination_weather_${ticket.code}_${ticket.depTime}",
                    destination = info.destinationName,
                    travelTime = info.travelTime,
                    dateLabel = info.dateLabel,
                    data = info.data.copy(city = info.cityName),
                    clothingAdvice = info.clothingAdvice,
                    daysAway = info.daysAway
                )
            }
        }.distinctBy { it.destination to it.dateLabel }

        // 5. 日程（系统日历）；有地点时同样查询“家 → 地点”的实时路线
        val meeting = calendarProvider.readNextEvent(now)
        val meetingRouteKey = meeting?.takeIf { it.startTime > now && it.location.isNotBlank() }?.let { "meeting:${it.id}" }
        if (meeting != null && meetingRouteKey != null && meeting.startTime - now <= ROUTE_REQUEST_HORIZON_MS) {
            routeRequester.request(meetingRouteKey, meeting.location, AmapRouteContract.KIND_EVENT, now)
        }
        val meetingRoute = meetingRouteKey?.let { hookDataCache.readCommuteRoute(it, now) }
        val meetingAdvice = meeting?.let {
            TravelDepartureAdvisor.adviseForEvent(it.startTime, listOfNotNull(meetingRoute?.toCommuteData()))
        }
        val meetingCard = meeting?.copy(
            leaveByTime = meetingAdvice?.leaveByTime ?: 0L,
            commuteMinutes = meetingAdvice?.commuteMinutes ?: 0,
            trafficCondition = meetingAdvice?.trafficCondition.orEmpty()
        )
        val meetingCommuteCard = meetingCommuteCard(
            meeting = meetingCard,
            route = meetingRoute,
            advice = meetingAdvice,
            now = now
        )

        val feedbackStore = RecommendationFeedbackStore(context)
        val feedback = feedbackStore.read()
        val profile = feedbackStore.profile()
        val musicProvider = preferences.musicProvider
        val musicPackage = ServiceProviderDetector.installedPackage(context, musicProvider.packages)
        val musicCard = if (musicPackage != null) {
            runCatching { context.grantUriPermission(musicPackage, VoiceStateProvider.MUSIC_URI, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val cachedSongs = hookDataCache.readMusicRecommendations(musicProvider, now)
            val sessionMusic = if (cachedSongs.isEmpty()) MusicSessionSource(context).read(musicProvider) else null
            if (cachedSongs.isEmpty() && sessionMusic == null) {
                runCatching { MusicAutoLauncher(context).launchIfNeeded(musicProvider, now) }
            }
            val songs = cachedSongs.filterNot {
                RecommendationFeedback.isDisliked(RecommendationSubject.music(it), feedback)
            }.sortedByDescending {
                profile.affinity(RecommendationSubject.music(it)) + StressRecommendation.musicBonus(it, stressLevel)
            }
            val music = songs.firstOrNull() ?: sessionMusic?.takeUnless {
                RecommendationFeedback.isDisliked(RecommendationSubject.music(it), feedback)
            }
                ?: MusicRecommendData(provider = musicProvider)
            MusicCard(data = music, recommendations = songs.drop(1))
        } else {
            null
        }
        val newsCard = if (preferences.isCardVisible(BriefingPreferences.CARD_NEWS)) {
            val news = NewsFeedSource(context).read(now, recentSuggestions)?.items.orEmpty().filterNot {
                RecommendationFeedback.isDisliked(RecommendationSubject.news(it), feedback)
            }.sortedByDescending {
                profile.affinity(RecommendationSubject.news(it)) + StressRecommendation.newsBonus(it, stressLevel)
            }
            news.takeIf { it.isNotEmpty() }?.let { NewsCard(data = NewsItemData.fromArticles(it)) }
        } else null

        // 6. 汇总真实数据候选，交给简报决策引擎
        val expressCard = hookDataCache.readExpress().filter { it.isPendingPickup }
            .takeIf { it.isNotEmpty() }?.let { ExpressCard(parcels = it) }
        val carStore = CarDataStore(context)
        val carCards = preferences.carProviders.mapNotNull { provider ->
            val carData = when (provider) {
                CarProvider.XIAOMI -> {
                    val providerData = CarProviderClient.read(context)
                    val fresh = providerData ?: XiaomiCarDataReader.read(context, now)
                    if (fresh != null) {
                        carStore.save(CarDataCodec.encode(fresh), CarProvider.XIAOMI, now)
                        fresh
                    } else {
                        carStore.read(CarProvider.XIAOMI, now)
                    }
                }
                CarProvider.BYD -> {
                    val fresh = BydCarDataReader.read(context, now)
                    if (fresh != null) {
                        carStore.save(CarDataCodec.encode(fresh), CarProvider.BYD, now)
                        fresh
                    } else {
                        carStore.read(CarProvider.BYD, now)
                    }
                }
                CarProvider.BMW -> {
                    BmwJobScheduler.triggerIfDue(context, now)
                    val fresh = BmwCarDataReader.read(context, now)
                    if (fresh != null) {
                        carStore.save(CarDataCodec.encode(fresh), CarProvider.BMW, now)
                        fresh
                    } else {
                        carStore.read(CarProvider.BMW, now)
                    }
                }
                CarProvider.LI_AUTO -> {
                    val fresh = LiAutoCarDataReader.read(context, now)
                    if (fresh != null) {
                        carStore.save(CarDataCodec.encode(fresh), CarProvider.LI_AUTO, now)
                        fresh
                    } else {
                        carStore.read(CarProvider.LI_AUTO, now)
                    }
                }
                CarProvider.XPENG -> {
                    val fresh = XpengCarDataReader.read(context, now)
                    if (fresh != null) {
                        carStore.save(CarDataCodec.encode(fresh), CarProvider.XPENG, now)
                        fresh
                    } else {
                        carStore.read(CarProvider.XPENG, now)
                    }
                }
            }
            carData?.takeIf { it.hasData }?.let { data ->
                CarCard(
                    id = if (provider == CarProvider.XIAOMI) "car" else "car_${provider.key}",
                    data = data,
                    provider = provider,
                    ambientTempC = weatherData?.temp
                )
            }
        }
        val rawCards = buildList {
            mijiaAbnormalCard?.let { add(it) }
            weatherAlertCard?.let { add(it) }
            expressCard?.let { add(it) }
            addAll(carCards)
            ringsData?.let { add(RainbowCard(data = it, provider = healthProvider)) }
            sleepRecord?.let { add(SleepCard(data = it, provider = healthProvider)) }
            weatherData?.let { add(WeatherCard(data = it)) }
            travelCommuteCards.forEach { add(it) }
            meetingCommuteCard?.let { add(it) }
            commuteCard?.let { add(it) }
            travelCards.forEach { add(it) }
            destinationWeatherCards.forEach { add(it) }
            meetingCard?.let { add(it) }
            mijiaCard?.let { add(it) }
            musicCard?.let { add(it) }
            newsCard?.let { add(it) }
        }

        if (rawCards.isEmpty()) {
            // 没有任何真实数据时不编造内容：返回空简报，也不覆盖已有缓存
            return@withContext BriefingData(timeSlot = currentSlot, generatedTimestamp = now)
        }

        val fallbackCards = rankingEngine.rankCards(rawCards, now, currentSlot, profile.interestRates, stressLevel).map { card ->
            if (card is NewsCard) card.copy(data = NewsItemData.fromArticles(card.data.items.take(6))) else card
        }
        val targetedCommuteCandidates = rawCards.filterIsInstance<CommuteCard>().filter { it.targetId.isNotBlank() }
        val modelCandidates = rawCards.filterNot { it is CommuteCard || it is MijiaCard } +
            targetedCommuteCandidates + commuteCandidates + mijiaCandidates
        val visibleCandidates = modelCandidates.filter(::isVisible)
        val sortedCards = BriefingPriority.prioritize(fallbackCards.filter(::isVisible), now)

        val draftSpeech = speechGenerator.generateFromCards(currentSlot, sortedCards, now)
        val preliminary = BriefingData(
            timeSlot = currentSlot,
            cards = sortedCards,
            speechText = draftSpeech,
            generatedTimestamp = now
        )
        val existing = preRenderCache.getLatestBriefingData()
        if (existing.cards.isEmpty()) preRenderCache.saveBriefingData(preliminary)
        val situation = BriefingSituation.from(rawCards, now, recentSuggestions, stressLevel, latestWorkout)
        val aiPlan = if (visibleCandidates.isNotEmpty()) {
            LocalModelEngine(context).planBriefing(visibleCandidates, currentSlot, now, feedback, profile, situation)
        } else null
        val finalCards = BriefingPriority.finalize(aiPlan?.cards, sortedCards, now).filter(::isVisible)
        val finalCardsWithClimate = if (aiPlan?.carClimateDecided == true) {
            finalCards
        } else {
            CarClimateAdvisor.applyFallback(finalCards, now)
        }
        val finalCardsWithContext = applyContextHints(
            finalCardsWithClimate, situation, weatherData, weatherAlarms, aiPlan?.cardAdvices.orEmpty()
        )
        val modelSpeech = aiPlan?.speech?.takeIf { it.isNotBlank() }
            ?.let { speechGenerator.normalizeModelSpeech(it) }
            ?.takeIf { it.isNotBlank() }
        val newBriefingData = preliminary.copy(
            cards = finalCardsWithContext,
            speechText = modelSpeech ?: speechGenerator.generateFromCards(currentSlot, finalCardsWithContext, now)
        )
        val latest = preRenderCache.getLatestBriefingData()
        if (latest.cards.isNotEmpty() && latest.generatedTimestamp > now) {
            if (notify) publisher.publish(latest, notify = true)
            return@withContext latest
        }
        preRenderCache.saveBriefingData(newBriefingData)
        publisher.publish(newBriefingData, notify = notify)
        newBriefingData
    }

    private fun travelCommuteCard(
        travel: TravelTicketData?,
        travelId: String?,
        route: CommuteRouteSnapshot?,
        advice: TravelDepartureAdvice?,
        now: Long
    ): CommuteCard? {
        if (travel == null || travelId == null || route == null || advice == null) return null
        if (now !in (advice.leaveByTime - COMMUTE_CARD_LEAD_MS)..travel.depTime) return null
        val destination = route.destinationName.ifBlank { travel.fromStation }.take(18)
        return CommuteCard(
            id = "commute_travel_${travel.code}_${travel.depTime}",
            data = CommuteData(
                durationMinutes = route.durationMinutes,
                routeName = "家 → $destination",
                condition = route.condition,
                suggestion = "建议 ${formatClock(advice.leaveByTime)} 从家里出发"
            ),
            purpose = "前往${destination.take(16)}",
            targetId = travelId,
            targetTime = travel.depTime,
            leaveByTime = advice.leaveByTime
        )
    }

    private fun meetingCommuteCard(
        meeting: MeetingCard?,
        route: CommuteRouteSnapshot?,
        advice: TravelDepartureAdvice?,
        now: Long
    ): CommuteCard? {
        if (meeting == null || route == null || advice == null) return null
        if (now !in (advice.leaveByTime - COMMUTE_CARD_LEAD_MS)..meeting.startTime) return null
        val destination = route.destinationName.ifBlank { meeting.location }.take(18)
        return CommuteCard(
            id = "commute_meeting_${meeting.id}",
            data = CommuteData(
                durationMinutes = route.durationMinutes,
                routeName = "家 → $destination",
                condition = route.condition,
                suggestion = "建议 ${formatClock(advice.leaveByTime)} 从家里出发"
            ),
            purpose = "前往${destination.take(16)}",
            targetId = meeting.id,
            targetTime = meeting.startTime,
            leaveByTime = advice.leaveByTime
        )
    }

    private fun isVisible(card: BriefingCard): Boolean = when (card) {
        is MeetingCard -> true
        is RainbowCard -> preferences.isCardVisible(BriefingPreferences.CARD_RINGS)
        is SleepCard -> preferences.isCardVisible(BriefingPreferences.CARD_SLEEP)
        is WeatherCard -> preferences.isCardVisible(BriefingPreferences.CARD_WEATHER)
        is WeatherAlertCard -> card.alerts.isNotEmpty()
        is CommuteCard -> card.targetId.isNotBlank() || preferences.isCardVisible(BriefingPreferences.CARD_COMMUTE)
        is TrainCard, is FlightCard -> preferences.isCardVisible(BriefingPreferences.CARD_TRAVEL)
        is DestinationWeatherCard -> preferences.isCardVisible(BriefingPreferences.CARD_DESTINATION_WEATHER)
        is MijiaCard -> preferences.isCardVisible(BriefingPreferences.CARD_MIJIA)
        is MijiaAbnormalCard -> card.alerts.isNotEmpty()
        is MusicCard -> preferences.isCardVisible(BriefingPreferences.CARD_MUSIC)
        is NewsCard -> preferences.isCardVisible(BriefingPreferences.CARD_NEWS)
        is ExpressCard -> preferences.isCardVisible(BriefingPreferences.CARD_EXPRESS)
        is CarCard -> card.data.hasData && card.provider in preferences.carProviders &&
            preferences.isCardVisible(BriefingPreferences.CARD_CAR)
    }

    private fun applyContextHints(
        cards: List<BriefingCard>,
        situation: BriefingSituation,
        weather: WeatherData?,
        weatherAlerts: List<String>,
        cardAdvices: Map<String, CardAdvice>
    ): List<BriefingCard> {
        if (cards.none { it is CarCard || it is MijiaAbnormalCard || it is WeatherAlertCard }) return cards
        return cards.map { card ->
            val llmAdvice = cardAdvices[card.id]?.text?.takeIf { it.isNotBlank() }
            when (card) {
                is CarCard -> {
                    val assessment = SmartCarAdvisor.assess(card.data, card.provider)
                    val charging = card.data.chargeState?.let { it > 0 } == true
                    val battery = card.data.batteryPercent?.let { "电量 $it%" }
                        ?: card.data.fuelPercent?.let { "油量 $it%" }
                    val tireIssue = assessment.focus == CarFocus.TIRE || assessment.alerts.any { it.contains("胎压") }
                    val tireHint = assessment.alerts.firstOrNull { it.contains("胎压") }
                    val fallbackHint = when {
                        tireIssue && situation.leavingSoon ->
                            listOfNotNull(tireHint, "出发前先检查胎压并补气").joinToString("，") + "。"
                        tireIssue && situation.atHome ->
                            listOfNotNull(tireHint, "建议尽快检查轮胎并补气，不影响正常用车前先确认胎压").joinToString("，") + "。"
                        situation.atHome && assessment.isAlert && !charging ->
                            listOfNotNull(battery, "快到家了，建议到家后尽快充电").joinToString("，") + "。"
                        situation.leavingSoon && assessment.isAlert && !charging ->
                            listOfNotNull(battery, "即将出发，建议出发前充电或确认续航").joinToString("，") + "。"
                        situation.atHome && charging -> "正在充电，到家后继续补能即可。"
                        else -> ""
                    }
                    val hint = llmAdvice ?: fallbackHint
                    if (hint.isBlank() || card.contextHint == hint) card else card.copy(contextHint = hint)
                }
                is MijiaAbnormalCard -> {
                    val hint = llmAdvice ?: BriefingCombinationAdvisor.mijiaSmartHint(card.alerts, weather, weatherAlerts, situation)
                    if (hint.isBlank() || card.contextHint == hint) card else card.copy(contextHint = hint)
                }
                is WeatherAlertCard -> {
                    val hint = llmAdvice ?: BriefingCombinationAdvisor.weatherSmartHint(card.alerts, card.data, situation)
                    if (hint.isBlank() || card.contextHint == hint) card else card.copy(contextHint = hint)
                }
                else -> card
            }
        }
    }

    private companion object {
        const val ROUTE_REQUEST_HORIZON_MS = 6 * 60 * 60 * 1000L
        const val COMMUTE_CARD_LEAD_MS = 45 * 60 * 1000L
        const val TRANSFER_WINDOW_MS = 12 * 60 * 60 * 1000L
    }

    private fun buildMijiaCard(entry: SuggestionEntry?): MijiaCard? {
        entry ?: return null
        val parsed = MijiaSuggestionParser.parse(entry.title, entry.body) ?: return null
        val deviceId = mijiaDeviceCache.resolveDeviceId(parsed.deviceName)
        return MijiaCard(
            data = parsed.copy(
                deviceId = deviceId.orEmpty(),
                isExecutable = !deviceId.isNullOrBlank() && mijiaDeviceCache.canExecute()
            )
        )
    }

}
