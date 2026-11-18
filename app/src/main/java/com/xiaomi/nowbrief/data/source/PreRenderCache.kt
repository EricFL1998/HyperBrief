package com.xiaomi.nowbrief.data.source

import android.content.Context
import android.content.SharedPreferences
import com.xiaomi.nowbrief.data.model.*
import com.xiaomi.nowbrief.engine.TimeSlotManager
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
            root.put("isSampleData", data.isSampleData)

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
            is SleepCard -> obj.apply {
                put("type", "sleep")
                put("id", card.id)
                put("score", card.data.score)
                put("durationMinutes", card.data.durationMinutes)
                put("deepSleepMinutes", card.data.deepSleepMinutes)
                put("remSleepMinutes", card.data.remSleepMinutes)
                put("lightSleepMinutes", card.data.lightSleepMinutes)
                put("restingHeartRate", card.data.restingHeartRate)
            }
            is RainbowCard -> obj.apply {
                put("type", "rainbow")
                put("id", card.id)
                put("calories", card.data.calories)
                put("caloriesTarget", card.data.caloriesTarget)
                put("steps", card.data.steps)
                put("stepsTarget", card.data.stepsTarget)
                put("standHours", card.data.standHours)
                put("standHoursTarget", card.data.standHoursTarget)
            }
            is CommuteCard -> obj.apply {
                put("type", "commute")
                put("id", card.id)
                put("durationMinutes", card.data.durationMinutes)
                put("routeSummary", card.data.routeSummary)
                put("trafficCondition", card.data.trafficCondition)
                put("avoidCongestionSuggestion", card.data.avoidCongestionSuggestion)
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
            is MusicCard -> obj.apply {
                put("type", "music")
                put("id", card.id)
                put("songTitle", card.data.songTitle)
                put("artist", card.data.artist)
                put("coverUrl", card.data.coverUrl)
                put("tag", card.data.tag)
            }
            is NewsCard -> obj.apply {
                put("type", "news")
                put("id", card.id)
                put("title", card.data.title)
                put("source", card.data.source)
                put("publishTimeAgo", card.data.publishTimeAgo)
                put("relatedHeadlines", JSONArray(card.data.relatedHeadlines))
            }
        }
        return obj
    }

    fun getLatestBriefingData(): BriefingData {
        val jsonStr = prefs.getString(KEY_CACHE_JSON, null)
        if (jsonStr.isNullOrEmpty()) {
            return createDefaultBriefingData()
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
            val isSampleData = root.optBoolean("isSampleData", false)

            val cardsArray = root.optJSONArray("cards")
            val cardsList = mutableListOf<BriefingCard>()
            if (cardsArray != null) {
                for (i in 0 until cardsArray.length()) {
                    val obj = cardsArray.optJSONObject(i) ?: continue
                    decodeCard(obj, i)?.let { cardsList.add(it) }
                }
            }

            if (cardsList.isEmpty()) {
                createDefaultBriefingData()
            } else {
                BriefingData(
                    timeSlot = timeSlot,
                    cards = cardsList,
                    speechText = speechText,
                    generatedTimestamp = generatedTimestamp,
                    isSampleData = isSampleData
                )
            }
        } catch (_: Throwable) {
            createDefaultBriefingData()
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
                location = obj.optString("location")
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
                seat = obj.optString("seat")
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
                seat = obj.optString("seat")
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
            "sleep" -> SleepCard(
                id = id,
                data = SleepRecord(
                    score = obj.optInt("score"),
                    durationMinutes = obj.optInt("durationMinutes"),
                    deepSleepMinutes = obj.optInt("deepSleepMinutes"),
                    remSleepMinutes = obj.optInt("remSleepMinutes"),
                    lightSleepMinutes = obj.optInt("lightSleepMinutes"),
                    restingHeartRate = obj.optInt("restingHeartRate")
                )
            )
            "rainbow" -> RainbowCard(
                id = id,
                data = RainbowRingsData(
                    calories = obj.optInt("calories"),
                    caloriesTarget = obj.optInt("caloriesTarget"),
                    steps = obj.optInt("steps"),
                    stepsTarget = obj.optInt("stepsTarget"),
                    standHours = obj.optInt("standHours"),
                    standHoursTarget = obj.optInt("standHoursTarget")
                )
            )
            "commute" -> CommuteCard(
                id = id,
                data = CommuteData(
                    durationMinutes = obj.optInt("durationMinutes"),
                    routeName = obj.optString("routeSummary"),
                    condition = obj.optString("trafficCondition"),
                    suggestion = obj.optString("avoidCongestionSuggestion")
                )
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
            "music" -> MusicCard(
                id = id,
                data = MusicRecommendData(
                    songTitle = obj.optString("songTitle"),
                    artist = obj.optString("artist"),
                    coverUrl = obj.optString("coverUrl"),
                    tag = obj.optString("tag")
                )
            )
            "news" -> NewsCard(
                id = id,
                data = NewsItemData(
                    title = obj.optString("title"),
                    source = obj.optString("source"),
                    publishTimeAgo = obj.optString("publishTimeAgo"),
                    relatedHeadlines = obj.optJSONArray("relatedHeadlines")?.let { array ->
                        (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotEmpty) }
                    }.orEmpty()
                )
            )
            else -> null
        }
    }

    fun clear() {
        prefs.edit().remove(KEY_CACHE_JSON).apply()
    }

    /**
     * 首屏演示数据：本机官方数据源（健康/天气/行程）全部读不到时才使用，
     * 会带 isSampleData=true，界面必须显示「示例数据」。
     */
    fun createDefaultBriefingData(): BriefingData {
        val timeSlot = TimeSlotManager().getCurrentTimeSlot()
        val now = System.currentTimeMillis()
        val cards = listOf(
            RainbowCard(
                data = RainbowRingsData(
                    calories = 380,
                    caloriesTarget = 500,
                    steps = 6200,
                    stepsTarget = 8000,
                    standHours = 9,
                    standHoursTarget = 12
                )
            ),
            SleepCard(
                data = SleepRecord(
                    score = 89,
                    durationMinutes = 468,
                    deepSleepMinutes = 155,
                    remSleepMinutes = 70,
                    lightSleepMinutes = 243,
                    restingHeartRate = 58
                )
            ),
            WeatherCard(
                data = WeatherData(
                    temp = 18,
                    condition = "晴转多云",
                    feelTemp = 17,
                    wind = "东北风 2级",
                    tempMin = 12,
                    tempMax = 20,
                    city = "海淀区",
                    aqi = 28,
                    aqiText = "优"
                )
            ),
            MijiaCard(
                data = MijiaActionData(
                    deviceId = "living_room_pc",
                    deviceName = "电脑",
                    actionName = "关闭客厅的电脑",
                    suggestionText = "客厅电脑主机已待机 7 小时",
                    isExecutable = false,
                    targetState = false
                )
            ),
            MusicCard(
                data = MusicRecommendData(
                    songTitle = "晨曦微风",
                    artist = "纯音乐 / 自然白噪音",
                    tag = "晨间精选 · 唤醒"
                )
            ),
            NewsCard(
                data = NewsItemData(
                    title = "示例：本地要闻需要开启通知使用权后才会出现",
                    source = "示例数据",
                    publishTimeAgo = ""
                )
            )
        )
        val speech = when (timeSlot) {
            TimeSlot.MORNING -> "早上好。这是首屏示例数据，还未读取到本机健康、天气与行程信息。"
            TimeSlot.AFTERNOON -> "下午好。这是首屏示例数据，还未读取到本机最新信息。"
            TimeSlot.NIGHT -> "晚上好。这是首屏示例数据，还未读取到本机最新信息。"
        }
        return BriefingData(
            timeSlot = timeSlot,
            cards = cards,
            speechText = speech,
            generatedTimestamp = now,
            isSampleData = true
        )
    }

    companion object {
        const val PREFS_NAME = "nowbrief_prerender_cache"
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
