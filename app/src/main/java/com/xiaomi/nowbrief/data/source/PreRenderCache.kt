package com.xiaomi.nowbrief.data.source

import android.content.Context
import android.content.SharedPreferences
import com.xiaomi.nowbrief.data.model.*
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
            data.cards.forEach { card ->
                val cardObj = JSONObject()
                when (card) {
                    is MeetingCard -> {
                        cardObj.put("type", "meeting")
                        cardObj.put("id", card.id)
                        cardObj.put("title", card.title)
                        cardObj.put("startTime", card.startTime)
                        cardObj.put("endTime", card.endTime)
                        cardObj.put("location", card.location)
                    }
                    is TrainCard -> {
                        cardObj.put("type", "train")
                        cardObj.put("id", card.id)
                        cardObj.put("trainNo", card.trainNo)
                        cardObj.put("depTime", card.depTime)
                        cardObj.put("arrTime", card.arrTime)
                        cardObj.put("fromStation", card.fromStation)
                        cardObj.put("toStation", card.toStation)
                        cardObj.put("checkInGate", card.checkInGate)
                    }
                    is FlightCard -> {
                        cardObj.put("type", "flight")
                        cardObj.put("id", card.id)
                        cardObj.put("flightNo", card.flightNo)
                        cardObj.put("depTime", card.depTime)
                        cardObj.put("arrTime", card.arrTime)
                        cardObj.put("depAirport", card.depAirport)
                        cardObj.put("arrAirport", card.arrAirport)
                        cardObj.put("boardingGate", card.boardingGate)
                    }
                    is WeatherCard -> {
                        cardObj.put("type", "weather")
                        cardObj.put("id", card.id)
                        cardObj.put("temp", card.data.temp)
                        cardObj.put("condition", card.data.condition)
                        cardObj.put("feelTemp", card.data.feelTemp)
                        cardObj.put("wind", card.data.wind)
                        cardObj.put("tempMin", card.data.tempMin)
                        cardObj.put("tempMax", card.data.tempMax)
                        cardObj.put("city", card.data.city)
                        cardObj.put("aqi", card.data.aqi)
                        cardObj.put("aqiText", card.data.aqiText)
                    }
                    is SleepCard -> {
                        cardObj.put("type", "sleep")
                        cardObj.put("id", card.id)
                        cardObj.put("score", card.data.score)
                        cardObj.put("durationMinutes", card.data.durationMinutes)
                        cardObj.put("deepSleepMinutes", card.data.deepSleepMinutes)
                        cardObj.put("remSleepMinutes", card.data.remSleepMinutes)
                        cardObj.put("lightSleepMinutes", card.data.lightSleepMinutes)
                        cardObj.put("restingHeartRate", card.data.restingHeartRate)
                    }
                    is RainbowCard -> {
                        cardObj.put("type", "rainbow")
                        cardObj.put("id", card.id)
                        cardObj.put("calories", card.data.calories)
                        cardObj.put("caloriesTarget", card.data.caloriesTarget)
                        cardObj.put("steps", card.data.steps)
                        cardObj.put("stepsTarget", card.data.stepsTarget)
                        cardObj.put("standHours", card.data.standHours)
                        cardObj.put("standHoursTarget", card.data.standHoursTarget)
                    }
                    is CommuteCard -> {
                        cardObj.put("type", "commute")
                        cardObj.put("id", card.id)
                        cardObj.put("durationMinutes", card.data.durationMinutes)
                        cardObj.put("routeSummary", card.data.routeSummary)
                        cardObj.put("trafficCondition", card.data.trafficCondition)
                        cardObj.put("avoidCongestionSuggestion", card.data.avoidCongestionSuggestion)
                    }
                    is MijiaCard -> {
                        cardObj.put("type", "mijia")
                        cardObj.put("id", card.id)
                        cardObj.put("title", card.data.title)
                        cardObj.put("summary", card.data.summary)
                        cardObj.put("deviceId", card.data.deviceId)
                        cardObj.put("targetState", card.data.targetState)
                    }
                    is MusicCard -> {
                        cardObj.put("type", "music")
                        cardObj.put("id", card.id)
                        cardObj.put("songTitle", card.data.songTitle)
                        cardObj.put("artist", card.data.artist)
                        cardObj.put("curatorNote", card.data.curatorNote)
                    }
                    is NewsCard -> {
                        cardObj.put("type", "news")
                        cardObj.put("id", card.id)
                        cardObj.put("title", card.data.title)
                        cardObj.put("source", card.data.source)
                        cardObj.put("publishTimeAgo", card.data.publishTimeAgo)
                    }
                }
                cardsArray.put(cardObj)
            }
            root.put("cards", cardsArray)

            prefs.edit().putString(KEY_CACHE_JSON, root.toString()).apply()
        } catch (_: Throwable) {
            // Ignore error
        }
    }

    fun getLatestBriefingData(): BriefingData {
        val jsonStr = prefs.getString(KEY_CACHE_JSON, null)
        if (jsonStr.isNullOrEmpty()) {
            return createDefaultBriefingData()
        }

        return try {
            val root = JSONObject(jsonStr)
            val timeSlotStr = root.optString("timeSlot", TimeSlot.MORNING.name)
            val timeSlot = try { TimeSlot.valueOf(timeSlotStr) } catch (_: Throwable) { TimeSlot.MORNING }
            val speechText = root.optString("speechText", "")
            val generatedTimestamp = root.optLong("generatedTimestamp", System.currentTimeMillis())

            val cardsArray = root.optJSONArray("cards")
            val cardsList = mutableListOf<BriefingCard>()
            if (cardsArray != null) {
                for (i in 0 until cardsArray.length()) {
                    val obj = cardsArray.optJSONObject(i) ?: continue
                    val type = obj.optString("type")
                    val id = obj.optString("id", "card_$i")
                    when (type) {
                        "meeting" -> cardsList.add(
                            MeetingCard(
                                id = id,
                                title = obj.optString("title"),
                                startTime = obj.optLong("startTime"),
                                endTime = obj.optLong("endTime"),
                                location = obj.optString("location")
                            )
                        )
                        "train" -> cardsList.add(
                            TrainCard(
                                id = id,
                                trainNo = obj.optString("trainNo"),
                                depTime = obj.optLong("depTime"),
                                arrTime = obj.optLong("arrTime"),
                                fromStation = obj.optString("fromStation"),
                                toStation = obj.optString("toStation"),
                                checkInGate = obj.optString("checkInGate")
                            )
                        )
                        "flight" -> cardsList.add(
                            FlightCard(
                                id = id,
                                flightNo = obj.optString("flightNo"),
                                depTime = obj.optLong("depTime"),
                                arrTime = obj.optLong("arrTime"),
                                depAirport = obj.optString("depAirport"),
                                arrAirport = obj.optString("arrAirport"),
                                boardingGate = obj.optString("boardingGate")
                            )
                        )
                        "weather" -> cardsList.add(
                            WeatherCard(
                                id = id,
                                data = WeatherData(
                                    temp = obj.optInt("temp", 18),
                                    condition = obj.optString("condition", "晴转多云 ⛅"),
                                    feelTemp = obj.optInt("feelTemp", 17),
                                    wind = obj.optString("wind", "东北风 2级"),
                                    tempMin = obj.optInt("tempMin", 12),
                                    tempMax = obj.optInt("tempMax", 20),
                                    city = obj.optString("city", "海淀区"),
                                    aqi = obj.optInt("aqi", 28),
                                    aqiText = obj.optString("aqiText", "优")
                                )
                            )
                        )
                        "sleep" -> cardsList.add(
                            SleepCard(
                                id = id,
                                data = SleepRecord(
                                    score = obj.optInt("score", 89),
                                    durationMinutes = obj.optInt("durationMinutes", 468),
                                    deepSleepMinutes = obj.optInt("deepSleepMinutes", 155),
                                    remSleepMinutes = obj.optInt("remSleepMinutes", 70),
                                    lightSleepMinutes = obj.optInt("lightSleepMinutes", 243),
                                    restingHeartRate = obj.optInt("restingHeartRate", 58)
                                )
                            )
                        )
                        "rainbow" -> cardsList.add(
                            RainbowCard(
                                id = id,
                                data = RainbowRingsData(
                                    calories = obj.optInt("calories", 380),
                                    caloriesTarget = obj.optInt("caloriesTarget", 500),
                                    steps = obj.optInt("steps", 6200),
                                    stepsTarget = obj.optInt("stepsTarget", 8000),
                                    standHours = obj.optInt("standHours", 9),
                                    standHoursTarget = obj.optInt("standHoursTarget", 12)
                                )
                            )
                        )
                        "commute" -> cardsList.add(
                            CommuteCard(
                                id = id,
                                data = CommuteData(
                                    durationMinutes = obj.optInt("durationMinutes", 32),
                                    routeName = obj.optString("routeSummary", "西二旗大街 - 后厂村路"),
                                    condition = obj.optString("trafficCondition", "畅通"),
                                    suggestion = obj.optString("avoidCongestionSuggestion", "当前路线一路畅通，建议提早 5 分钟出发避开高峰")
                                )
                            )
                        )
                        "mijia" -> cardsList.add(
                            MijiaCard(
                                id = id,
                                data = MijiaActionData(
                                    actionName = obj.optString("title", "离家关电守护"),
                                    suggestionText = obj.optString("summary", "客厅电脑主机已待机 7 小时，点击一键关闭电源"),
                                    deviceId = obj.optString("deviceId", "living_room_pc"),
                                    targetState = obj.optBoolean("targetState", false)
                                )
                            )
                        )
                        "music" -> cardsList.add(
                            MusicCard(
                                id = id,
                                data = MusicRecommendData(
                                    songTitle = obj.optString("songTitle", "晨曦微风 (Morning Breeze)"),
                                    artist = obj.optString("artist", "纯音乐 / 自然白噪音"),
                                    tag = obj.optString("curatorNote", "小爱晨间精选 · 激发清晨活力")
                                )
                            )
                        )
                        "news" -> cardsList.add(
                            NewsCard(
                                id = id,
                                data = NewsItemData(
                                    title = obj.optString("title", "科技晨报：智能生态互联迈入新台阶"),
                                    source = obj.optString("source", "快科技"),
                                    publishTimeAgo = obj.optString("publishTimeAgo", "20分钟前")
                                )
                            )
                        )
                    }
                }
            }

            if (cardsList.isEmpty()) {
                createDefaultBriefingData()
            } else {
                BriefingData(
                    timeSlot = timeSlot,
                    cards = cardsList,
                    speechText = speechText,
                    generatedTimestamp = generatedTimestamp
                )
            }
        } catch (_: Throwable) {
            createDefaultBriefingData()
        }
    }

    fun clear() {
        prefs.edit().remove(KEY_CACHE_JSON).apply()
    }

    fun createDefaultBriefingData(): BriefingData {
        val defaultCards = listOf(
            RainbowCard(),
            SleepCard(),
            WeatherCard(),
            CommuteCard(),
            TrainCard(
                id = "train_g1234",
                trainNo = "G1234",
                depTime = System.currentTimeMillis() + 3600000L * 3,
                fromStation = "北京南",
                toStation = "上海虹桥",
                checkInGate = "14B"
            ),
            MijiaCard(),
            MusicCard(),
            NewsCard()
        )
        return BriefingData(
            timeSlot = TimeSlot.MORNING,
            cards = defaultCards,
            speechText = "早上好。昨晚您休息了 7 小时 48 分钟，睡眠得分 89 分，精神状态很不错。当前天气晴转多云，气温 18℃。今天上午为您关注到 G1234 次列车行程，请留意发车时间。今日焦点要闻：科技晨报：智能生态互联迈入新台阶。米家生活管家提醒您：客厅电脑主机已待机 7 小时，建议及时关闭。为您播放晨间精选音乐《晨曦微风》，开启美好活力的一天。",
            generatedTimestamp = System.currentTimeMillis()
        )
    }

    companion object {
        const val PREFS_NAME = "nowbrief_prerender_cache"
        const val KEY_CACHE_JSON = "cached_briefing_data"
    }
}
