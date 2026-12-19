package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.RainbowRingsData
import io.github.ericfl1998.hyperbrief.data.model.SleepRecord

data class HealthSnapshot(
    val sleep: SleepRecord?,
    val rings: RainbowRingsData?,
    val stress: Int? = null,
    val workout: io.github.ericfl1998.hyperbrief.data.model.WorkoutRecord? = null
)

/**
 * 小米运动健康官方小组件渲染出来的文本是「真实数据」的最终呈现，
 * 这里把 hook 抓到的文本还原成结构化模型。
 *
 * 典型文本：
 * - 三环：`7/500`、`180/8000`、`0/40`
 * - 睡眠：`7h 48m`、`89 分`、`❤️ 静息心率 58 bpm`
 */
object HealthWidgetParser {

    private val RATIO_REGEX = Regex("(\\d{1,6})\\s*/\\s*(\\d{1,7})")
    private val HOUR_MINUTE_REGEX = Regex("(\\d{1,2})\\s*[hH]\\s*(\\d{1,2})\\s*[mM]")
    private val CN_DURATION_REGEX = Regex("(\\d{1,2})\\s*小时\\s*(\\d{1,2})\\s*分")
    private val SCORE_REGEX = Regex("(\\d{1,3})\\s*分")
    private val SCORE_PREFIX_REGEX = Regex("(?:得分|评分|分数)\\s*(\\d{1,3})")
    private val HEART_RATE_REGEX = Regex("(\\d{2,3})\\s*bpm", RegexOption.IGNORE_CASE)

    fun parse(raw: String?, provider: HealthProvider = HealthProvider.XIAOMI): HealthSnapshot? {
        val tokens = raw?.split('|')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        if (tokens.isEmpty()) return null
        if (tokens.any { '=' in it }) return parseSamsungFields(tokens)
        if (provider != HealthProvider.XIAOMI) return parseProvider(tokens, provider)

        val ratios = extractRatios(tokens).take(3)

        val rings = if (ratios.size >= 3) {
            RainbowRingsData(
                calories = ratios[0].first,
                caloriesTarget = ratios[0].second,
                steps = ratios[1].first,
                stepsTarget = ratios[1].second,
                activeMinutes = ratios[2].first,
                activeMinutesTarget = ratios[2].second
            )
        } else null

        val joined = tokens.joinToString(" ")
        val compact = tokens.joinToString("")
        val durationMinutes = (
            HOUR_MINUTE_REGEX.find(joined)?.let { match ->
                (match.groupValues[1].toIntOrNull() ?: 0) * 60 + (match.groupValues[2].toIntOrNull() ?: 0)
            } ?: HOUR_MINUTE_REGEX.find(compact)?.let { match ->
                (match.groupValues[1].toIntOrNull() ?: 0) * 60 + (match.groupValues[2].toIntOrNull() ?: 0)
            } ?: CN_DURATION_REGEX.find(joined)?.let { match ->
                (match.groupValues[1].toIntOrNull() ?: 0) * 60 + (match.groupValues[2].toIntOrNull() ?: 0)
            }
            )?.takeIf { it > 0 }

        val score = tokens.firstNotNullOfOrNull { token ->
            (SCORE_REGEX.find(token) ?: SCORE_PREFIX_REGEX.find(token))
                ?.groupValues?.getOrNull(1)?.toIntOrNull()
        }
        val heartRate = tokens.firstNotNullOfOrNull { token ->
            HEART_RATE_REGEX.find(token)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }
        val stress = extractStress(joined)

        val sleep = if (durationMinutes != null || score != null || heartRate != null) {
            SleepRecord(
                score = score ?: 0,
                durationMinutes = durationMinutes ?: 0,
                restingHeartRate = heartRate ?: 0
            )
        } else null

        if (rings == null && sleep == null && stress == null) return null
        return HealthSnapshot(sleep = sleep, rings = rings, stress = stress)
    }

    private fun parseSamsungFields(tokens: List<String>): HealthSnapshot? {
        val values = tokens.mapNotNull { token ->
            val parts = token.split('=', limit = 2)
            if (parts.size == 2) parts[0] to parts[1] else null
        }.toMap()
        fun number(vararg keys: String): Int? = keys.firstNotNullOfOrNull { key ->
            values[key]?.replace(",", "")?.replace("，", "")?.let { Regex("\\d+").find(it)?.value?.toIntOrNull() }
        }
        val steps = number("da_widget_steps", "da_widget_steps_medium", "step_count", "steps_b6_cover_widget_steps_count", "da_cover_widget_steps")
        val calories = number("da_widget_calorie", "da_widget_calorie_medium", "da_cover_widget_calorie")
        val active = number("da_widget_active_time", "da_widget_active_time_medium")
        val rings = if (steps != null || calories != null || active != null) {
            RainbowRingsData(
                steps = steps ?: -1,
                stepsTarget = number("da_widget_steps_target", "steps_target_text") ?: 0,
                calories = calories ?: -1,
                caloriesTarget = number("da_widget_calorie_target", "da_cover_widget_calorie_target") ?: 0,
                activeMinutes = active ?: -1,
                activeMinutesTarget = number("da_widget_active_time_target") ?: 0,
                standHoursTarget = 0
            )
        } else null
        val hour = number("sleep_widget_hour_value")
        val minute = number("sleep_widget_min_value")
        val duration = if (hour != null || minute != null) (hour ?: 0) * 60 + (minute ?: 0) else {
            values["sleep_widget_sleep_time"]?.let(::durationMinutes)
                ?: values["sleep_widget_duration_text"]?.let(::durationMinutes)
        }
        val score = number("sleep_widget_score")?.takeIf { it in 1..100 }
        val deep = number("sleep_widget_deep_minutes") ?: 0
        val light = number("sleep_widget_light_minutes") ?: 0
        val rem = number("sleep_widget_rem_minutes") ?: 0
        val awake = number("sleep_widget_awake_minutes") ?: 0
        val sleep = if ((duration ?: 0) > 0 || score != null || deep + light + rem > 0) SleepRecord(
            score = score ?: 0, durationMinutes = duration ?: 0, deepSleepMinutes = deep,
            lightSleepMinutes = light, remSleepMinutes = rem, awakeMinutes = awake
        ) else null
        val stress = number("stress", "stress_level", "stressLevel", "stress_widget_level", "da_widget_stress", "mental_stress", "mentalStress")
            ?.takeIf { it in 0..100 } ?: extractStress(tokens.joinToString(" "))
        return if (rings != null || sleep != null || stress != null) HealthSnapshot(sleep, rings, stress) else null
    }

    private val NUMBER = "(\\d[\\d,，]*)"
    private val STEP_LABEL = "(?:步数|计步|steps?)"
    private val CALORIE_LABEL = "(?:活动热量|活动卡路里|消耗热量|卡路里|热量|calories|kcal)"
    private val ACTIVE_LABEL = "(?:活动时间|活动时长|运动时长|运动时间|active time|activity time)"

    private fun parseProvider(tokens: List<String>, provider: HealthProvider): HealthSnapshot? {
        val text = tokens.joinToString(" ")
        var steps = metric(text, STEP_LABEL, "步|steps?")
        var calories = metric(text, CALORIE_LABEL, "千卡|大卡|kcal")
        var activity = metric(text, ACTIVE_LABEL, null)

        if (provider == HealthProvider.SAMSUNG && steps == null && calories == null && activity == null) {
            val ratios = extractRatios(tokens.map { it.replace(",", "").replace("，", "") })
            if (ratios.size == 3) {
                steps = ratios[0]
                activity = ratios[1]
                calories = ratios[2]
            }
        }
        val rings = if (steps != null || calories != null || activity != null) {
            RainbowRingsData(
                steps = steps?.first ?: -1,
                stepsTarget = steps?.second ?: 0,
                calories = calories?.first ?: -1,
                caloriesTarget = calories?.second ?: 0,
                activeMinutes = activity?.first ?: -1,
                activeMinutesTarget = activity?.second ?: 0,
                standHoursTarget = 0
            )
        } else null

        val score = Regex("(?:睡眠(?:评分|得分|分数)|sleep score)\\s*[:：]?\\s*(\\d{1,3})", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it in 0..100 }
        val duration = labeledDuration(text, "睡眠时长|睡眠时间|总睡眠|sleep duration|total sleep")
            ?: if (rings == null && Regex("睡眠|sleep", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
                durationMinutes(text)
            } else null
        val deep = labeledDuration(text, "深睡(?:眠)?|deep sleep")
        val light = labeledDuration(text, "浅睡(?:眠)?|light sleep")
        val rem = labeledDuration(text, "REM(?:睡眠)?|快速眼动(?:睡眠)?")
        val heartRate = Regex("(?:静息心率|resting heart rate)\\s*[:：]?\\s*(\\d{2,3})", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1)?.toIntOrNull()
        val sleep = if (score != null || duration != null || deep != null || light != null || rem != null || heartRate != null) {
            SleepRecord(
                score = score ?: 0,
                durationMinutes = duration ?: 0,
                deepSleepMinutes = deep ?: 0,
                lightSleepMinutes = light ?: 0,
                remSleepMinutes = rem ?: 0,
                restingHeartRate = heartRate ?: 0
            )
        } else null
        val stress = extractStress(text)
        return if (rings != null || sleep != null || stress != null) HealthSnapshot(sleep, rings, stress) else null
    }

    private val STRESS_REGEX = Regex(
        "(?:压力(?:指数|值|等级|分数)?|stress_widget_level|stress_level|stress_score|stress_index|stressLevel|stress)\\s*[:：=]?\\s*(\\d{1,3})",
        RegexOption.IGNORE_CASE
    )

    internal fun extractStress(text: String?): Int? {
        if (text.isNullOrBlank()) return null
        return STRESS_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }
    }

    private fun metric(text: String, label: String, unit: String?): Pair<Int, Int>? {
        val valuePattern = "$NUMBER(?:\\s*/\\s*$NUMBER)?"
        val labeled = Regex("$label\\s*[:：]?\\s*$valuePattern", RegexOption.IGNORE_CASE).find(text)
        val match = labeled ?: unit?.let {
            Regex("$valuePattern\\s*(?:$it)(?![a-zA-Z])", RegexOption.IGNORE_CASE).find(text)
        } ?: return null
        val current = match.groupValues[1].replace(",", "").replace("，", "").toIntOrNull() ?: return null
        val target = match.groupValues[2].replace(",", "").replace("，", "").toIntOrNull() ?: 0
        return current to target
    }

    private fun labeledDuration(text: String, label: String): Int? {
        val value = Regex("(?:$label)\\s*[:：]?\\s*(\\d{1,3}(?:\\s*(?:小时|h)\\s*\\d{1,2}\\s*(?:分钟|分|m))?)(?:\\s*(?:分钟|分|m))?", RegexOption.IGNORE_CASE)
            .find(text)?.groupValues?.get(1) ?: return null
        return durationMinutes(value) ?: value.toIntOrNull()
    }

    private fun durationMinutes(text: String): Int? {
        val match = Regex("(\\d{1,2})\\s*(?:小时|h)\\s*(\\d{1,2})\\s*(?:分钟|分|m)", RegexOption.IGNORE_CASE).find(text)
            ?: return null
        return match.groupValues[1].toInt() * 60 + match.groupValues[2].toInt()
    }

    /**
     * 官方小组件里常见两种形态：
     * - 单个 TextView：`7/500`
     * - 两个 TextView：`7` + `/500`
     */
    internal fun extractRatios(tokens: List<String>): List<Pair<Int, Int>> {
        val joinedRatios = RATIO_REGEX.findAll(tokens.joinToString(" "))
            .mapNotNull { match ->
                val current = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
                val target = match.groupValues[2].toIntOrNull() ?: return@mapNotNull null
                current to target
            }
            .toList()
        if (joinedRatios.isNotEmpty()) return joinedRatios

        val pairs = mutableListOf<Pair<Int, Int>>()
        var pendingCurrent: Int? = null
        for (token in tokens) {
            val trimmed = token.trim()
            when {
                trimmed.matches(Regex("\\d{1,6}")) -> pendingCurrent = trimmed.toIntOrNull()
                trimmed.matches(Regex("/\\s*\\d{1,7}")) -> {
                    val target = trimmed.drop(1).trim().toIntOrNull()
                    val current = pendingCurrent
                    if (target != null && current != null) {
                        pairs.add(current to target)
                        pendingCurrent = null
                    }
                }
                else -> pendingCurrent = null
            }
        }
        return pairs
    }
}
