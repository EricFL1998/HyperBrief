package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

internal enum class AdviceUrgency(val weight: Int) {
    LOW(0), NORMAL(1), HIGH(2), CRITICAL(3)
}

internal data class CardAdvice(
    val text: String,
    val urgency: AdviceUrgency = AdviceUrgency.NORMAL
)

internal data class AiBriefingPlan(
    val cards: List<BriefingCard>,
    val speech: String = "",
    val carClimateDecided: Boolean = false,
    val cardAdvices: Map<String, CardAdvice> = emptyMap()
)

internal object BriefingAiPlanner {
    fun buildPrompt(
        cards: List<BriefingCard>,
        slot: TimeSlot,
        now: Long,
        feedback: List<RecommendationRating> = emptyList(),
        profile: PreferenceProfile = PreferenceProfile.EMPTY,
        situation: BriefingSituation = BriefingSituation.from(cards, now)
    ): String {
        val catalog = JSONArray(cards.mapIndexed { index, card -> describe(card).put("id", "c$index") })
        val music = cards.filterIsInstance<MusicCard>().firstOrNull()?.let { listOf(it.data) + it.recommendations }.orEmpty()
        val news = cards.filterIsInstance<NewsCard>().firstOrNull()?.data?.items.orEmpty()
        val songs = JSONArray(music.mapIndexed { index, song -> JSONObject().put("id", "m$index")
            .put("title", song.songTitle.take(100)).put("artist", song.artist.take(60)).put("tag", song.tag).put("source", song.provider.displayName) })
        val articles = JSONArray(news.mapIndexed { index, article -> JSONObject().put("id", "n$index")
            .put("title", article.title.take(140)).put("source", article.source).put("minutesAgo", (now - article.publishedAt) / 60_000L) })
        val preferences = RecommendationFeedback.promptHistory(feedback)
        return """
            你是个人简报 AI 决策引擎。现在 ${Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDateTime()}，时段 $slot。
            ${BriefingDecisionPolicy.timeFocus(slot, now)}
            卡片排序必须由你根据下方场景信号动态决定，cards 数组的顺序就是最终展示顺序。
            ${BriefingDecisionPolicy.globalRules()}
            ${requiredCardInstruction(cards)}
            ${situation.promptText(now)}
            只返回 JSON 对象，字段 cards、music、news 是按优先级排列的字符串 ID 数组，carClimate 取 heat/cool/none，speech 是一段自然口语化的中文生活播报。示例结构：{"cards":["c0","c1"],"music":["m0","m1"],"news":["n0"],"carClimate":"none","speech":"你有 1 个中通快递在路上，明天 18:50 还要去看电影，记得留意时间。"}。未选择音乐或新闻卡片时对应数组为空。
            播报要求：像朋友提醒一样自然口语，最多 2 到 3 句、不超过 90 字；结合当前场景只简述最重要且即将发生的事，不要逐条复述所有卡片，不出现“卡片”“日程卡片”“快递动态”等标签词、列表符号或“置顶”，不要编造候选里没有的内容。快递状态必须严格依据原文：只有明确到达驿站/快递柜/待取件时才能说“到了/去取”，否则只能说“在路上/还在运输/留意物流”。如果出行卡有建议出发时间，要在 speech 里自然带出；问候语必须匹配当前时段（早上好/中午好/下午好/晚上好/夜深了）。
            卡片候选=$catalog
            歌曲候选=$songs
            新闻候选=$articles
            结合用户历史点赞点踩与长期偏好选择内容：用户反馈=$preferences
            用户长期偏好画像（跨模型共享，来自点赞、点踩、播放和阅读记录，不随模型切换重置）：${profile.promptSummary}
            ${requiredCardInstruction(cards)}
        """.trimIndent()
    }

    fun requiredCardInstruction(cards: List<BriefingCard>): String {
        val ids = cards.indices.filter { required(cards[it]) }.joinToString(", ") { "c$it" }
        return "cards 必须包含以下全部 ID：$ids。按相关性调整它们的顺序，不得遗漏。"
    }

    fun extractPlanJson(text: String): String? {
        val answer = text.substringAfterLast("</think>")
        if ("<think>" in answer) return null
        val start = answer.indexOf('{')
        val end = answer.lastIndexOf('}')
        if (start < 0 || end < start) return null
        val candidate = answer.substring(start, end + 1)
        val json = runCatching { JSONObject(candidate) }.getOrNull() ?: return null
        return candidate.takeIf {
            json.optJSONArray("cards") != null && json.optJSONArray("music") != null &&
                json.optJSONArray("news") != null
        }
    }

    fun applyResponse(candidates: List<BriefingCard>, response: String): AiBriefingPlan? = runCatching {
        val json = JSONObject(extractPlanJson(response) ?: return null)
        val selected = indices(json.getJSONArray("cards"), 'c', candidates.size) ?: return null
        if (candidates.indices.any { required(candidates[it]) && it !in selected }) return null
        val cards = selected.map { candidates[it] }
        if (cards.count { it is MijiaCard } > 1 || cards.count { it is CommuteCard && it.targetId.isBlank() } > 1) return null
        val music = candidates.filterIsInstance<MusicCard>().firstOrNull()?.let { listOf(it.data) + it.recommendations }.orEmpty()
        val news = candidates.filterIsInstance<NewsCard>().firstOrNull()?.data?.items.orEmpty()
        val songOrder = indices(json.getJSONArray("music"), 'm', music.size) ?: return null
        val newsOrder = indices(json.getJSONArray("news"), 'n', news.size) ?: return null
        if (cards.any { it is MusicCard } && candidates.filterIsInstance<MusicCard>().first().data.source == MusicSource.RECOMMENDATION &&
            songOrder.size < minOf(BriefingDecisionPolicy.MIN_MUSIC_SELECTION, music.size)) return null
        if (cards.any { it is NewsCard }) {
            val availableSources = news.map { it.source }.distinct().size
            val selectedSources = newsOrder.take(BriefingDecisionPolicy.MAX_NEWS_SELECTION).map { news[it].source }.distinct().size
            if (newsOrder.isEmpty() || selectedSources < minOf(BriefingDecisionPolicy.MIN_NEWS_SOURCES, availableSources)) return null
        }
        if (cards.none { it is MusicCard } && songOrder.isNotEmpty() || cards.none { it is NewsCard } && newsOrder.isNotEmpty()) return null
        val rawCarClimate = json.optString("carClimate").trim()
        val carClimateMode = CarClimateAdvisor.parseMode(rawCarClimate)
        val carClimateExplicitNone = rawCarClimate.lowercase() in setOf("none", "no", "off", "false", "不需要", "无")
        val ordered = cards.map { card ->
            when (card) {
                is MusicCard -> if (card.data.source == MusicSource.RECOMMENDATION) {
                    val songs = songOrder.take(BriefingDecisionPolicy.MAX_MUSIC_SELECTION).map { music[it] }
                    card.copy(data = songs.first(), recommendations = songs.drop(1))
                } else card
                is NewsCard -> card.copy(data = NewsItemData.fromArticles(newsOrder.take(BriefingDecisionPolicy.MAX_NEWS_SELECTION).map { news[it] }))
                is CarCard -> if (carClimateMode != null) {
                    card.copy(climate = CarClimateAdvisor.fromMode(card.data, card.ambientTempC, carClimateMode))
                } else card
                else -> card
            }
        }
        val speech = json.optString("speech")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('"', '“', '”')
            .take(160)
        AiBriefingPlan(ordered, speech, carClimateDecided = carClimateMode != null || carClimateExplicitNone)
    }.getOrNull()

    data class CardAnalysis(
        val cardId: String,
        val include: Boolean,
        val priority: Int,
        val summary: String = "",
        val advice: String = "",
        val urgency: AdviceUrgency = AdviceUrgency.NORMAL,
        val carClimate: CarClimateMode? = null,
        val carClimateDecided: Boolean = false,
        val musicIndices: List<Int>? = null,
        val newsIndices: List<Int>? = null,
    )

    private fun scenePrompt(
        cards: List<BriefingCard>,
        slot: TimeSlot,
        now: Long,
        situation: BriefingSituation? = null
    ): JSONObject {
        val scene = JSONObject()
            .put("slot", slot.name)
            .put("now", time(now))
        situation?.latestWorkout?.takeIf { it.hasData }?.let { workout ->
            scene.put("lastWorkout", JSONObject().apply {
                put("displayName", workout.displayName.ifBlank { "运动" })
                put("startTime", time(workout.startTime))
                put("endTime", time(workout.endTime))
                put("durationMinutes", workout.durationMinutes)
                workout.calories?.let { put("calories", it) }
                workout.distanceMeters?.let { put("distanceMeters", it) }
                workout.steps?.let { put("steps", it) }
                workout.avgHeartRate?.let { put("avgHeartRate", it) }
                put("minutesSinceEnd", ((now - workout.endTime) / 60_000L).coerceAtLeast(0L))
            })
        }
        cards.filterIsInstance<WeatherCard>().firstOrNull()?.data?.let { weather ->
            val parts = buildList {
                weather.condition.takeIf { it.isNotBlank() }?.let { add(it) }
                weather.temp?.let { add("${it}℃") }
                if (weather.tempMin != null && weather.tempMax != null) add("${weather.tempMin}~${weather.tempMax}℃")
                weather.city.takeIf { it.isNotBlank() }?.let { add(it) }
            }
            if (parts.isNotEmpty()) scene.put("weather", parts.joinToString(" "))
        }
        val upcoming = cards.mapNotNull { card ->
            // keep existing upcoming summary building
            when (card) {
                is CommuteCard -> {
                    val mode = JourneyClassifier.of(card) ?: JourneyMode.DRIVE_COMMUTE
                    val route = card.purpose.ifBlank { card.data.routeName }.ifBlank { "通勤" }
                    val leave = card.leaveByTime.takeIf { it > 0L }?.let { "，建议 ${formatClock(it)} 出发" }.orEmpty()
                    val minutes = card.data.durationMinutes.takeIf { it > 0 }?.let { "，约 $it 分钟" }.orEmpty()
                    val traffic = card.data.condition.takeIf { it.isNotBlank() }?.let { "，路况$it" }.orEmpty()
                    "${mode.label}：$route$leave$minutes$traffic"
                }
                is MeetingCard -> {
                    val drive = JourneyClassifier.of(card) == JourneyMode.DRIVE_TO_EVENT
                    val leave = card.leaveByTime.takeIf { it > 0L }?.let { "，建议 ${formatClock(it)} 出发" }.orEmpty()
                    listOfNotNull(
                        if (drive) "驾车前往日程" else "日程",
                        "${formatClock(card.startTime)} 开始",
                        card.title.take(30),
                        card.location.takeIf { it.isNotBlank() }?.let { "地点 $it" }
                    ).joinToString(" ") + leave
                }
                is TrainCard -> listOfNotNull(
                    "火车 ${card.trainNo}",
                    "${formatClock(card.depTime)} 发车",
                    listOfNotNull(
                        card.fromStation.takeIf { it.isNotBlank() },
                        card.toStation.takeIf { it.isNotBlank() }
                    ).joinToString("→").takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty().trim(),
                    card.leaveByTime.takeIf { it > 0L }?.let { "建议 ${formatClock(it)} 出发" },
                    JourneyClassifier.prepLabel(JourneyMode.TRAIN),
                    card.checkInGate.takeIf { it.isNotBlank() }?.let { "检票口 $it" },
                    card.waitingRoom.takeIf { it.isNotBlank() }?.let { "候车室 $it" },
                ).filter { it.isNotBlank() }.joinToString("，")
                is FlightCard -> listOfNotNull(
                    "航班 ${card.flightNo}",
                    "${formatClock(card.depTime)} 起飞",
                    listOfNotNull(
                        card.depAirport.takeIf { it.isNotBlank() },
                        card.arrAirport.takeIf { it.isNotBlank() }
                    ).joinToString("→").takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty().trim(),
                    card.leaveByTime.takeIf { it > 0L }?.let { "建议 ${formatClock(it)} 出发" },
                    JourneyClassifier.prepLabel(JourneyMode.FLIGHT),
                    card.counter.takeIf { it.isNotBlank() }?.let { "值机 $it" },
                    card.boardingGate.takeIf { it.isNotBlank() }?.let { "登机口 $it" },
                ).filter { it.isNotBlank() }.joinToString("，")
                else -> null
            }
        }.take(6)
        val upcomingArray = JSONArray(upcoming)
        if (upcoming.isNotEmpty()) scene.put("upcoming", upcomingArray)
        if (situation != null) {
            scene.put("signals", buildSignals(cards, situation, now, upcomingArray))
        }
        return scene
    }

    private fun buildSignals(
        cards: List<BriefingCard>,
        situation: BriefingSituation,
        now: Long,
        upcoming: JSONArray
    ): JSONObject = JSONObject().apply {
        put("leavingSoon", situation.leavingSoon)
        if (situation.leaveBy > 0L) {
            put("leaveBy", time(situation.leaveBy))
            put("leaveWithinMinutes", situation.leaveWithinMinutes ?: 0)
            put("leaveReason", situation.leaveReason)
        }
        put("atHome", situation.atHome)
        if (situation.homeReason.isNotBlank()) put("homeReason", situation.homeReason)
        put("pendingParcels", situation.pendingParcels)
        put("arrivedParcels", situation.arrivedParcels)
        if (situation.parcelStatusSummary.isNotBlank()) put("parcelStatusSummary", situation.parcelStatusSummary)
        put("weatherBad", situation.weatherBad)
        if (situation.weatherSummary.isNotBlank()) put("weatherSummary", situation.weatherSummary)
        situation.stressLevel?.let { put("stressLevel", it) }
        if (situation.morningWakeup) put("morningWakeup", true)
        put("workday", situation.workday)
        put("hasWorkCommute", situation.hasWorkCommute)
        if (upcoming.length() > 0) put("upcoming", upcoming)

        val weatherAlertCard = cards.filterIsInstance<WeatherAlertCard>().firstOrNull()
        val weatherData = weatherAlertCard?.data ?: cards.filterIsInstance<WeatherCard>().firstOrNull()?.data
        weatherData?.let { weather ->
            put("weather", JSONObject().apply {
                weather.condition.takeIf { it.isNotBlank() }?.let { put("condition", it) }
                weather.temp?.let { put("tempC", it) }
                weather.feelTemp?.let { put("feelTempC", it) }
                weather.tempMin?.let { put("tempMinC", it) }
                weather.tempMax?.let { put("tempMaxC", it) }
                weather.wind.takeIf { it.isNotBlank() }?.let { put("wind", it) }
                weather.city.takeIf { it.isNotBlank() }?.let { put("city", it) }
                weather.aqi?.takeIf { it >= 0 }?.let { put("aqi", it) }
                weather.alert.takeIf { it.isNotBlank() }?.let { put("alert", it) }
            })
        }
        weatherAlertCard?.alerts?.takeIf { it.isNotEmpty() }?.let { put("weatherAlerts", JSONArray(it)) }
        cards.filterIsInstance<CarCard>().firstOrNull()?.let { car ->
            put("car", JSONObject().apply {
                put("provider", car.provider.displayName)
                car.data.model.takeIf { it.isNotBlank() }?.let { put("model", it) }
                car.data.batteryPercent?.let { put("batteryPercent", it) }
                car.data.remainingRangeKm?.let { put("remainingRangeKm", it) }
                car.data.cltcRangeKm?.let { put("cltcRangeKm", it) }
                car.data.realRangeKm?.let { put("realRangeKm", it) }
                car.data.totalMileageKm?.let { put("totalMileageKm", it) }
                car.data.insideTempC?.let { put("insideTempC", it) }
                car.data.outsideTempC?.let { put("outsideTempC", it) }
                car.ambientTempC?.let { put("ambientTempC", it) }
                car.data.chargeState?.let { put("chargeState", it); put("charging", it > 0) }
            })
        }
        val mijiaAlerts = cards.filterIsInstance<MijiaAbnormalCard>().flatMap { it.alerts }
        if (mijiaAlerts.isNotEmpty()) {
            put("mijiaAlerts", JSONArray(mijiaAlerts.map { alert ->
                JSONObject().apply {
                    put("device", alert.deviceName.take(40))
                    put("issue", alert.issue.take(120))
                    if (alert.detail.isNotBlank()) put("detail", alert.detail.take(100))
                }
            }))
        }
        situation.latestWorkout?.takeIf { it.hasData }?.let { workout ->
            put("lastWorkout", JSONObject().apply {
                put("displayName", workout.displayName.ifBlank { "运动" })
                put("startTime", time(workout.startTime))
                put("endTime", time(workout.endTime))
                put("durationMinutes", workout.durationMinutes)
                workout.calories?.let { put("calories", it) }
                workout.distanceMeters?.let { put("distanceMeters", it) }
                put("minutesSinceEnd", ((now - workout.endTime) / 60_000L).coerceAtLeast(0L))
                put("analysisOnly", true)
            })
        }
    }

    fun buildCardPrompt(
        cards: List<BriefingCard>,
        cardIndex: Int,
        slot: TimeSlot,
        now: Long,
        situation: BriefingSituation = BriefingSituation.from(cards, now),
        feedback: List<RecommendationRating> = emptyList(),
        profile: PreferenceProfile = PreferenceProfile.EMPTY
    ): String {
        val card = cards.getOrNull(cardIndex) ?: return ""
        val id = "c$cardIndex"
        val catalog = describe(card).put("id", id)
        val mediaBlock = when (card) {
            is MusicCard -> {
                val songs = listOf(card.data) + card.recommendations
                val json = JSONArray(songs.mapIndexed { index, song ->
                    JSONObject().put("id", "m$index")
                        .put("title", song.songTitle.take(100))
                        .put("artist", song.artist.take(60))
                        .put("tag", song.tag)
                        .put("source", song.provider.displayName)
                })
                """如果 include=true，请用 music 返回按推荐顺序排列的歌曲 ID，最多 ${BriefingDecisionPolicy.MAX_MUSIC_SELECTION} 首；有两首以上时至少 ${BriefingDecisionPolicy.MIN_MUSIC_SELECTION} 首，结合压力与偏好：$json"""
            }
            is NewsCard -> {
                val articles = card.data.items
                val json = JSONArray(articles.mapIndexed { index, article ->
                    JSONObject().put("id", "n$index")
                        .put("title", article.title.take(140))
                        .put("source", article.source.take(40))
                        .put("minutesAgo", (now - article.publishedAt) / 60_000L)
                })
                """如果 include=true，请用 news 返回按重要性和时效排序的新闻 ID，最多 ${BriefingDecisionPolicy.MAX_NEWS_SELECTION} 条并尽量覆盖至少 ${BriefingDecisionPolicy.MIN_NEWS_SOURCES} 家媒体：$json"""
            }
            else -> ""
        }
        val preferenceBlock = buildString {
            if (profile.promptSummary.isNotBlank()) append("用户长期偏好：${profile.promptSummary.take(160)}。")
            if (feedback.isNotEmpty()) {
                append("近期点赞点踩：${RecommendationFeedback.promptHistory(feedback).toString().take(160)}。")
            }
        }
        val schema = BriefingDecisionPolicy.cardOutputSchema(card)
        return """
            你是个人简报 AI 单卡分析器。现在 ${Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDateTime()}，时段 $slot。
            只分析下面这一张候选卡片，不要考虑其他卡片，回答尽量简短。
            ${BriefingDecisionPolicy.cardRules(card, slot, now)}
            $mediaBlock
            只返回一个 JSON 对象，不要数组包裹，不要解释：$schema
            $preferenceBlock
            场景=${scenePrompt(cards, slot, now, situation)}
            ${situation.promptText(now)}
            卡片=${catalog}
        """.trimIndent()
    }

    fun extractCardJson(text: String): String? {
        val answer = text.substringAfterLast("</think>")
        if ("<think>" in answer) return null
        val start = answer.indexOf('{')
        val end = answer.lastIndexOf('}')
        if (start < 0 || end < start) return null
        val candidate = answer.substring(start, end + 1)
        val json = runCatching { JSONObject(candidate) }.getOrNull() ?: return null
        return candidate.takeIf {
            json.optString("cardId").isNotBlank() && (json.has("include") || json.has("priority"))
        }
    }

    fun applyCardResponse(card: BriefingCard, response: String): CardAnalysis? = runCatching {
        val json = JSONObject(extractCardJson(response) ?: return null)
        val cardId = json.optString("cardId").trim()
        if (cardId.isBlank()) return null
        val include = if (required(card)) true else json.optBoolean("include", true)
        val priority = json.optInt("priority", 50).coerceIn(0, 100)
        val summary = json.optString("summary")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('"', '“', '”')
            .take(80)
        val advice = if (BriefingDecisionPolicy.needsAdvice(card)) {
            json.optString("advice")
                .replace(Regex("\\s+"), " ")
                .trim()
                .trim('"', '“', '”')
                .take(80)
        } else ""
        val urgency = parseUrgency(json.optString("urgency"))
        val rawClimate = json.optString("carClimate").trim()
        val carClimate = if (card is CarCard) CarClimateAdvisor.parseMode(rawClimate) else null
        val carClimateExplicitNone = if (card is CarCard) {
            rawClimate.lowercase() in setOf("none", "no", "off", "false", "不需要", "无")
        } else false
        val musicIndices = if (card is MusicCard) {
            json.optJSONArray("music")?.let { indices(it, 'm', 1 + card.recommendations.size) }
        } else null
        val newsIndices = if (card is NewsCard) {
            json.optJSONArray("news")?.let { indices(it, 'n', card.data.items.size) }
        } else null
        CardAnalysis(
            cardId = cardId,
            include = include,
            priority = priority,
            summary = summary,
            advice = advice,
            urgency = urgency,
            carClimate = carClimate,
            carClimateDecided = carClimate != null || carClimateExplicitNone,
            musicIndices = musicIndices,
            newsIndices = newsIndices,
        )
    }.getOrNull()

    private fun parseUrgency(raw: String?): AdviceUrgency = when (raw?.trim()?.lowercase()) {
        "critical", "紧急", "严重", "最高" -> AdviceUrgency.CRITICAL
        "high", "高", "重要" -> AdviceUrgency.HIGH
        "low", "低" -> AdviceUrgency.LOW
        else -> AdviceUrgency.NORMAL
    }

    fun assemblePlan(
        candidates: List<BriefingCard>,
        analyses: Map<Int, CardAnalysis>,
        slot: TimeSlot,
        now: Long
    ): AiBriefingPlan? {
        if (candidates.isEmpty()) return null
        data class Entry(val index: Int, val card: BriefingCard, val analysis: CardAnalysis?)
        val entries = candidates.mapIndexedNotNull { index, card ->
            val analysis = analyses[index]
            if (analysis != null && !analysis.include && !required(card)) null
            else Entry(index, card, analysis)
        }
        if (entries.isEmpty()) return null
        val orderedEntries = entries.sortedWith(
            compareByDescending<Entry> { it.analysis?.priority ?: (50 - it.index).coerceAtLeast(0) }
                .thenBy { it.index }
        )
        var carClimateDecided = false
        val ordered = orderedEntries.map { entry ->
            val card = entry.card
            val analysis = entry.analysis
            when (card) {
                is MusicCard -> {
                    val songs = listOf(card.data) + card.recommendations
                    val chosen = analysis?.musicIndices
                        ?.take(BriefingDecisionPolicy.MAX_MUSIC_SELECTION)
                        ?.mapNotNull { songs.getOrNull(it) }
                        .orEmpty()
                    val validCount = card.data.source != MusicSource.RECOMMENDATION ||
                        chosen.size >= minOf(BriefingDecisionPolicy.MIN_MUSIC_SELECTION, songs.size)
                    if (chosen.isNotEmpty() && validCount) {
                        card.copy(data = chosen.first(), recommendations = chosen.drop(1))
                    } else card
                }
                is NewsCard -> {
                    val articles = card.data.items
                    val chosen = analysis?.newsIndices
                        ?.take(BriefingDecisionPolicy.MAX_NEWS_SELECTION)
                        ?.mapNotNull { articles.getOrNull(it) }
                        .orEmpty()
                    val availableSources = articles.map { it.source }.distinct().size
                    val selectedSources = chosen.map { it.source }.distinct().size
                    if (chosen.isNotEmpty() && selectedSources >= minOf(BriefingDecisionPolicy.MIN_NEWS_SOURCES, availableSources)) {
                        card.copy(data = NewsItemData.fromArticles(chosen))
                    } else card
                }
                is CarCard -> {
                    if (analysis?.carClimateDecided == true) carClimateDecided = true
                    val mode = analysis?.carClimate
                    if (mode != null) {
                        card.copy(climate = CarClimateAdvisor.fromMode(card.data, card.ambientTempC, mode))
                    } else card
                }
                else -> card
            }
        }
        val cardAdvices = orderedEntries.mapNotNull { entry ->
            val analysis = entry.analysis
            if (analysis != null && analysis.advice.isNotBlank()) {
                entry.card.id to CardAdvice(analysis.advice, analysis.urgency)
            } else null
        }.toMap()
        val summaries = orderedEntries.mapNotNull { entry ->
            entry.analysis?.summary?.takeIf { it.isNotBlank() }
        }.take(3)
        val topAdvice = orderedEntries.firstOrNull { entry ->
            entry.analysis?.advice?.isNotBlank() == true
        }?.analysis?.advice
        val parts = buildList {
            addAll(summaries)
            if (topAdvice != null && summaries.none { it.contains(topAdvice) || topAdvice.contains(it) }) {
                add(topAdvice)
            }
        }
        val hour = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour
        val speech = if (parts.isEmpty()) "" else buildString {
            append(io.github.ericfl1998.hyperbrief.engine.GreetingClock.greeting(hour)).append("。")
            parts.forEach { part ->
                append(part)
                if (part.lastOrNull() !in listOf('。', '！', '？', '…')) append('。')
            }
        }.take(160)
        return AiBriefingPlan(
            cards = ordered,
            speech = speech,
            carClimateDecided = carClimateDecided,
            cardAdvices = cardAdvices,
        )
    }

    private fun indices(array: JSONArray, prefix: Char, size: Int): List<Int>? {
        val result = (0 until array.length()).map { index ->
            val id = array.optString(index)
            if (!id.startsWith(prefix)) return null
            id.substring(1).toIntOrNull()?.takeIf { it in 0 until size && id == "$prefix$it" } ?: return null
        }
        return result.takeIf { it.distinct().size == it.size }
    }

    private fun required(card: BriefingCard): Boolean = BriefingDecisionPolicy.required(card)

    private fun describe(card: BriefingCard): JSONObject {
        val obj = JSONObject().put("required", required(card))
        return when (card) {
            is MeetingCard -> obj.put("type", "日程")
                .put("journeyMode", JourneyClassifier.of(card)?.label.orEmpty())
                .put("title", card.title.take(100)).put("start", time(card.startTime)).put("end", time(card.endTime)).apply {
                if (card.location.isNotBlank()) put("location", card.location.take(100))
                if (card.leaveByTime > 0) put("leaveBy", time(card.leaveByTime)).put("commuteMinutes", card.commuteMinutes).put("traffic", card.trafficCondition)
            }
            is TrainCard -> obj.put("type", "火车").put("journeyMode", JourneyMode.TRAIN.label).put("code", card.trainNo).put("departure", time(card.depTime))
                .put("from", card.fromStation).put("to", card.toStation)
                .put("prepMinutes", JourneyClassifier.prepMinutes(JourneyMode.TRAIN))
                .put("prepLabel", JourneyClassifier.prepLabel(JourneyMode.TRAIN)).apply {
                    if (card.leaveByTime > 0) put("leaveBy", time(card.leaveByTime)).put("commuteMinutes", card.commuteMinutes).put("traffic", card.trafficCondition)
                    if (card.checkInGate.isNotBlank()) put("checkInGate", card.checkInGate)
                    if (card.waitingRoom.isNotBlank()) put("waitingRoom", card.waitingRoom)
                    if (card.seat.isNotBlank()) put("seat", card.seat)
                }
            is FlightCard -> obj.put("type", "航班").put("journeyMode", JourneyMode.FLIGHT.label).put("code", card.flightNo).put("departure", time(card.depTime))
                .put("from", card.depAirport).put("to", card.arrAirport)
                .put("prepMinutes", JourneyClassifier.prepMinutes(JourneyMode.FLIGHT))
                .put("prepLabel", JourneyClassifier.prepLabel(JourneyMode.FLIGHT)).apply {
                    if (card.leaveByTime > 0) put("leaveBy", time(card.leaveByTime)).put("commuteMinutes", card.commuteMinutes).put("traffic", card.trafficCondition)
                    if (card.boardingGate.isNotBlank()) put("boardingGate", card.boardingGate)
                    if (card.counter.isNotBlank()) put("counter", card.counter)
                    if (card.seat.isNotBlank()) put("seat", card.seat)
                }
            is WeatherCard -> obj.put("type", "天气").put("temperature", card.data.temp).put("condition", card.data.condition).put("alert", card.data.alert)
                .put("city", card.data.city).put("low", card.data.tempMin).put("high", card.data.tempMax)
            is WeatherAlertCard -> obj.put("type", "异常天气").put("city", card.data.city).put("condition", card.data.condition)
                .put("temperature", card.data.temp).put("low", card.data.tempMin).put("high", card.data.tempMax)
                .put("wind", card.data.wind).put("alert", card.data.alert).put("aqi", card.data.aqi)
                .put("alerts", JSONArray(card.alerts))
            is DestinationWeatherCard -> obj.put("type", "目的地天气").put("destination", card.destination)
                .put("city", card.data.city).put("date", card.dateLabel).put("daysAway", card.daysAway)
                .put("condition", card.data.condition).put("low", card.data.tempMin).put("high", card.data.tempMax)
                .put("wind", card.data.wind).put("alert", card.data.alert).put("clothing", card.clothingAdvice.take(120))
            is SleepCard -> obj.put("type", "睡眠").put("score", card.data.score).put("minutes", card.data.durationMinutes)
                .put("deep", card.data.deepSleepMinutes).put("light", card.data.lightSleepMinutes).put("rem", card.data.remSleepMinutes).put("awake", card.data.awakeMinutes)
            is RainbowCard -> obj.put("type", "活动").put("steps", card.data.steps).put("target", card.data.stepsTarget)
                .put("activeMinutes", card.data.activeMinutes).put("calories", card.data.calories)
            is CommuteCard -> obj.put("type", "通勤")
                .put("journeyMode", JourneyClassifier.of(card)?.label.orEmpty())
                .put("route", card.data.routeName).put("minutes", card.data.durationMinutes)
                .put("condition", card.data.condition).put("suggestion", card.data.suggestion.take(150)).apply {
                if (card.purpose.isNotBlank()) put("purpose", card.purpose)
                if (card.leaveByTime > 0) put("leaveBy", time(card.leaveByTime))
                if (card.targetTime > 0) put("targetTime", time(card.targetTime))
            }
            is MijiaCard -> obj.put("type", "米家").put("device", card.data.deviceName).put("action", card.data.actionName).put("suggestion", card.data.suggestionText.take(150)).put("executable", card.data.isExecutable)
            is MijiaAbnormalCard -> obj.put("type", "米家设备异常").apply {
                if (card.contextHint.isNotBlank()) put("contextHint", card.contextHint)
                put("alerts", JSONArray(card.alerts.map { alert ->
                    JSONObject()
                        .put("device", alert.deviceName.take(40))
                        .put("issue", alert.issue.take(120))
                        .put("detail", alert.detail.take(100))
                }))
            }
            is MusicCard -> obj.put("type", "音乐").put("provider", card.data.provider.displayName).put("mode", card.data.source.name)
            is NewsCard -> obj.put("type", "新闻")
            is ExpressCard -> obj.put("type", "快递").put("parcels", JSONArray(card.parcels.map { parcel ->
                JSONObject()
                    .put("courier", parcel.courier.take(30))
                    .put("order", parcel.order.take(40))
                    .put("status", parcel.status.take(100))
                    .put("displayOnCard", parcel.displayOnCard)
            }))
            is CarCard -> obj.put("type", "小米汽车").apply {
                if (card.data.model.isNotBlank()) put("model", card.data.model.take(30))
                card.data.batteryPercent?.let { put("batteryPercent", it) }
                card.data.remainingRangeKm?.let { put("remainingRangeKm", it) }
                card.data.cltcRangeKm?.let { put("cltcRangeKm", it) }
                card.data.realRangeKm?.let { put("realRangeKm", it) }
                card.data.totalMileageKm?.let { put("totalMileageKm", it) }
                card.data.insideTempC?.let { put("insideTempC", it) }
                card.data.outsideTempC?.let { put("outsideTempC", it) }
                card.ambientTempC?.let { put("ambientTempC", it) }
                card.data.chargeState?.let { put("chargeState", it) }
                val assessment = SmartCarAdvisor.assess(card.data)
                put("status", assessment.badge)
                put("headline", assessment.headline)
                put("suggestion", assessment.suggestion)
                put("urgent", assessment.urgent)
                if (assessment.alerts.isNotEmpty()) put("alerts", JSONArray(assessment.alerts))
            }
        }
    }

    private fun time(value: Long): String = Instant.ofEpochMilli(value).atZone(ZoneId.systemDefault()).toLocalDateTime().toString()
}
