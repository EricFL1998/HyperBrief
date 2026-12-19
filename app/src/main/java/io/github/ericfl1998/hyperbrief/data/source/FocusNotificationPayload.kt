package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.*
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal data class FocusNotificationPayload(
    val title: String,
    val summary: String,
    val countText: String,
    val detail: String,
    val speechText: String = ""
) {
    fun toFocusJson(speaking: Boolean = false): String {
        val compactSummary = compactLine(summary)
        fun picture() = JSONObject().put("type", 1).put("pic", PICTURE_KEY)
        val island = JSONObject()
            .put("islandProperty", 1)
            .put("appContentDescription", "$title，$countText")
            .put("bigIslandArea", JSONObject()
                .put("imageTextInfoLeft", JSONObject().put("type", 1).put("picInfo", picture()))
                .put("imageTextInfoRight", JSONObject().put("type", 2)
                    .put("textInfo", JSONObject().put("title", title))))
            .put("smallIslandArea", JSONObject().put("picInfo", picture()))

        val template = JSONObject()
            .put("protocol", 1)
            .put("business", "hyperbrief")
            .put("scene", "template_v2")
            .put("ticker", title)
            .put("tickerPic", PICTURE_KEY)
            .put("tickerPicDark", PICTURE_KEY)
            .put("aodTitle", title)
            .put("aodPic", PICTURE_KEY)
            .put("enableFloat", true)
            .put("islandFirstFloat", true)
            .put("updatable", true)
            .put("param_island", island)
            .put("baseInfo", JSONObject()
                .put("type", 2)
                .put("title", title)
                .put("content", compactSummary)
                .put("subContent", countText))
            .put("hintInfo", JSONObject()
                .put("type", 1)
                .put("title", if (speaking) "正在朗读" else "朗读简报")
                .put("actionInfo", JSONObject()
                    .put("action", ACTION_SPEAK)
                    .put("actionIcon", "miui.focus.pic_speak")
                    .put("actionTitle", if (speaking) "正在朗读" else "朗读")
                    .put("actionIntentType", 1)))
        return JSONObject().put("param_v2", template).toString()
    }

    companion object {
        const val PICTURE_KEY = "miui.focus.pic_hyperbrief"
        const val ACTION_OPEN = "miui.focus.action_open"
        const val ACTION_SPEAK = "miui.focus.action_speak"
        private const val COMPACT_MAX_UNITS = 30
        private val GREETING_PREFIX = Regex("^(早上好|上午好|中午好|下午好|傍晚好|晚上好|夜深了|晚安)[，,。.!！\\s]+")
        private val SEGMENT = Regex("[^，,。.!！？?；;：:]+[，,。.!！？?；;：:]?")
        private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        /** 超级通知内容只有一行，压缩为能在单行内完整显示的摘要。 */
        fun compactLine(text: String): String {
            val normalized = text.replace(Regex("\\s+"), " ").trim()
            if (normalized.isEmpty() || displayUnits(normalized) <= COMPACT_MAX_UNITS) return normalized
            val body = normalized.replaceFirst(GREETING_PREFIX, "").trim().ifBlank { normalized }
            if (displayUnits(body) <= COMPACT_MAX_UNITS) return body
            val result = buildString {
                var units = 0
                for (segment in SEGMENT.findAll(body).map { it.value }) {
                    val width = displayUnits(segment)
                    if (units + width > COMPACT_MAX_UNITS) break
                    append(segment)
                    units += width
                }
            }.trimEnd('，', ',', '；', ';', '：', ':')
            if (result.isNotEmpty()) {
                val withEnd = if (result.last() in "。！？!?") result else "$result。"
                return if (displayUnits(withEnd) <= COMPACT_MAX_UNITS) withEnd else result + "…"
            }
            var units = 0
            val clipped = buildString {
                for (cp in body.codePoints().toArray()) {
                    val width = charUnits(cp)
                    if (units + width > COMPACT_MAX_UNITS - 2) break
                    appendCodePoint(cp)
                    units += width
                }
            }.toString()
            return clipped + "…"
        }

        private fun displayUnits(value: String): Int = value.codePoints().toArray().sumOf(::charUnits)

        private fun charUnits(codePoint: Int): Int {
            if (codePoint == 0x2026) return 2
            if (codePoint == ' '.code) return 1
            val wide = codePoint in 0x1100..0x115F ||
                codePoint in 0x2E80..0xA4CF ||
                codePoint in 0xAC00..0xD7A3 ||
                codePoint in 0xF900..0xFAFF ||
                codePoint in 0xFE30..0xFE4F ||
                codePoint in 0xFF00..0xFF60 ||
                codePoint in 0xFFE0..0xFFE6 ||
                codePoint in 0x20000..0x3FFFD
            return if (wide) 2 else 1
        }

        fun from(data: BriefingData, now: Long = System.currentTimeMillis()): FocusNotificationPayload? {
            if (data.cards.isEmpty()) return null
            val speech = data.speechText.trim()
            if (speech.isNotBlank()) {
                val title = when (data.timeSlot) {
                    TimeSlot.MORNING -> "晨间简报"
                    TimeSlot.AFTERNOON -> "午后简报"
                    TimeSlot.NIGHT -> "晚间简报"
                }
                return FocusNotificationPayload(
                    title = title,
                    summary = speech,
                    countText = "${data.cards.size} 项内容",
                    detail = speech,
                    speechText = speech
                )
            }
            val top = data.cards.firstOrNull { digest(it, data.timeSlot, now) != null } ?: data.cards.first()
            val digest = digest(top, data.timeSlot, now) ?: fallbackDigest(data)
            val content = digest.summary
            return FocusNotificationPayload(
                title = digest.title,
                summary = content,
                countText = "${data.cards.size} 项内容",
                detail = content,
                speechText = content
            )
        }

        private data class Digest(val title: String, val summary: String)

        private fun digest(card: BriefingCard, slot: TimeSlot, now: Long): Digest? = when (card) {
            is MeetingCard -> meetingDigest(card, now)
            is TrainCard -> travelDigest(
                code = card.trainNo,
                depTime = card.depTime,
                from = card.fromStation,
                to = card.toStation,
                gate = card.checkInGate,
                waitingRoom = card.waitingRoom,
                platform = "",
                seat = card.seat,
                leaveByTime = card.leaveByTime,
                commuteMinutes = card.commuteMinutes,
                trafficCondition = card.trafficCondition,
                isFlight = false,
                now = now
            )
            is FlightCard -> travelDigest(
                code = card.flightNo,
                depTime = card.depTime,
                from = card.depAirport,
                to = card.arrAirport,
                gate = card.boardingGate,
                waitingRoom = "",
                platform = "",
                seat = card.seat,
                leaveByTime = card.leaveByTime,
                commuteMinutes = card.commuteMinutes,
                trafficCondition = card.trafficCondition,
                isFlight = true,
                now = now
            )
            is WeatherCard -> weatherDigest(card.data)
            is WeatherAlertCard -> weatherAlertDigest(card)
            is DestinationWeatherCard -> destinationWeatherDigest(card)
            is SleepCard -> sleepDigest(card.data)
            is RainbowCard -> activityDigest(card.data)
            is CommuteCard -> commuteDigest(card)
            is MijiaCard -> mijiaDigest(card.data)
            is MijiaAbnormalCard -> mijiaAbnormalDigest(card)
            is MusicCard -> musicDigest(card)
            is NewsCard -> newsDigest(card)
            is ExpressCard -> expressDigest(card)
            is CarCard -> carDigest(card)
        }

        private fun meetingDigest(card: MeetingCard, now: Long): Digest? {
            val title = card.title.trim().ifBlank { return null }
            val ongoing = now in card.startTime until card.endTime
            val prefix = when {
                ongoing -> "进行中日程"
                isSameDay(card.startTime, now) -> "今日日程"
                isNextDay(card.startTime, now) -> "明日日程"
                else -> "${dayLabel(card.startTime, now)}日程"
            }
            val parts = buildList {
                add(
                    if (ongoing) "正在进行，${timeLabel(card.endTime)} 结束"
                    else "${dayLabel(card.startTime, now)} ${timeLabel(card.startTime)} 开始"
                )
                if (card.endTime > card.startTime) {
                    add("约 ${durationLabel((card.endTime - card.startTime) / 60_000L)}")
                }
                if (card.location.isNotBlank()) add("地点：${card.location.trim().take(40)}")
            }
            return Digest("$prefix · ${card.title.trim().take(22)}", parts.joinToString("，"))
        }

        private fun weatherAlertDigest(card: WeatherAlertCard): Digest? {
            val alerts = card.alerts.filter { it.isNotBlank() }
            if (alerts.isEmpty()) return null
            val city = card.data.city.trim().takeIf { it.isNotBlank() }
            val title = listOfNotNull("异常天气", city?.take(10), alerts.first().take(16))
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            val condition = listOfNotNull(
                card.data.condition.takeIf { it.isNotBlank() },
                if (card.data.tempMin != null && card.data.tempMax != null) "${card.data.tempMin}到${card.data.tempMax}℃" else card.data.temp?.let { "$it℃" }
            ).joinToString(" ")
            val summary = (listOfNotNull(condition.takeIf { it.isNotBlank() }) + alerts.take(3))
                .filter { it.isNotBlank() }
                .joinToString("，")
                .let { base -> listOf(base, card.contextHint.takeIf { it.isNotBlank() }.orEmpty()).filter { it.isNotBlank() }.joinToString("，") }
            return Digest(title, summary)
        }

        private fun destinationWeatherDigest(card: DestinationWeatherCard): Digest? {
            val place = card.destination.ifBlank { card.data.city.ifBlank { return null } }
            val range = if (card.data.tempMin != null && card.data.tempMax != null) {
                "${card.data.tempMin}到${card.data.tempMax}℃"
            } else {
                card.data.temp?.let { " ${it}℃" }.orEmpty()
            }
            val condition = card.data.condition.takeIf { it.isNotBlank() }?.let { " ${it.take(12)}" }.orEmpty()
            val advice = card.clothingAdvice.takeIf { it.isNotBlank() }?.let { "，${it.take(40)}" }.orEmpty()
            return Digest("目的地天气 · ${place.take(14)}", "${card.dateLabel}${condition}$range$advice".trim())
        }

        private fun travelDigest(
            code: String,
            depTime: Long,
            from: String,
            to: String,
            gate: String,
            waitingRoom: String,
            platform: String,
            seat: String,
            leaveByTime: Long,
            commuteMinutes: Int,
            trafficCondition: String,
            isFlight: Boolean,
            now: Long
        ): Digest? {
            if (depTime <= 0L) return null
            val prefix = when {
                isSameDay(depTime, now) -> "今日出行"
                isNextDay(depTime, now) -> "明日出行"
                else -> "${dayLabel(depTime, now)}出行"
            }
            val route = listOf(from.trim().take(18), to.trim().take(18))
                .filter { it.isNotBlank() }
                .joinToString("→")
            val headline = listOf(
                code.trim().ifBlank { if (isFlight) "航班" else "车次" }.take(16),
                route
            ).filter { it.isNotBlank() }.joinToString(" ")
            val departure = buildString {
                append("${dayLabel(depTime, now)} ${timeLabel(depTime)} ")
                when {
                    from.isNotBlank() && to.isNotBlank() -> append("从${from.trim().take(18)}出发前往${to.trim().take(18)}")
                    from.isNotBlank() -> append("从${from.trim().take(18)}出发")
                    to.isNotBlank() -> append("前往${to.trim().take(18)}")
                    else -> append(if (isFlight) "起飞" else "发车")
                }
            }
            val summary = buildList {
                add(departure)
                if (leaveByTime > 0L) {
                    val commute = buildString {
                        append("根据地图")
                        if (trafficCondition.isNotBlank()) append("路况${trafficCondition.trim()}，")
                        if (commuteMinutes > 0) append("约 $commuteMinutes 分钟，")
                        append("建议 ${timeLabel(leaveByTime)} 从家里出发")
                    }
                    add(commute)
                }
                if (gate.isNotBlank()) add((if (isFlight) "登机口 " else "检票口 ") + gate.trim().take(12))
                if (waitingRoom.isNotBlank()) add("候车室 ${waitingRoom.trim().take(16)}")
                if (platform.isNotBlank()) add("站台 ${platform.trim().take(10)}")
                if (seat.isNotBlank()) add("座位 ${seat.trim().take(16)}")
            }.joinToString("，")
            return Digest("$prefix · $headline", summary)
        }

        private fun weatherDigest(weather: WeatherData): Digest? {
            val current = listOf(
                weather.condition.trim().take(24),
                weather.temp?.let { "${it}℃" }.orEmpty()
            ).filter { it.isNotBlank() }.joinToString(" ")
            val parts = buildList {
                if (weather.city.isNotBlank()) add(weather.city.trim().take(16))
                if (current.isNotBlank()) add("当前$current")
                val minTemp = weather.tempMin
                val maxTemp = weather.tempMax
                if (minTemp != null && maxTemp != null) {
                    add("今日 ${minTemp}到${maxTemp}℃")
                } else if (maxTemp != null) {
                    add("今日最高 $maxTemp℃")
                } else if (minTemp != null) {
                    add("今日最低 $minTemp℃")
                }
                if (weather.alert.isNotBlank()) add("预警：${weather.alert.trim().take(40)}")
                if (weather.hasAqi) {
                    add("空气 ${weather.aqiText.trim().ifBlank { "AQI ${weather.aqi}" }}")
                }
            }
            if (parts.isEmpty()) return null
            val title = when {
                weather.alert.isNotBlank() -> "天气预警 · ${weather.alert.trim().take(18)}"
                current.isNotBlank() -> "当前天气 · $current"
                else -> "天气提醒"
            }
            return Digest(title, parts.joinToString("，"))
        }

        private fun sleepDigest(sleep: SleepRecord): Digest? {
            val stages = sleep.deepSleepMinutes + sleep.lightSleepMinutes + sleep.remSleepMinutes
            if (sleep.score <= 0 && sleep.durationMinutes <= 0 && stages <= 0) return null
            val parts = buildList {
                if (sleep.durationMinutes > 0) {
                    val hours = sleep.durationMinutes / 60
                    val minutes = sleep.durationMinutes % 60
                    add("睡了 " + listOfNotNull(
                        hours.takeIf { it > 0 }?.let { "$it 小时" },
                        minutes.takeIf { it > 0 }?.let { "$it 分钟" }
                    ).joinToString(" "))
                }
                if (sleep.score > 0) add("评分 ${sleep.score} 分")
                if (stages > 0) {
                    add("深睡 ${sleep.deepSleepMinutes} 分钟，浅睡 ${sleep.lightSleepMinutes} 分钟，REM ${sleep.remSleepMinutes} 分钟")
                }
            }
            val title = if (sleep.score > 0) "昨晚睡眠 · ${sleep.score} 分" else "昨晚睡眠"
            return Digest(title, parts.joinToString("，"))
        }

        private fun activityDigest(data: RainbowRingsData): Digest? {
            if (data.steps <= 0 && data.activeMinutes <= 0 && data.calories <= 0) return null
            val title = if (data.steps > 0) "今日活动 · 已走 ${data.steps} 步" else "今日活动"
            val parts = buildList {
                if (data.steps > 0 && data.stepsTarget > 0) add("目标 ${data.stepsTarget} 步")
                if (data.activeMinutes > 0) add("活动 ${data.activeMinutes} 分钟")
                if (data.calories > 0) add("消耗 ${data.calories} 千卡")
            }
            return Digest(title, parts.joinToString("，"))
        }

        private fun commuteDigest(card: CommuteCard): Digest? {
            val data = card.data
            if (data.durationMinutes <= 0 && data.routeName.isBlank() && data.condition.isBlank() && data.suggestion.isBlank()) return null
            val label = card.purpose.trim().ifBlank { "通勤路况" }
            val title = if (data.durationMinutes > 0) "$label · 预计 ${data.durationMinutes} 分钟" else label
            val summary = buildList {
                if (card.leaveByTime > 0L) add("建议 ${timeLabel(card.leaveByTime)} 从家里出发")
                if (data.routeName.isNotBlank()) add(data.routeName.trim())
                if (data.condition.isNotBlank()) add("路况${data.condition.trim()}")
                if (data.durationMinutes > 0) add("约 ${data.durationMinutes} 分钟")
                if (card.leaveByTime <= 0L && data.suggestion.isNotBlank()) add(data.suggestion.trim())
            }.joinToString("，").ifBlank { "点击查看通勤详情" }
            return Digest(title, summary)
        }

        private fun mijiaDigest(data: MijiaActionData): Digest? {
            val summary = data.suggestionText.trim().ifBlank { data.actionName.trim() }
            if (summary.isBlank()) return null
            val device = data.deviceName.trim().ifBlank { "智能家居" }.take(18)
            val action = if (summary.startsWith("建议")) summary else "建议$summary"
            return Digest("米家建议 · $device", action.take(72))
        }

        private fun mijiaAbnormalDigest(card: MijiaAbnormalCard): Digest? {
            val alerts = card.alerts.filter { it.issue.isNotBlank() || it.deviceName.isNotBlank() }
            if (alerts.isEmpty()) return null
            val first = alerts.first()
            val device = first.deviceName.ifBlank { "米家设备" }.take(16)
            val more = if (alerts.size > 1) "，共 ${alerts.size} 台设备" else ""
            val summary = listOf(
                first.issue.trim().take(42),
                card.contextHint.takeIf { it.isNotBlank() }?.take(60)
                    ?: listOf(first.detail.trim().take(40)).joinToString("")
            )
                .filter { it.isNotBlank() }
                .joinToString("，")
                .ifBlank { "设备状态异常，请打开米家处理" }
            return Digest("米家设备异常 · $device", "$summary$more")
        }

        private fun musicDigest(card: MusicCard): Digest? {
            val data = card.data
            val provider = data.provider.displayName
            if (data.songTitle.isBlank()) {
                return if (data.source == MusicSource.ENTRY) Digest(provider, "打开应用获取音乐推荐。") else null
            }
            val artist = data.artist.trim().takeIf { it.isNotBlank() }?.let { "$it 的" }.orEmpty()
            val count = card.recommendations.size + 1
            val more = if (count > 1) "，共 $count 首" else ""
            return Digest(
                "音乐推荐 · $provider",
                "推荐${artist}《${data.songTitle.trim().take(36)}》$more"
            )
        }

        private fun expressDigest(card: ExpressCard): Digest? {
            val first = card.parcels.firstOrNull() ?: return null
            val courier = first.courier.ifBlank { "包裹" }
            val extra = if (card.parcels.size > 1) "，另有 ${card.parcels.size - 1} 个包裹" else ""
            val title = if (card.parcels.size > 1) "快递动态 · $courier 等 ${card.parcels.size} 个" else "快递动态 · $courier"
            val summary = "$courier：${first.status.trim().take(60)}$extra"
            return Digest(title, summary)
        }

        private fun newsDigest(card: NewsCard): Digest? {
            val item = card.data.items.firstOrNull() ?: return null
            val source = item.source.trim().ifBlank { "热点" }.take(16)
            return Digest("今日要闻 · $source", item.title.trim().take(90))
        }

        private fun carDigest(card: CarCard): Digest? {
            val data = card.data
            if (!data.hasData) return null
            val model = data.model.trim().takeIf { it.isNotBlank() }?.take(12)
            card.climate?.let { climate ->
                val mode = if (climate.mode == CarClimateMode.HEAT) "空调制热" else "空调制冷"
                val title = listOfNotNull("空调控制", model).joinToString(" · ")
                val summary = listOf(
                    "建议提前开启$mode 至 ${climate.targetTempC}℃",
                    climate.reason
                ).filter { it.isNotBlank() }.joinToString("，").take(90)
                return Digest(title, summary)
            }
            val assessment = SmartCarAdvisor.assess(data, card.provider)
            val title = listOfNotNull("车辆状态", model).joinToString(" · ")
            val summary = listOf(assessment.headline, card.contextHint.ifBlank { assessment.suggestion })
                .filter { it.isNotBlank() }
                .joinToString("，")
                .take(90)
            return Digest(title, summary)
        }

        private fun fallbackDigest(data: BriefingData): Digest {
            val slotTitle = when (data.timeSlot) {
                TimeSlot.MORNING -> "晨间简报"
                TimeSlot.AFTERNOON -> "午后简报"
                TimeSlot.NIGHT -> "睡前简报"
            }
            val categories = data.cards.mapNotNull(::categoryLabel).distinct().take(3).joinToString(" · ")
            val speechSummary = data.speechText.trim()
                .removePrefix(greeting(data.timeSlot))
                .trim()
                .substringBefore('。')
                .trim()
                .take(72)
            val summary = speechSummary.ifBlank { categories.ifBlank { "点击查看今日简报" } }
            return Digest(slotTitle, summary)
        }

        private fun categoryLabel(card: BriefingCard): String? = when (card) {
            is MeetingCard -> "日程"
            is TrainCard, is FlightCard -> "出行"
            is WeatherCard -> "天气"
            is WeatherAlertCard -> "天气预警"
            is DestinationWeatherCard -> "目的地天气"
            is SleepCard -> "睡眠"
            is RainbowCard -> "活动"
            is CommuteCard -> "通勤"
            is MijiaCard -> "米家"
            is MijiaAbnormalCard -> "米家异常"
            is MusicCard -> "音乐"
            is NewsCard -> "要闻"
            is ExpressCard -> "快递"
            is CarCard -> "车辆"
        }

        private fun greeting(slot: TimeSlot): String = when (slot) {
            TimeSlot.MORNING -> "早上好。"
            TimeSlot.AFTERNOON -> "下午好。"
            TimeSlot.NIGHT -> "晚上好。"
        }

        private fun isSameDay(value: Long, now: Long): Boolean = localDate(value) == localDate(now)

        private fun isNextDay(value: Long, now: Long): Boolean =
            localDate(value).toEpochDay() - localDate(now).toEpochDay() == 1L

        private fun localDate(epochMillis: Long) =
            Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()

        private fun dayLabel(value: Long, now: Long): String {
            val date = localDate(value)
            val today = localDate(now)
            return when (date.toEpochDay() - today.toEpochDay()) {
                0L -> "今天"
                1L -> "明天"
                2L -> "后天"
                else -> "${date.monthValue}月${date.dayOfMonth}日"
            }
        }

        private fun timeLabel(epochMillis: Long): String =
            Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(TIME_FORMAT)

        private fun durationLabel(minutes: Long): String {
            val value = minutes.coerceAtLeast(1L)
            val hours = value / 60
            val rest = value % 60
            return when {
                hours > 0 && rest > 0L -> "$hours 小时 $rest 分钟"
                hours > 0 -> "$hours 小时"
                else -> "$value 分钟"
            }
        }
    }
}
