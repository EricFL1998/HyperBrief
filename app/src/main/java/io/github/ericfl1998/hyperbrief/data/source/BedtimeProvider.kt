package io.github.ericfl1998.hyperbrief.data.source

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 用最近一次睡眠的醒来时间，推导晨间简报的建议推送时间。
 * 用户手动改过时间时不使用该建议（以用户设置为准）。
 */
class BedtimeProvider(
    private val healthDbHelper: HealthDbHelper = HealthDbHelper()
) {

    fun suggestedMorningTime(nowMillis: Long, fallback: String): String {
        val wakeMillis = healthDbHelper.readLatestWakeTime() ?: return fallback
        return suggestMorning(wakeMillis, nowMillis, fallback)
    }

    companion object {
        private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")
        private const val DELAY_AFTER_WAKE_MINUTES = 15L

        fun suggestMorning(
            wakeMillis: Long,
            nowMillis: Long,
            fallback: String,
            zoneId: ZoneId = ZoneId.systemDefault()
        ): String {
            if (wakeMillis <= 0L) return fallback
            val wake = Instant.ofEpochMilli(wakeMillis).atZone(zoneId)
            val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)

            // 只接受「今天醒来」且醒在凌晨 3 点到中午 12 点之间
            if (wake.toLocalDate() != now.toLocalDate()) return fallback
            if (wake.hour !in 3..11) return fallback

            val suggested = wake.plusMinutes(DELAY_AFTER_WAKE_MINUTES)
            if (suggested.toLocalDate() != now.toLocalDate()) return fallback
            return suggested.toLocalTime().format(TIME_FORMATTER)
        }
    }
}
