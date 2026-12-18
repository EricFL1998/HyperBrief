package io.github.ericfl1998.hyperbrief.engine

import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import java.time.Instant
import java.time.ZoneId

class TimeSlotManager {

    fun getTimeSlot(hour: Int): TimeSlot {
        require(hour in 0..23) { "Hour must be in 0..23, got: $hour" }
        return when (hour) {
            in 6..11 -> TimeSlot.MORNING
            in 12..19 -> TimeSlot.AFTERNOON
            else -> TimeSlot.NIGHT
        }
    }

    fun getTimeSlot(timestampMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): TimeSlot {
        val zonedDateTime = Instant.ofEpochMilli(timestampMillis).atZone(zoneId)
        return getTimeSlot(zonedDateTime.hour)
    }

    fun getCurrentTimeSlot(): TimeSlot {
        return getTimeSlot(System.currentTimeMillis())
    }
}

object GreetingClock {
    fun greeting(hour: Int): String = when (hour) {
        in 5..10 -> "早上好"
        11, 12 -> "中午好"
        in 13..17 -> "下午好"
        in 18..22 -> "晚上好"
        else -> "夜深了"
    }

    fun normalizeGreeting(speech: String, hour: Int): String {
        val text = speech.trim()
        if (text.isBlank()) return text
        val expected = greeting(hour)
        val prefixes = listOf("早上好", "中午好", "下午好", "晚上好", "夜深了")
        val matched = prefixes.firstOrNull { text.startsWith(it) } ?: return text
        return if (matched == expected) text else expected + text.removePrefix(matched)
    }

    fun subtitle(hour: Int): String = when (hour) {
        in 5..10 -> "看看今天有什么值得关注"
        in 11..17 -> "今天的重要事项都在这里"
        in 18..22 -> "看看今晚有什么值得关注"
        else -> "回顾今天，准备明天"
    }
}
