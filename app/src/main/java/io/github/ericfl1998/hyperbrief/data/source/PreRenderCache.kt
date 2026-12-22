package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.content.SharedPreferences
import io.github.ericfl1998.hyperbrief.data.model.*
import io.github.ericfl1998.hyperbrief.engine.TimeSlotManager
import org.json.JSONArray
import org.json.JSONObject

class PreRenderCache(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveBriefingData(data: BriefingData) {
        try {
            val root = JSONObject()
            root.put("timeSlot", data.timeSlot.name)
            root.put("speechText", data.speechText)
            root.put("generatedTimestamp", data.generatedTimestamp)

            val cardsArray = JSONArray()
            data.cards.forEach { card -> cardsArray.put(encodeCard(card)) }
            root.put("cards", cardsArray)

            prefs.edit().putString(KEY_CACHE_JSON, root.toString()).apply()
        } catch (_: Throwable) {
            // Ignore error: 下一次刷新会重写
        }
    }

    private fun encodeCard(card: BriefingCard): JSONObject {
        val obj = JSONObject()
        when (card) {
            is MeetingCard -> obj.apply {
                put("type", "meeting")
                put("id", card.id)
                put("title", card.title)
                put("startTime", card.startTime)
                put("endTime", card.endTime)
                put("location", card.location)
                put("leaveByTime", card.leaveByTime)
                put("commuteMinutes", card.commuteMinutes)
                put("trafficCondition", card.trafficCondition)
            }
            is TrainCard -> obj.apply {
                put("type", "train")
                put("id", card.id)
                put("trainNo", card.trainNo)
                put("depTime", card.depTime)
                put("arrTime", card.arrTime)
                put("fromStation", card.fromStation)
                put("toStation", card.toStation)
                put("checkInGate", card.checkInGate)
                put("waitingRoom", card.waitingRoom)
                put("seat", card.seat)
                put("leaveByTime", card.leaveByTime)
                put("commuteMinutes", card.commuteMinutes)
                put("trafficCondition", card.trafficCondition)
                put("ticketStatus", card.ticketStatus)
            }
            is FlightCard -> obj.apply {
                put("type", "flight")
                put("id", card.id)
                put("flightNo", card.flightNo)
                put("depTime", card.depTime)
                put("arrTime", card.arrTime)
                put("depAirport", card.depAirport)
                put("arrAirport", card.arrAirport)
                put("boardingGate", card.boardingGate)
                put("counter", card.counter)
                put("seat", card.seat)
                put("leaveByTime", card.leaveByTime)
                put("commuteMinutes", card.commuteMinutes)
                put("trafficCondition", card.trafficCondition)
                put("ticketStatus", card.ticketStatus)
            }
            is WeatherCard -> obj.apply {
                put("type", "weather")
                put("id", card.id)
                putNullableInt("temp", card.data.temp)
                put("condition", card.data.condition)
                putNullableInt("feelTemp", card.data.feelTemp)
                put("wind", card.data.wind)
                putNullableInt("tempMin", card.data.tempMin)
                putNullableInt("tempMax", card.data.tempMax)
                put("city", card.data.city)
                putNullableInt("aqi", card.data.aqi)
                put("aqiText", card.data.aqiText)
                put("alert", card.data.alert)
            }
            is WeatherAlertCard -> obj.apply {
                put("type", "weather_alert")
                put("id", card.id)
                if (card.contextHint.isNotBlank()) put("contextHint", card.contextHint)
                put("alerts", JSONArray(card.alerts))
                putNullableInt("temp", card.data.temp)
                put("condition", card.data.condition)
                putNullableInt("feelTemp", card.data.feelTemp)
                put("wind", card.data.wind)
                putNullableInt("tempMin", card.data.tempMin)
                putNullableInt("tempMax", card.data.tempMax)
                put("city", card.data.city)
                putNullableInt("aqi", card.data.aqi)
                put("aqiText", card.data.aqiText)
                put("alert", card.data.alert)
                putNullableInt("tempDrop", card.data.tempDrop)
                put("tempDropText", card.data.tempDropText)
            }
            is DestinationWeatherCard -> obj.apply {
                put("type", "destination_weather")
                put("id", card.id)
                put("destination", card.destination)
                put("travelTime", card.travelTime)
                put("dateLabel", card.dateLabel)
                put("clothingAdvice", card.clothingAdvice)
                put("daysAway", card.daysAway)
                putNullableInt("temp", card.data.temp)
                put("condition", card.data.condition)
                putNullableInt("feelTemp", card.data.feelTemp)
                put("wind", card.data.wind)
                putNullableInt("tempMin", card.data.tempMin)
                putNullableInt("tempMax", card.data.tempMax)
                put("city", card.data.city)
                putNullableInt("aqi", card.data.aqi)
                put("aqiText", card.data.aqiText)
                put("alert", card.data.alert)
            }
            is SleepCard -> obj.apply {
                put("type", "sleep")
                put("id", card.id)
                put("provider", card.provider.key)
                put("score", card.data.score)
                put("durationMinutes", card.data.durationMinutes)
                put("deepSleepMinutes", card.data.deepSleepMinutes)
                put("remSleepMinutes", card.data.remSleepMinutes)
                put("lightSleepMinutes", card.data.lightSleepMinutes)
                put("restingHeartRate", card.data.restingHeartRate)
                put("awakeMinutes", card.data.awakeMinutes)
            }
            is RainbowCard -> obj.apply {
                put("type", "rainbow")
                put("id", card.id)
                put("provider", card.provider.key)
                put("calories", card.data.calories)
                put("caloriesTarget", card.data.caloriesTarget)
                put("steps", card.data.steps)
                put("stepsTarget", card.data.stepsTarget)
                put("standHours", card.data.standHours)
                put("standHoursTarget", card.data.standHoursTarget)
                put("activeMinutes", card.data.activeMinutes)
                put("activeMinutesTarget", card.data.activeMinutesTarget)
            }
            is CommuteCard -> obj.apply {
                put("type", "commute")
                put("id", card.id)
                put("durationMinutes", card.data.durationMinutes)
                put("routeSummary", card.data.routeSummary)
                put("trafficCondition", card.data.trafficCondition)
                put("avoidCongestionSuggestion", card.data.avoidCongestionSuggestion)
                put("purpose", card.purpose)
                put("targetId", card.targetId)
                put("targetTime", card.targetTime)
                put("leaveByTime", card.leaveByTime)
            }
            is MijiaCard -> obj.apply {
                put("type", "mijia")
                put("id", card.id)
                put("actionName", card.data.actionName)
                put("deviceId", card.data.deviceId)
                put("deviceName", card.data.deviceName)
                put("suggestionText", card.data.suggestionText)
                put("isExecutable", card.data.isExecutable)
                put("targetState", card.data.targetState)
            }
            is MijiaAbnormalCard -> obj.apply {
                put("type", "mijia_abnormal")
                put("id", card.id)
                if (card.contextHint.isNotBlank()) put("contextHint", card.contextHint)
                put("alerts", JSONArray(card.alerts.map { alert ->
                    JSONObject().apply {
                        put("deviceId", alert.deviceId)
                        put("deviceName", alert.deviceName)
                        put("issue", alert.issue)
                        put("detail", alert.detail)
                    }
                }))
            }
            is MusicCard -> obj.apply {
                put("type", "music")
                put("id", card.id)
                put("songTitle", card.data.songTitle)
                put("artist", card.data.artist)
                put("coverUrl", card.data.coverUrl)
                put("tag", card.data.tag)
                put("provider", card.data.provider.key)
                put("songId", card.data.songId)
                put("source", card.data.source.name)
                put("songHash", card.data.songHash)
                put("recommendations", JSONArray(card.recommendations.map(MusicRecommendationCodec::encode)))
            }
            is NewsCard -> obj.apply {
                put("type", "news")
                put("id", card.id)
                put("title", card.data.title)
                put("source", card.data.source)
                put("publishTimeAgo", card.data.publishTimeAgo)
                put("relatedHeadlines", JSONArray(card.data.relatedHeadlines))
                put("articleUrls", JSONArray(card.data.articleUrls))
                put("articles", JSONArray(card.data.articles.map(NewsAggregator::encode)))
            }
            is ExpressCard -> obj.apply {
                put("type", "express")
                put("id", card.id)
                put("parcels", JSONArray(card.parcels.map { parcel ->
                    JSONObject()
                        .put("order", parcel.order)
                        .put("courier", parcel.courier)
                        .put("companyCode", parcel.companyCode)
                        .put("provider", parcel.provider)
                        .put("status", parcel.status)
                        .put("updatedAt", parcel.updatedAt)
                        .put("displayOnCard", parcel.displayOnCard)
                }))
            }
            is CarCard -> obj.apply {
                put("type", "car")
                put("id", card.id)
                put("provider", card.provider.key)
                put("model", card.data.model)
                putNullableInt("batteryPercent", card.data.batteryPercent)
                putNullableInt("fuelPercent", card.data.fuelPercent)
                putNullableInt("remainingRangeKm", card.data.remainingRangeKm)
                putNullableInt("cltcRangeKm", card.data.cltcRangeKm)
                putNullableInt("realRangeKm", card.data.realRangeKm)
                putNullableDouble("totalMileageKm", card.data.totalMileageKm)
                putNullableDouble("insideTempC", card.data.insideTempC)
                putNullableDouble("outsideTempC", card.data.outsideTempC)
                putNullableInt("chargeState", card.data.chargeState)
                putNullableInt("frontLeftTireKpa", card.data.frontLeftTireKpa)
                putNullableInt("frontRightTireKpa", card.data.frontRightTireKpa)
                putNullableInt("rearLeftTireKpa", card.data.rearLeftTireKpa)
                putNullableInt("rearRightTireKpa", card.data.rearRightTireKpa)
                put("updatedAt", card.data.updatedAt)
                putNullableInt("ambientTempC", card.ambientTempC)
                if (card.contextHint.isNotBlank()) put("contextHint", card.contextHint)
                card.climate?.let { climate ->
                    put("climate", JSONObject().apply {
                        put("mode", climate.mode.name)
                        put("targetTempC", climate.targetTempC)
                        put("reason", climate.reason)
                        putNullableInt("outsideTempC", climate.outsideTempC)
                        putNullableInt("insideTempC", climate.insideTempC)
                    })
                }
            }
        }
        return obj
    }

    fun getLatestBriefingData(): BriefingData {
        val jsonStr = prefs.getString(KEY_CACHE_JSON, null)
        if (jsonStr.isNullOrEmpty()) {
            return BriefingData()
        }

        return try {
            val root = JSONObject(jsonStr)
            val timeSlotStr = root.optString("timeSlot", TimeSlotManager().getCurrentTimeSlot().name)
            val timeSlot = try {
                TimeSlot.valueOf(timeSlotStr)
            } catch (_: Throwable) {
                TimeSlotManager().getCurrentTimeSlot()
            }
            val speechText = root.optString("speechText", "")
            val generatedTimestamp = root.optLong("generatedTimestamp", System.currentTimeMillis())

            val cardsArray = root.optJSONArray("cards")
            val cardsList = mutableListOf<BriefingCard>()
            if (cardsArray != null) {
                for (i in 0 until cardsArray.length()) {
                    val obj = cardsArray.optJSONObject(i) ?: continue
                    decodeCard(obj, i)?.let { cardsList.add(it) }
                }
            }

            if (cardsList.isEmpty()) {
                BriefingData()
            } else {
                BriefingData(
                    timeSlot = timeSlot,
                    cards = cardsList,
                    speechText = speechText,
                    generatedTimestamp = generatedTimestamp
                )
            }
        } catch (_: Throwable) {
            BriefingData()
        }
    }

    private fun decodeCard(obj: JSONObject, index: Int): BriefingCard? {
        val id = obj.optString("id", "card_$index")
        return when (obj.optString("type")) {
            "meeting" -> MeetingCard(
                id = id,
                title = obj.optString("title"),
                startTime = obj.optLong("startTime"),
                endTime = obj.optLong("endTime"),
                location = obj.optString("location"),
                leaveByTime = obj.optLong("leaveByTime", 0L),
                commuteMinutes = obj.optInt("commuteMinutes", 0),
                trafficCondition = obj.optString("trafficCondition")
            )
            "train" -> TrainCard(
                id = id,
                trainNo = obj.optString("trainNo"),
                depTime = obj.optLong("depTime"),
                arrTime = obj.optLong("arrTime"),
                fromStation = obj.optString("fromStation"),
                toStation = obj.optString("toStation"),
                checkInGate = obj.optString("checkInGate"),
                waitingRoom = obj.optString("waitingRoom"),
                seat = obj.optString("seat"),
                leaveByTime = obj.optLong("leaveByTime", 0L),
                commuteMinutes = obj.optInt("commuteMinutes", 0),
                trafficCondition = obj.optString("trafficCondition"),
                ticketStatus = obj.optString("ticketStatus")
            )
            "flight" -> FlightCard(
                id = id,
                flightNo = obj.optString("flightNo"),
                depTime = obj.optLong("depTime"),
                arrTime = obj.optLong("arrTime"),
                depAirport = obj.optString("depAirport"),
                arrAirport = obj.optString("arrAirport"),
                boardingGate = obj.optString("boardingGate"),
                counter = obj.optString("counter"),
                seat = obj.optString("seat"),
                leaveByTime = obj.optLong("leaveByTime", 0L),
                commuteMinutes = obj.optInt("commuteMinutes", 0),
                trafficCondition = obj.optString("trafficCondition"),
                ticketStatus = obj.optString("ticketStatus")
            )
            "weather" -> WeatherCard(
                id = id,
                data = WeatherData(
                    temp = obj.optNullableInt("temp"),
                    condition = obj.optString("condition"),
                    feelTemp = obj.optNullableInt("feelTemp"),
                    wind = obj.optString("wind"),
                    tempMin = obj.optNullableInt("tempMin"),
                    tempMax = obj.optNullableInt("tempMax"),
                    city = obj.optString("city"),
                    aqi = obj.optNullableInt("aqi"),
                    aqiText = obj.optString("aqiText"),
                    alert = obj.optString("alert")
                )
            )
            "weather_alert" -> WeatherAlertCard(
                id = id,
                data = WeatherData(
                    temp = obj.optNullableInt("temp"),
                    condition = obj.optString("condition"),
                    feelTemp = obj.optNullableInt("feelTemp"),
                    wind = obj.optString("wind"),
                    tempMin = obj.optNullableInt("tempMin"),
                    tempMax = obj.optNullableInt("tempMax"),
                    city = obj.optString("city"),
                    aqi = obj.optNullableInt("aqi"),
                    aqiText = obj.optString("aqiText"),
                    alert = obj.optString("alert"),
                    tempDrop = obj.optNullableInt("tempDrop"),
                    tempDropText = obj.optString("tempDropText")
                ),
                alerts = runCatching {
                    val array = obj.optJSONArray("alerts") ?: return@runCatching emptyList()
                    (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
                }.getOrDefault(emptyList()),
                contextHint = obj.optString("contextHint")
            )
            "destination_weather" -> DestinationWeatherCard(
                id = id,
                destination = obj.optString("destination"),
                travelTime = obj.optLong("travelTime"),
                dateLabel = obj.optString("dateLabel"),
                clothingAdvice = obj.optString("clothingAdvice"),
                daysAway = obj.optInt("daysAway", 0),
                data = WeatherData(
                    temp = obj.optNullableInt("temp"),
                    condition = obj.optString("condition"),
                    feelTemp = obj.optNullableInt("feelTemp"),
                    wind = obj.optString("wind"),
                    tempMin = obj.optNullableInt("tempMin"),
                    tempMax = obj.optNullableInt("tempMax"),
                    city = obj.optString("city"),
                    aqi = obj.optNullableInt("aqi"),
                    aqiText = obj.optString("aqiText"),
                    alert = obj.optString("alert")
                )
            )
            "sleep" -> SleepCard(
                id = id,
                data = SleepRecord(
                    score = obj.optInt("score"),
                    durationMinutes = obj.optInt("durationMinutes"),
                    deepSleepMinutes = obj.optInt("deepSleepMinutes"),
                    remSleepMinutes = obj.optInt("remSleepMinutes"),
                    lightSleepMinutes = obj.optInt("lightSleepMinutes"),
                    restingHeartRate = obj.optInt("restingHeartRate"),
                    awakeMinutes = obj.optInt("awakeMinutes")
                ),
                provider = HealthProvider.fromKey(obj.optString("provider"))
            )
            "rainbow" -> RainbowCard(
                id = id,
                data = RainbowRingsData(
                    calories = obj.optInt("calories"),
                    caloriesTarget = obj.optInt("caloriesTarget"),
                    steps = obj.optInt("steps"),
                    stepsTarget = obj.optInt("stepsTarget"),
                    standHours = obj.optInt("standHours"),
                    standHoursTarget = obj.optInt("standHoursTarget"),
                    activeMinutes = obj.optInt("activeMinutes", obj.optInt("standHours")),
                    activeMinutesTarget = obj.optInt("activeMinutesTarget", 40)
                ),
                provider = HealthProvider.fromKey(obj.optString("provider"))
            )
            "commute" -> CommuteCard(
                id = id,
                data = CommuteData(
                    durationMinutes = obj.optInt("durationMinutes"),
                    routeName = obj.optString("routeSummary"),
                    condition = obj.optString("trafficCondition"),
                    suggestion = obj.optString("avoidCongestionSuggestion")
                ),
                purpose = obj.optString("purpose"),
                targetId = obj.optString("targetId"),
                targetTime = obj.optLong("targetTime", 0L),
                leaveByTime = obj.optLong("leaveByTime", 0L)
            )
            "mijia" -> MijiaCard(
                id = id,
                data = MijiaActionData(
                    deviceId = obj.optString("deviceId"),
                    deviceName = obj.optString("deviceName"),
                    actionName = obj.optString("actionName"),
                    suggestionText = obj.optString("suggestionText"),
                    isExecutable = obj.optBoolean("isExecutable"),
                    targetState = obj.optBoolean("targetState")
                )
            )
            "mijia_abnormal" -> MijiaAbnormalCard(
                id = id,
                contextHint = obj.optString("contextHint"),
                alerts = runCatching {
                    val array = obj.optJSONArray("alerts") ?: return@runCatching emptyList()
                    (0 until array.length()).mapNotNull { index ->
                        val item = array.optJSONObject(index) ?: return@mapNotNull null
                        MijiaDeviceAlert(
                            deviceId = item.optString("deviceId"),
                            deviceName = item.optString("deviceName"),
                            issue = item.optString("issue"),
                            detail = item.optString("detail")
                        )
                    }
                }.getOrDefault(emptyList())
            )
            "music" -> MusicCard(
                id = id,
                data = MusicRecommendData(
                    songTitle = obj.optString("songTitle"),
                    artist = obj.optString("artist"),
                    coverUrl = obj.optString("coverUrl"),
                    tag = obj.optString("tag"),
                    provider = MusicProvider.fromKey(obj.optString("provider")),
                    songId = obj.optString("songId"),
                    source = MusicSource.entries.firstOrNull { it.name == obj.optString("source") } ?: MusicSource.ENTRY,
                    songHash = obj.optString("songHash")
                ),
                recommendations = MusicRecommendationCodec.decodeList(obj.optJSONArray("recommendations")?.toString(), MusicProvider.fromKey(obj.optString("provider")))
            )
            "news" -> NewsCard(
                id = id,
                data = NewsItemData(
                    title = obj.optString("title"),
                    source = obj.optString("source"),
                    publishTimeAgo = obj.optString("publishTimeAgo"),
                    relatedHeadlines = obj.optJSONArray("relatedHeadlines")?.let { array ->
                        (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotEmpty) }
                    }.orEmpty(),
                    articleUrls = obj.optJSONArray("articleUrls")?.let { array ->
                        (0 until array.length()).map { array.optString(it) }
                    }.orEmpty(),
                    articles = NewsAggregator.decode(obj.optJSONArray("articles"))
                )
            )
            "express" -> ExpressCard(
                id = id,
                parcels = obj.optJSONArray("parcels")?.let { array ->
                    (0 until array.length()).mapNotNull { index ->
                        val item = array.optJSONObject(index) ?: return@mapNotNull null
                        val order = item.optString("order").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        ExpressParcel(
                            order = order,
                            courier = item.optString("courier"),
                            companyCode = item.optString("companyCode"),
                            provider = item.optString("provider"),
                            status = item.optString("status"),
                            updatedAt = item.optLong("updatedAt", 0L),
                            displayOnCard = item.optBoolean("displayOnCard")
                        )
                    }
                }.orEmpty()
            )
            "car" -> CarCard(
                id = id,
                provider = CarProvider.fromKey(obj.optString("provider")),
                data = CarData(
                    model = obj.optString("model"),
                    batteryPercent = obj.optNullableInt("batteryPercent"),
                    fuelPercent = obj.optNullableInt("fuelPercent"),
                    remainingRangeKm = obj.optNullableInt("remainingRangeKm"),
                    cltcRangeKm = obj.optNullableInt("cltcRangeKm"),
                    realRangeKm = obj.optNullableInt("realRangeKm"),
                    totalMileageKm = obj.optNullableDouble("totalMileageKm"),
                    insideTempC = obj.optNullableDouble("insideTempC"),
                    outsideTempC = obj.optNullableDouble("outsideTempC"),
                    chargeState = obj.optNullableInt("chargeState"),
                    frontLeftTireKpa = obj.optNullableInt("frontLeftTireKpa"),
                    frontRightTireKpa = obj.optNullableInt("frontRightTireKpa"),
                    rearLeftTireKpa = obj.optNullableInt("rearLeftTireKpa"),
                    rearRightTireKpa = obj.optNullableInt("rearRightTireKpa"),
                    updatedAt = obj.optLong("updatedAt", 0L)
                ),
                ambientTempC = obj.optNullableInt("ambientTempC"),
                contextHint = obj.optString("contextHint"),
                climate = obj.optJSONObject("climate")?.let { climate ->
                    val mode = CarClimateMode.entries.firstOrNull { it.name == climate.optString("mode") }
                        ?: return@let null
                    CarClimateRequest(
                        mode = mode,
                        targetTempC = climate.optInt("targetTempC", if (mode == CarClimateMode.HEAT) 22 else 24),
                        reason = climate.optString("reason"),
                        outsideTempC = climate.optNullableInt("outsideTempC"),
                        insideTempC = climate.optNullableInt("insideTempC"),
                    )
                }
            )
            else -> null
        }
    }

    fun clear() {
        prefs.edit().remove(KEY_CACHE_JSON).apply()
    }

    companion object {
        const val PREFS_NAME = "hyperbrief_prerender_cache"
        const val KEY_CACHE_JSON = "cached_briefing_data"
    }
}

internal fun JSONObject.putNullableInt(key: String, value: Int?) {
    if (value == null) put(key, JSONObject.NULL) else put(key, value)
}

internal fun JSONObject.optNullableInt(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    return optInt(key)
}

internal fun JSONObject.putNullableDouble(key: String, value: Double?) {
    if (value == null) put(key, JSONObject.NULL) else put(key, value)
}

internal fun JSONObject.optNullableDouble(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    return optDouble(key).takeUnless { it.isNaN() }
}
