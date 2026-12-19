package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.ExpressCard
import io.github.ericfl1998.hyperbrief.data.model.FlightCard
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.data.model.TrainCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import io.github.ericfl1998.hyperbrief.data.model.WorkoutRecord
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

internal fun CommuteCard.isWorkCommute(workdayMorning: Boolean = false): Boolean {
    val route = data.routeName
    val text = "$route $purpose ${data.suggestion}"
    val explicitlyHome = route.contains("→ 家") || route.contains("→家") ||
        route.contains("回家") || route.contains("到家") || text.contains("公司 → 家")
    val explicitlyWork = listOf("公司", "单位", "上班", "工位", "写字楼", "office")
        .any { text.contains(it, ignoreCase = true) }
    return !explicitlyHome && (explicitlyWork || workdayMorning)
}

/**
 * 传给 LLM 的当前场景信号，用于动态调整卡片排序。
 * 仅基于可观察数据推断（时间、日程、通勤、快递、天气、通知收件箱），不编造定位结果。
 */
internal data class BriefingSituation(
    val leavingSoon: Boolean = false,
    val leaveBy: Long = 0L,
    val leaveWithinMinutes: Int? = null,
    val leaveReason: String = "",
    val atHome: Boolean = false,
    val homeReason: String = "",
    val pendingParcels: Int = 0,
    val arrivedParcels: Int = 0,
    val parcelCouriers: List<String> = emptyList(),
    val parcelStatusSummary: String = "",
    val weatherBad: Boolean = false,
    val weatherSummary: String = "",
    val morningWakeup: Boolean = false,
    val workday: Boolean = false,
    val hasWorkCommute: Boolean = false,
    val workCommuteRoute: String = "",
    val stressLevel: Int? = null,
    val latestWorkout: WorkoutRecord? = null,
    val combinationSignals: List<String> = emptyList()
) {
    val stressHigh: Boolean get() = StressRecommendation.isHigh(stressLevel)

    val cacheKey: String
        get() = listOf(
            leavingSoon, leaveBy / 60_000L, atHome, pendingParcels, arrivedParcels,
            parcelStatusSummary.hashCode(), weatherBad, morningWakeup, workday, hasWorkCommute,
            stressLevel ?: -1, stressHigh,
            latestWorkout?.endTime ?: 0L, latestWorkout?.displayName?.hashCode() ?: 0,
            combinationSignals.hashCode()
        ).joinToString(":")

    fun promptText(now: Long): String = buildString {
        appendLine("场景信号（事实）：")
        if (morningWakeup) {
            if (workday) {
                if (hasWorkCommute) {
                    appendLine("- 早起/晨间：工作日，候选中有去公司/单位的通勤卡（${workCommuteRoute.ifBlank { "家 → 单位" }}）。")
                } else {
                    appendLine("- 早起/晨间：工作日，但候选里没有明确的去单位通勤卡；不要编造。")
                }
            } else {
                appendLine("- 周末晨间：今天不是工作日，无需强行突出上班通勤卡。")
            }
        }
        if (leavingSoon) {
            val within = leaveWithinMinutes?.let { "，约 $it 分钟后" }.orEmpty()
            appendLine("- 即将出门：是，预计 ${formatClock(leaveBy)} 出发$within（$leaveReason）。")
        } else {
            appendLine("- 即将出门：否，接下来 2 小时内没有明确的出发安排。")
        }
        if (atHome) {
            appendLine("- 居家状态：可能已到家（$homeReason）。")
        } else {
            appendLine("- 居家状态：白天在外或无法判断居家。")
        }
        if (pendingParcels > 0) {
            appendLine("- 未取快递：$pendingParcels 个，其中已明确到达驿站/快递柜待取 $arrivedParcels 个。明细：${parcelStatusSummary.ifBlank { parcelCouriers.joinToString("、") }}。")
            appendLine("  快递状态口径：只有状态原文明确包含“待取/取件/驿站/快递柜/丰巢/已到/到达”时才算已到达；其余一律按“在路上/运输中”理解，绝不能对用户说到到了、待取或去驿站取件。")
        } else {
            appendLine("- 未取快递：无。")
        }
        appendLine("- 天气情况：${weatherSummary.ifBlank { "无天气数据" }}${if (weatherBad) "（有雨雪/降温/预警等风险）" else ""}。")
        latestWorkout?.takeIf { it.hasData }?.let { workout ->
            appendLine("- 最近运动（仅作分析背景：用于调整音乐/新闻取向等，不生成运动卡片，也不要在摘要或播报中直接展示运动数据）：${formatWorkoutFact(workout, now)}")
        }
        StressRecommendation.promptLine(stressLevel)?.let { appendLine(it) }
        if (combinationSignals.isNotEmpty()) {
            appendLine("- 组合信号（请综合多件事一起判断，不要孤立看单卡）：")
            combinationSignals.forEach { appendLine("  · $it") }
        }
    }.trim()

    companion object {
        private const val UPCOMING_WINDOW_MS = BriefingDecisionPolicy.LEAVING_SOON_MINUTES * 60_000L
        private const val HOME_SUGGESTION_WINDOW_MS = 3 * 60 * 60_000L

        fun from(
            cards: List<BriefingCard>,
            now: Long,
            suggestions: List<SuggestionEntry> = emptyList(),
            stressLevel: Int? = null,
            latestWorkout: WorkoutRecord? = null
        ): BriefingSituation {
            val departures = mutableListOf<Triple<Long, String, String>>()
            cards.filterIsInstance<CommuteCard>().forEach { card ->
                if (card.targetId.isNotBlank() && card.targetTime > now && card.targetTime - now <= UPCOMING_WINDOW_MS) {
                    val leaveBy = when {
                        card.leaveByTime in now..(now + UPCOMING_WINDOW_MS) -> card.leaveByTime
                        card.leaveByTime in 1L..now -> now
                        else -> card.targetTime
                    }
                    departures.add(Triple(leaveBy, card.purpose.ifBlank { card.data.routeName }, JourneyClassifier.of(card)?.label ?: "通勤"))
                }
            }
            cards.forEach { card ->
                when (card) {
                    is TrainCard -> if (card.depTime > now && card.depTime - now <= UPCOMING_WINDOW_MS) {
                        val leaveBy = if (card.leaveByTime in now..(now + UPCOMING_WINDOW_MS)) card.leaveByTime
                        else if (card.leaveByTime in 1L..now) now else card.depTime
                        departures.add(Triple(leaveBy, "火车 ${card.trainNo}", "火车"))
                    }
                    is FlightCard -> if (card.depTime > now && card.depTime - now <= UPCOMING_WINDOW_MS) {
                        val leaveBy = if (card.leaveByTime in now..(now + UPCOMING_WINDOW_MS)) card.leaveByTime
                        else if (card.leaveByTime in 1L..now) now else card.depTime
                        departures.add(Triple(leaveBy, "航班 ${card.flightNo}", "航班"))
                    }
                    is MeetingCard -> if ((card.location.isNotBlank() || card.leaveByTime > 0L) &&
                        card.startTime > now && card.startTime - now <= UPCOMING_WINDOW_MS) {
                        val leaveBy = if (card.leaveByTime in now..(now + UPCOMING_WINDOW_MS)) card.leaveByTime
                        else if (card.leaveByTime in 1L..now) now else card.startTime
                        departures.add(Triple(leaveBy, "日程「${card.title.take(20)}」", JourneyClassifier.of(card)?.label ?: "日程"))
                    }
                    else -> Unit
                }
            }
            val next = departures.minByOrNull { it.first }

            val local = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
            val weekend = local.dayOfWeek == DayOfWeek.SATURDAY || local.dayOfWeek == DayOfWeek.SUNDAY
            val workday = !weekend
            val morningWakeup = local.hour in BriefingDecisionPolicy.MORNING_FIRST_HOUR..BriefingDecisionPolicy.MORNING_LAST_HOUR
            val evening = local.hour >= BriefingDecisionPolicy.EVENING_HOUR || local.hour < BriefingDecisionPolicy.MORNING_FIRST_HOUR
            val goHomeRecent = suggestions.any { entry ->
                if (now - entry.timestamp !in 0..HOME_SUGGESTION_WINDOW_MS) return@any false
                val route = CommuteSuggestionParser.parse(entry.title, entry.body)?.routeName.orEmpty()
                val text = "${entry.title} ${entry.body}"
                route.contains("→ 家") || route.contains("到家") || route.contains("回家") ||
                    text.contains("回家") || text.contains("到家")
            }
            val atHome = goHomeRecent || evening || weekend
            val homeReason = when {
                goHomeRecent -> "最近有返程/到家提示"
                evening -> "晚间居家时段"
                weekend -> "周末居家时段"
                else -> ""
            }

            val workCommuteCard = cards.filterIsInstance<CommuteCard>().firstOrNull {
                it.isWorkCommute(workdayMorning = morningWakeup && workday)
            }

            val parcels = cards.filterIsInstance<ExpressCard>().flatMap { it.parcels }.filter { it.isPendingPickup }
            val couriers = parcels.map { it.courier.removeSuffix("快递").ifBlank { "快递" } }.distinct().take(3)
            val arrived = parcels.count { it.isArrivedForPickup }
            val parcelStatusSummary = parcels.take(2).joinToString("；") { parcel ->
                val label = if (parcel.isArrivedForPickup) "已到可取" else "在路上/运输中"
                val courier = parcel.courier.ifBlank { "包裹" }
                val status = parcel.status
                    .replace("，点击查看>>", "").replace("点击查看>>", "").trim().take(24)
                "$courier：$label${if (status.isNotBlank()) "（原文：$status）" else ""}"
            }

            val weather = cards.filterIsInstance<WeatherCard>().firstOrNull()?.data
            val badKeywords = listOf("雨", "雪", "雷", "大风", "暴", "沙", "尘", "霾", "雾", "冰雹")
            val weatherBad = weather != null && (
                weather.alert.isNotBlank() ||
                    badKeywords.any { weather.condition.contains(it) } ||
                    (weather.tempMin != null && weather.tempMin <= 5) ||
                    (weather.tempMax != null && weather.tempMax >= 33)
                )
            val weatherSummary = listOfNotNull(
                weather?.city?.takeIf { it.isNotBlank() },
                weather?.condition?.takeIf { it.isNotBlank() },
                weather?.temp?.let { "$it℃" },
                weather?.let { if (it.tempMin != null && it.tempMax != null) "${it.tempMin}到${it.tempMax}℃" else null },
                weather?.alert?.takeIf { it.isNotBlank() }?.let { "预警：${it.take(40)}" }
            ).joinToString("，")

            val base = BriefingSituation(
                leavingSoon = next != null,
                leaveBy = next?.first ?: 0L,
                leaveWithinMinutes = next?.let { ((it.first - now) / 60_000L).toInt().coerceAtLeast(0) },
                leaveReason = next?.second ?: "",
                atHome = atHome,
                homeReason = homeReason,
                pendingParcels = parcels.size,
                arrivedParcels = arrived,
                parcelCouriers = couriers,
                parcelStatusSummary = parcelStatusSummary,
                weatherBad = weatherBad,
                weatherSummary = weatherSummary,
                morningWakeup = morningWakeup,
                workday = workday,
                hasWorkCommute = workCommuteCard != null,
                workCommuteRoute = workCommuteCard?.let { it.purpose.ifBlank { it.data.routeName } }.orEmpty(),
                stressLevel = stressLevel,
                latestWorkout = latestWorkout
            )
            return base.copy(
                combinationSignals = BriefingCombinationAdvisor.build(cards, base, now)
            )
        }

        private fun formatWorkoutFact(workout: WorkoutRecord, now: Long): String {
            val zone = ZoneId.systemDefault()
            val start = Instant.ofEpochMilli(workout.startTime).atZone(zone)
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val day = when (ChronoUnit.DAYS.between(start.toLocalDate(), today)) {
                0L -> "今天"
                1L -> "昨天"
                else -> "${start.monthValue}月${start.dayOfMonth}日"
            }
            val clock = start.format(DateTimeFormatter.ofPattern("HH:mm"))
            val details = buildList {
                workout.calories?.takeIf { it > 0 }?.let { add("消耗 $it 千卡") }
                workout.distanceMeters?.takeIf { it >= 0 }?.let { meters ->
                    if (meters >= 1000) add("距离 ${"%.2f".format(meters / 1000.0)} 公里") else add("距离 $meters 米")
                }
                workout.steps?.takeIf { it > 0 }?.let { add("$it 步") }
                workout.avgHeartRate?.takeIf { it > 0 }?.let { add("平均心率 $it bpm") }
            }.joinToString("，")
            val elapsedMinutes = ((now - workout.endTime) / 60_000L).coerceAtLeast(0L)
            val elapsed = when {
                elapsedMinutes < 60 -> "$elapsedMinutes 分钟前结束"
                elapsedMinutes < 24 * 60 -> "${elapsedMinutes / 60} 小时前结束"
                else -> "${elapsedMinutes / (24 * 60)} 天前"
            }
            val detailPart = if (details.isNotBlank()) "，$details" else ""
            return "$day $clock ${workout.displayName.ifBlank { "运动" }}，${workout.durationMinutes} 分钟$detailPart（$elapsed）。"
        }
    }
}
