package io.github.ericfl1998.hyperbrief.data.source

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 智能助理 `travel_table_crgt.depTime` 是 TEXT 列，历史版本出现过三种写法：
 * epoch 毫秒 / epoch 秒 / 本地时间字符串。这里统一解析成本地时区的时间戳。
 */
internal object TravelTimeParser {

    private val DATE_TIME_FORMATTERS = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"),
        DateTimeFormatter.ofPattern("yyyy/M/d HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy/M/d HH:mm"),
        DateTimeFormatter.ofPattern("yyyyMMddHHmm"),
        DateTimeFormatter.ofPattern("MM-dd HH:mm")
    )

    private val TIME_ONLY_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")

    fun parse(raw: String?, nowMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): Long? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null

        if (text.all { it.isDigit() }) {
            val value = text.toLongOrNull() ?: return null
            return when (text.length) {
                13 -> value
                10 -> value * 1000L
                12 -> try {
                    // yyyyMMddHHmm
                    LocalDateTime.parse(text, DateTimeFormatter.ofPattern("yyyyMMddHHmm"))
                        .atZone(zoneId).toInstant().toEpochMilli()
                } catch (_: Throwable) {
                    null
                }
                else -> null
            }
        }

        val normalized = text.replace('T', ' ')
        for (formatter in DATE_TIME_FORMATTERS) {
            try {
                val parsed = if (formatter === DATE_TIME_FORMATTERS.last()) {
                    // MM-dd HH:mm 缺年份，按当前年份补齐
                    val monthDay = java.time.MonthDay.parse(
                        normalized.substringBefore(' '),
                        DateTimeFormatter.ofPattern("MM-dd")
                    )
                    val time = LocalTime.parse(normalized.substringAfter(' '), TIME_ONLY_FORMATTER)
                    LocalDateTime.of(LocalDate.now(zoneId).withMonth(monthDay.monthValue).withDayOfMonth(monthDay.dayOfMonth), time)
                } else {
                    LocalDateTime.parse(normalized, formatter)
                }
                return parsed.atZone(zoneId).toInstant().toEpochMilli()
            } catch (_: Throwable) {
                // try next formatter
            }
        }

        // 只有时间（如 "08:35"）：按今天的该时刻解释
        try {
            val time = LocalTime.parse(normalized, TIME_ONLY_FORMATTER)
            return Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
                .atTime(time).atZone(zoneId).toInstant().toEpochMilli()
        } catch (_: Throwable) {
            return null
        }
    }
}
