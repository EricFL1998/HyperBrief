package io.github.ericfl1998.hyperbrief.engine

import io.github.ericfl1998.hyperbrief.data.model.*
import io.github.ericfl1998.hyperbrief.data.source.SmartCarAdvisor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 小爱自然生活播报文案生成器 (XiaoAiSpeechGenerator)
 *
 * 核心设计准则：
 * 1. 采用自然生活化口吻，彻底去除一切排版符号（*、#、【】、序号等）
 * 2. 严禁包含任何“置顶”字样（若上游意外传入，自动替换为“重点关注”保证零事故）
 * 3. 睡眠时长整点分钟自然表达（0分钟自动略去）
 * 4. 气象温度支持 0℃ 等真值精准播报，避免缺省歧义
 * 5. 米家设备智能关怀避免“建议建议…”前缀词重叠
 */
class XiaoAiSpeechGenerator {

    companion object {
        private val UNWANTED_SYMBOLS_REGEX = Regex("[*#_`~【】\\[\\]{}（）()<>|▲▼►■●★☆]+")
        // 表情符号、箭头、装饰性符号：播报里绝不能念出来
        private val EMOJI_REGEX = Regex("[\\p{So}\\p{Cn}\\p{Co}\\p{Cs}\\uFE0F\\u20E3]+")
        private val MULTIPLE_SPACES_REGEX = Regex("\\s+")
        private val CLOCK_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")
        private const val BEDTIME_HINT = "睡前可以调暗屏幕、开启勿扰，放松一下，准备休息。"
        // 仅清理列表序号（如 “1. xxx”），且排除 2.0 这类小数
        private val LIST_NUMBERS_REGEX = Regex("(^|\\s)\\d{1,2}[.、)）](?!\\d)\\s*")
        // 温度范围统一转成“3到8度”，避免 ~ / - 被清洗或忽略后读成 38 度
        private val TEMPERATURE_RANGE_REGEX = Regex("(-?\\d{1,2})\\s*(?:~|～|至|到|—|–|-)\\s*(-?\\d{1,2})\\s*(?:℃|°|摄氏度|度)")
    }

    /**
     * 强行过滤清洗一切 Markdown 符号、控制符号与列表序号
     */
    fun sanitize(rawText: String): String {
        var text = normalizeTemperatureRanges(rawText)
        text = text.replace(LIST_NUMBERS_REGEX, " ")
        text = text.replace(UNWANTED_SYMBOLS_REGEX, "")
        // ℃ / ° 属于 Unicode So 类，先保护起来，避免被当表情删掉
        text = text.replace("℃", "\u0001").replace("°", "\u0002")
        text = text.replace(EMOJI_REGEX, "")
        text = text.replace("\u0001", "℃").replace("\u0002", "°")
        text = text.replace(MULTIPLE_SPACES_REGEX, " ")
        return text.trim()
    }

    internal fun normalizeTemperatureRanges(text: String): String =
        TEMPERATURE_RANGE_REGEX.replace(text) { match ->
            val low = match.groupValues[1]
            val high = match.groupValues[2]
            "${low}到${high}度"
        }

    /**
     * 规范化 LLM 生成的简报口语总结，保证无标记符号、无禁词且长度可控。
     */
    fun normalizeModelSpeech(raw: String): String {
        val cleaned = sanitize(raw).replace("置顶", "重点关注").trim()
        if (cleaned.isBlank()) return ""
        val clipped = if (cleaned.length > 140) {
            cleaned.take(140).substringBeforeLast('，').substringBeforeLast('。').ifBlank { cleaned.take(140) }
        } else cleaned
        return if (clipped.lastOrNull() in listOf('。', '！', '？', '…')) clipped else "$clipped。"
    }

    /**
     * 全量上下文播报入口（供上层直接传入 BriefingContext）
     */
    fun generateHolisticSpeech(context: BriefingContext): String = generate(context)

    /**
     * 晨间播报便捷入口：以具名参数快速构造晨报上下文
     */
    fun generateMorningSpeech(
        userName: String = "",
        sleepScore: Int = 0,
        sleepHours: Int = 0,
        sleepMinutes: Int = 0,
        temperature: Int? = null,
        tempCondition: String = "",
        firstEventTitle: String? = null,
        firstEventTime: String? = null,
        trainNo: String? = null,
        flightNo: String? = null,
        songTitle: String? = null,
        deviceNotice: String? = null,
        newsHighlight: String? = null
    ): String {
        return generate(
            BriefingContext(
                timeSlot = TimeSlot.MORNING,
                userName = userName,
                sleepScore = sleepScore,
                sleepHours = sleepHours,
                sleepMinutes = sleepMinutes,
                temperature = temperature,
                tempCondition = tempCondition,
                firstEventTitle = firstEventTitle,
                firstEventTime = firstEventTime,
                trainNo = trainNo,
                flightNo = flightNo,
                songTitle = songTitle,
                deviceNotice = deviceNotice,
                newsHighlight = newsHighlight
            )
        )
    }

    /**
     * 全时段自然晨报/午后/晚安播报词聚合
     */
    fun generate(context: BriefingContext): String {
        val pieces = mutableListOf<String>()

        when (context.timeSlot) {
            TimeSlot.MORNING -> {
                // 1. 晨间问候
                if (context.userName.isNotBlank()) {
                    pieces.add("早上好，${context.userName}。")
                } else {
                    pieces.add("早上好。")
                }

                // 2. 睡眠健康状况（口语化表达整点时长）
                if (context.sleepScore > 0 || context.sleepHours > 0 || context.sleepMinutes > 0) {
                    val durationText = when {
                        context.sleepHours > 0 && context.sleepMinutes > 0 ->
                            "昨晚您休息了 ${context.sleepHours} 小时 ${context.sleepMinutes} 分钟，"
                        context.sleepHours > 0 && context.sleepMinutes == 0 ->
                            "昨晚您休息了 ${context.sleepHours} 小时，"
                        context.sleepMinutes > 0 ->
                            "昨晚您休息了 ${context.sleepMinutes} 分钟，"
                        else -> "昨晚"
                    }
                    val scoreText = if (context.sleepScore > 0) "睡眠得分 ${context.sleepScore} 分，" else ""
                    pieces.add("${durationText}${scoreText}精神状态很不错。")
                }

                // 3. 天气与温度
                val weatherText = buildWeatherText(context.tempCondition, context.temperature)
                if (weatherText.isNotBlank()) {
                    pieces.add(weatherText)
                }

                // 3.5 气象预警与通勤
                if (!context.weatherAlert.isNullOrBlank()) {
                    val alert = context.weatherAlert.trim().removePrefix("预警：").removePrefix("气象台预警：")
                    pieces.add("气象提醒：$alert")
                }
                if (!context.commuteSummary.isNullOrBlank()) {
                    pieces.add("通勤路况预计${context.commuteSummary.trim()}。")
                }

                // 4. 差旅出行
                if (!context.trainNo.isNullOrBlank()) {
                    pieces.add("今天上午为您关注到 ${context.trainNo} 次列车行程，请留意发车时间。")
                }
                if (!context.flightNo.isNullOrBlank()) {
                    pieces.add("今天您有 ${context.flightNo} 航班行程，请注意提前办理值机。")
                }

                // 5. 日程安排
                if (!context.firstEventTitle.isNullOrBlank()) {
                    if (!context.firstEventTime.isNullOrBlank()) {
                        pieces.add("首个日程「${context.firstEventTitle}」将于 ${context.firstEventTime} 开始，已为您准备妥当。")
                    } else {
                        pieces.add("首个日程「${context.firstEventTitle}」已为您妥善安排。")
                    }
                }

                // 6. 热点新闻
                if (!context.newsHighlight.isNullOrBlank()) {
                    pieces.add("今日焦点要闻：${context.newsHighlight}。")
                }

                // 7. 米家设备智能关怀（避免建议前缀重叠）
                if (!context.deviceNotice.isNullOrBlank()) {
                    val notice = context.deviceNotice.trim()
                    val formattedNotice = if (notice.startsWith("建议") || notice.startsWith("已")) {
                        notice
                    } else {
                        "建议$notice"
                    }
                    pieces.add("米家生活管家提醒您：$formattedNotice。")
                }

                // 8. 音乐唤醒
                if (!context.songTitle.isNullOrBlank()) {
                    pieces.add("为您播放晨间精选音乐《${context.songTitle}》，开启美好活力的一天。")
                }
            }

            TimeSlot.AFTERNOON -> {
                // 1. 午后问候
                if (context.userName.isNotBlank()) {
                    pieces.add("下午好，${context.userName}。")
                } else {
                    pieces.add("下午好。")
                }

                // 2. 天气
                val weatherText = buildWeatherText(context.tempCondition, context.temperature)
                if (weatherText.isNotBlank()) {
                    pieces.add("午后${weatherText}")
                }

                // 3. 差旅
                if (!context.trainNo.isNullOrBlank()) {
                    pieces.add("您有 ${context.trainNo} 次列车行程，请注意候车。")
                }
                if (!context.flightNo.isNullOrBlank()) {
                    pieces.add("您有 ${context.flightNo} 航班出行安排，请留意登机口信息。")
                }

                // 4. 下午日程
                if (!context.firstEventTitle.isNullOrBlank()) {
                    if (!context.firstEventTime.isNullOrBlank()) {
                        pieces.add("接下来的重要日程「${context.firstEventTitle}」定于 ${context.firstEventTime}。")
                    } else {
                        pieces.add("接下来的重要日程有「${context.firstEventTitle}」。")
                    }
                }

                // 5. 新闻
                if (!context.newsHighlight.isNullOrBlank()) {
                    pieces.add("热点资讯关注：${context.newsHighlight}。")
                }

                // 6. 米家设备
                if (!context.deviceNotice.isNullOrBlank()) {
                    pieces.add("米家设备关怀：${context.deviceNotice}。")
                }

                // 7. 音乐
                if (!context.songTitle.isNullOrBlank()) {
                    pieces.add("为您送上下午提神音乐《${context.songTitle}》，保持轻松好心情。")
                }
            }

            TimeSlot.NIGHT -> {
                // 1. 晚间问候
                if (context.userName.isNotBlank()) {
                    pieces.add("晚上好，${context.userName}。")
                } else {
                    pieces.add("晚上好。")
                }
                pieces.add(BEDTIME_HINT)

                // 2. 夜间天气
                val weatherText = buildWeatherText(context.tempCondition, context.temperature)
                if (weatherText.isNotBlank()) {
                    pieces.add("夜间${weatherText}")
                }

                // 3. 次日或夜间日程预告
                if (!context.firstEventTitle.isNullOrBlank()) {
                    val timeHint = if (!context.firstEventTime.isNullOrBlank()) "（${context.firstEventTime}）" else ""
                    pieces.add("接下来的重要日程「${context.firstEventTitle}」${timeHint}已就绪。")
                }

                // 4. 差旅提醒
                if (!context.trainNo.isNullOrBlank()) {
                    pieces.add("明日您有 ${context.trainNo} 次列车行程，请提前备好出行物品。")
                }
                if (!context.flightNo.isNullOrBlank()) {
                    pieces.add("明日您有 ${context.flightNo} 航班出行，请尽早休息。")
                }

                // 5. 米家晚间场景关怀
                if (!context.deviceNotice.isNullOrBlank()) {
                    pieces.add("米家晚间设备提示：${context.deviceNotice}。")
                }

                // 6. 晚安轻音乐
                if (!context.songTitle.isNullOrBlank()) {
                    pieces.add("为您播放助眠轻音乐《${context.songTitle}》，祝您今夜好梦。")
                }
            }
        }

        val joined = pieces.joinToString(" ")
        val sanitized = sanitize(joined)

        // 强行禁令保证：严禁包含任何“置顶”字样
        if (sanitized.contains("置顶")) {
            return sanitized.replace("置顶", "重点关注")
        }
        return sanitized
    }

    fun generateFromCards(slot: TimeSlot, cards: List<BriefingCard>, now: Long = System.currentTimeMillis()): String {
        if (cards.isEmpty()) return ""
        val hour = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour
        val greeting = when (slot) {
            TimeSlot.MORNING -> "早上好。"
            TimeSlot.AFTERNOON -> "${GreetingClock.greeting(hour)}。"
            TimeSlot.NIGHT -> "晚上好。 $BEDTIME_HINT"
        }
        val maxFacts = if (slot == TimeSlot.MORNING) 3 else 2
        val facts = cards.mapNotNull { card -> cardFact(slot, card) }
            .filter { it.isNotBlank() }
            .take(maxFacts)
        return sanitize((listOf(greeting) + facts).joinToString(" ")).replace("置顶", "重点关注")
    }

    private fun cardFact(slot: TimeSlot, card: BriefingCard): String? = when (card) {
        is RainbowCard -> card.data.steps.takeIf { it > 0 }?.let {
            if (slot == TimeSlot.NIGHT) "今天走了 $it 步。" else "目前走了 $it 步。"
        }
        is SleepCard -> if (slot != TimeSlot.MORNING) null else {
            val sleep = card.data
            val duration = listOfNotNull(
                (sleep.durationMinutes / 60).takeIf { it > 0 }?.let { "$it 小时" },
                (sleep.durationMinutes % 60).takeIf { it > 0 }?.let { "$it 分钟" }
            ).joinToString(" ")
            val details = listOfNotNull(duration.takeIf { it.isNotBlank() }?.let { "昨晚睡了 $it" },
                sleep.score.takeIf { it > 0 }?.let { "睡眠评分 $it 分" })
            details.takeIf { it.isNotEmpty() }?.joinToString("，", postfix = "。")
        }
        is WeatherCard -> buildWeatherText(card.data.condition, card.data.temp).takeIf { it.isNotBlank() }
        is WeatherAlertCard -> card.alerts.firstOrNull()?.takeIf { it.isNotBlank() }?.let { alert ->
            val city = card.data.city.takeIf { it.isNotBlank() }?.let { "，$it" }.orEmpty()
            val hint = card.contextHint.trim().takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
            "异常天气提醒${city}：${alert.take(48)}。$hint"
        }
        is DestinationWeatherCard -> {
            val place = card.destination.ifBlank { card.data.city.ifBlank { "目的地" } }
            val range = if (card.data.tempMin != null && card.data.tempMax != null) {
                " ${card.data.tempMin}到${card.data.tempMax}度"
            } else {
                card.data.temp?.let { " $it℃" }.orEmpty()
            }
            val condition = card.data.condition.takeIf { it.isNotBlank() }?.let { "，${it}" }.orEmpty()
            val advice = card.clothingAdvice.takeIf { it.isNotBlank() }?.let { "，${it.take(24)}" }.orEmpty()
            "去${place}${card.dateLabel}${condition}${range}${advice}。".trim()
        }
        is MeetingCard -> "你${relativeDay(card.startTime)} ${formatClock(card.startTime)} 有「${card.title.take(24)}」的安排，记得留意时间。"
        is TrainCard -> (
            "${formatDateTime(card.depTime)} 有 ${card.trainNo} 次列车行程。" +
                travelAdviceText(card.leaveByTime, card.commuteMinutes, card.trafficCondition)
            ).trim()
        is FlightCard -> (
            "${formatDateTime(card.depTime)} 有 ${card.flightNo} 航班行程。" +
                travelAdviceText(card.leaveByTime, card.commuteMinutes, card.trafficCondition)
            ).trim()
        is CommuteCard -> listOfNotNull(
            card.purpose.takeIf { it.isNotBlank() } ?: card.data.routeName.takeIf { it.isNotBlank() },
            card.data.durationMinutes.takeIf { it > 0 }?.let { "预计 $it 分钟" },
            card.data.condition.takeIf { it.isNotBlank() }?.let { "路况$it" },
            card.leaveByTime.takeIf { it > 0 }?.let { "建议 ${formatClock(it)} 从家里出发" }
                ?: card.data.suggestion.takeIf { it.isNotBlank() }
        ).takeIf { it.isNotEmpty() }?.joinToString("，", prefix = "通勤：", postfix = "。")
        is MijiaCard -> card.data.suggestionText.ifBlank { listOf(card.data.deviceName, card.data.actionName).filter(String::isNotBlank).joinToString(" ") }
            .takeIf { it.isNotBlank() }?.let { "米家提醒：$it。" }
        is MijiaAbnormalCard -> card.alerts.firstOrNull()?.let { alert ->
            val device = alert.deviceName.ifBlank { "米家设备" }
            val issue = alert.issue.ifBlank { alert.detail }
            val hint = card.contextHint.trim().takeIf { it.isNotBlank() }
            if (hint != null) {
                "米家设备异常：${device}${if (issue.isNotBlank()) "，${issue.take(36)}" else ""}。$hint"
            } else {
                "米家设备异常：${device}${if (issue.isNotBlank()) "，${issue.take(36)}" else ""}，请及时处理。"
            }
        }
        is MusicCard -> card.data.takeIf { it.source != MusicSource.ENTRY && it.songTitle.isNotBlank() }?.let {
            val artist = it.artist.takeIf(String::isNotBlank)?.let { name -> "$name 的" }.orEmpty()
            if (it.source == MusicSource.MEDIA_SESSION) "可以继续收听${artist}《${it.songTitle}》。"
            else "推荐听${artist}《${it.songTitle}》。"
        }
        is NewsCard -> card.data.items.firstOrNull()?.let { "要闻：${it.title.take(30)}。" }
        is ExpressCard -> card.parcels.firstOrNull()?.let { parcel ->
            val courier = parcel.courier.removeSuffix("快递").ifBlank { "快递" }
            val count = card.parcels.size
            val arrived = parcel.isArrivedForPickup
            if (arrived) "你有 $count 个${courier}快递已经到了，记得去取。"
            else "你有 $count 个${courier}快递在路上，记得留意取件。"
        }
        is CarCard -> card.climate?.let { climate ->
            val modeText = if (climate.mode == CarClimateMode.HEAT) "制热预热" else "空调制冷"
            val temps = listOfNotNull(
                climate.insideTempC?.let { "车内 $it 度" },
                climate.outsideTempC?.let { "车外 $it 度" }
            ).joinToString("，")
            val prefix = card.data.model.trim().takeIf { it.isNotBlank() }?.let { "$it " }.orEmpty()
            "${prefix}即将用车${if (temps.isNotBlank()) "，$temps" else ""}，建议提前开启${modeText}。"
        } ?: card.contextHint.takeIf { it.isNotBlank() } ?: SmartCarAdvisor.spoken(card.data, card.provider)
    }

    private fun relativeDay(time: Long, now: Long = System.currentTimeMillis()): String {
        val zone = ZoneId.systemDefault()
        val target = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (java.time.temporal.ChronoUnit.DAYS.between(today, target)) {
            0L -> "今天"
            1L -> "明天"
            2L -> "后天"
            else -> "${target.monthValue}月${target.dayOfMonth}日"
        }
    }

    private fun formatDateTime(time: Long): String = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("M月d日 HH:mm"))

    private fun formatClock(time: Long): String =
        Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).format(CLOCK_FORMATTER)

    private fun travelAdviceText(
        leaveByTime: Long,
        commuteMinutes: Int,
        trafficCondition: String
    ): String {
        if (leaveByTime <= 0L) return ""
        val parts = listOfNotNull(
            "根据高德地图",
            trafficCondition.takeIf { it.isNotBlank() }?.let { "路况$it" },
            commuteMinutes.takeIf { it > 0 }?.let { "驾车约 $it 分钟" },
            "建议 ${formatClock(leaveByTime)} 左右从家里出发"
        )
        return parts.joinToString("，", postfix = "。")
    }

    private fun buildWeatherText(condition: String, temp: Int?): String {
        return when {
            condition.isNotBlank() && temp != null -> "当前天气${condition}，气温 ${temp}℃。"
            condition.isNotBlank() -> "当前天气${condition}。"
            temp != null -> "当前气温 ${temp}℃。"
            else -> ""
        }
    }
}
