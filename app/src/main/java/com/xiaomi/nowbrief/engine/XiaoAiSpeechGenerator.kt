package com.xiaomi.nowbrief.engine

import com.xiaomi.nowbrief.data.model.BriefingContext
import com.xiaomi.nowbrief.data.model.TimeSlot

class XiaoAiSpeechGenerator {

    companion object {
        private val FORBIDDEN_WORDS = listOf("为您置顶", "已置顶", "置顶")

        private fun sanitize(input: String): String {
            var result = input
            for (forbidden in FORBIDDEN_WORDS) {
                result = result.replace(forbidden, "重点关注")
            }
            return result
        }
    }

    fun generateMorningSpeech(
        userName: String = "",
        sleepScore: Int = 0,
        sleepHours: Int = 0,
        sleepMinutes: Int = 0,
        temperature: Int = 0,
        tempCondition: String = "",
        firstEventTitle: String? = null,
        firstEventTime: String? = null,
        trainNo: String? = null,
        songTitle: String? = null,
        deviceNotice: String? = null,
        flightNo: String? = null,
        newsHighlight: String? = null
    ): String {
        val context = BriefingContext(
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
        return generateHolisticSpeech(context)
    }

    fun generateHolisticSpeech(context: BriefingContext): String {
        val pieces = mutableListOf<String>()

        when (context.timeSlot) {
            TimeSlot.MORNING -> {
                // 1. 晨间问候
                if (context.userName.isNotBlank()) {
                    pieces.add("早上好，${context.userName}。")
                } else {
                    pieces.add("早上好。")
                }

                // 2. 睡眠健康状况
                if (context.sleepScore > 0 || context.sleepHours > 0 || context.sleepMinutes > 0) {
                    val sleepDuration = if (context.sleepHours > 0 || context.sleepMinutes > 0) {
                        "昨晚您休息了 ${context.sleepHours} 小时 ${context.sleepMinutes} 分钟，"
                    } else {
                        "昨晚"
                    }
                    val scoreText = if (context.sleepScore > 0) "睡眠得分 ${context.sleepScore} 分，" else ""
                    pieces.add("${sleepDuration}${scoreText}精神状态很不错。")
                }

                // 3. 天气与温度
                val weatherText = buildWeatherText(context.tempCondition, context.temperature)
                if (weatherText.isNotBlank()) {
                    pieces.add(weatherText)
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

                // 7. 米家设备智能关怀
                if (!context.deviceNotice.isNullOrBlank()) {
                    pieces.add("米家生活管家提醒您：建议${context.deviceNotice}。")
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
                        pieces.add("下午的重要日程「${context.firstEventTitle}」定于 ${context.firstEventTime}。")
                    } else {
                        pieces.add("下午的重要日程有「${context.firstEventTitle}」。")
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
                pieces.add("忙碌了一天，适合放松身心。")

                // 2. 夜间天气
                val weatherText = buildWeatherText(context.tempCondition, context.temperature)
                if (weatherText.isNotBlank()) {
                    pieces.add("夜间${weatherText}")
                }

                // 3. 次日或夜间日程预告
                if (!context.firstEventTitle.isNullOrBlank()) {
                    val timeHint = if (!context.firstEventTime.isNullOrBlank()) "（${context.firstEventTime}）" else ""
                    pieces.add("明日重要日程「${context.firstEventTitle}」${timeHint}已就绪。")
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

    private fun buildWeatherText(condition: String, temp: Int): String {
        return if (condition.isNotBlank()) {
            "当前天气${condition}，气温 ${temp}℃。"
        } else if (temp != 0) {
            "当前气温 ${temp}℃。"
        } else {
            ""
        }
    }
}
