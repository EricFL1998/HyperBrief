package io.github.ericfl1998.hyperbrief.data.source

/**
 * 把 OPPO / vivo 健康进程内查询到的 Cursor 行转换为统一的健康字段。
 * 统一字段由 HealthWidgetParser 解析并写入 HookDataCache。
 */
internal object HealthCursorFields {
    fun fromVivoDaily(values: Map<String, String>): List<String> {
        val map = normalizeKeys(values)
        val fields = mutableListOf<String>()
        number(map, "step", "steps", "today_step", "todaystep")?.takeIf { it >= 0 }?.let { fields += "da_widget_steps=$it" }
        number(map, "steptarget", "step_target", "targetstep", "target_step")?.takeIf { it > 0 }?.let { fields += "da_widget_steps_target=$it" }
        number(map, "calorie", "calories", "today_calorie")?.takeIf { it > 0 }?.let { fields += "da_widget_calorie=$it" }
        number(map, "calorietarget", "calorie_target", "targetcalorie")?.takeIf { it > 0 }?.let { fields += "da_widget_calorie_target=$it" }
        number(map, "medhigh", "active_time", "activity_time")?.takeIf { it >= 0 }?.let { fields += "da_widget_active_time=$it" }
        number(map, "medhightarget", "active_time_target")?.takeIf { it > 0 }?.let { fields += "da_widget_active_time_target=$it" }
        number(map, "stress", "stress_value", "mental_stress", "pressure", "pressure_value")
            ?.takeIf { it in 0..100 }?.let { fields += "stress_widget_level=$it" }
        return fields
    }

    fun fromVivoSleep(values: Map<String, String>): List<String> {
        val map = normalizeKeys(values)
        val total = normalizeMinutes(number(map, "total_duration", "totalduration", "sleep_duration", "duration") ?: 0)
        if (total <= 0) return emptyList()
        val fields = mutableListOf(
            "sleep_widget_hour_value=${total / 60}",
            "sleep_widget_min_value=${total % 60}",
        )
        val deep = normalizeMinutes(number(map, "deep_sleep_duration", "deep_sleep_time", "deepsleepduration", "deep") ?: 0)
        val light = normalizeMinutes(number(map, "light_sleep_duration", "light_sleep_time", "lightsleepduration", "light") ?: 0)
        val rem = normalizeMinutes(number(map, "rem_sleep_duration", "rem_sleep_time", "remsleepduration", "rem") ?: 0)
        val awake = normalizeMinutes(number(map, "awake_sleep_duration", "awake_time", "awake") ?: 0)
        if (deep + light + rem > 0 && deep + light + rem <= total + 10) {
            fields += listOf(
                "sleep_widget_deep_minutes=$deep",
                "sleep_widget_light_minutes=$light",
                "sleep_widget_rem_minutes=$rem",
                "sleep_widget_awake_minutes=$awake",
            )
        }
        number(map, "score", "sleep_score", "sleepscore")?.takeIf { it in 1..100 }?.let { fields += "sleep_widget_score=$it" }
        return fields
    }

    fun fromOppoActivity(values: Map<String, String>): List<String> {
        val map = normalizeKeys(values)
        val fields = mutableListOf<String>()
        number(map, "step", "steps", "step_count", "stepcount", "total_steps", "totalsteps")?.takeIf { it >= 0 }
            ?.let { fields += "da_widget_steps=$it" }
        number(map, "step_goal", "stepgoal", "step_target", "steptarget", "current_day_steps_goal")?.takeIf { it > 0 }
            ?.let { fields += "da_widget_steps_target=$it" }
        number(map, "calorie", "calories", "total_calories", "totalcalories")?.takeIf { it > 0 }
            ?.let { fields += "da_widget_calorie=$it" }
        number(map, "calorie_goal", "caloriegoal", "current_day_calories_goal")?.takeIf { it > 0 }
            ?.let { fields += "da_widget_calorie_target=$it" }
        number(map, "active_time", "active_minutes", "total_duration")?.takeIf { it >= 0 }
            ?.let { fields += "da_widget_active_time=$it" }
        number(map, "stress", "stress_value", "mental_stress", "pressure", "pressure_value")
            ?.takeIf { it in 0..100 }?.let { fields += "stress_widget_level=$it" }
        return fields
    }

    fun fromOppoSleep(values: Map<String, String>): List<String> {
        val map = normalizeKeys(values)
        val total = normalizeMinutes(
            number(map, "total_sleep_time", "totalsleeptime", "total_sleep", "total_sleep_duration", "sleep_time", "sleep_time_minutes") ?: 0
        )
        if (total <= 0) return emptyList()
        val fields = mutableListOf(
            "sleep_widget_hour_value=${total / 60}",
            "sleep_widget_min_value=${total % 60}",
        )
        val deep = normalizeMinutes(number(map, "total_deep_sleep_time", "totaldeepsleeptime", "deep_sleep_time") ?: 0)
        val light = normalizeMinutes(number(map, "total_lightly_sleep_time", "totallightlysleeptime", "light_sleep_time") ?: 0)
        val rem = normalizeMinutes(number(map, "total_rem_time", "totalremtime", "rem_time") ?: 0)
        val awake = normalizeMinutes(number(map, "total_wake_up_time", "totalwakeuptime", "wake_time") ?: 0)
        if (deep + light + rem > 0 && deep + light + rem <= total + 10) {
            fields += listOf(
                "sleep_widget_deep_minutes=$deep",
                "sleep_widget_light_minutes=$light",
                "sleep_widget_rem_minutes=$rem",
                "sleep_widget_awake_minutes=$awake",
            )
        }
        number(map, "sleep_score", "sleepscore", "score", "checked_sleep_score")?.takeIf { it in 1..100 }
            ?.let { fields += "sleep_widget_score=$it" }
        return fields
    }

    private fun normalizeKeys(values: Map<String, String>): Map<String, String> =
        values.entries.associate { (key, value) -> key.trim().lowercase() to value.trim() }

    private fun number(map: Map<String, String>, vararg keys: String): Int? = keys.firstNotNullOfOrNull { key ->
        map[key]?.replace(",", "")?.let { raw -> Regex("-?\\d+(?:\\.\\d+)?").find(raw)?.value?.toDoubleOrNull()?.toInt() }
    }

    private fun normalizeMinutes(value: Int): Int {
        if (value <= 0) return 0
        return when {
            value >= 3_600_000 -> value / 60_000
            value >= 3_600 -> value / 60
            value <= 1_440 -> value
            else -> value / 60
        }
    }
}
