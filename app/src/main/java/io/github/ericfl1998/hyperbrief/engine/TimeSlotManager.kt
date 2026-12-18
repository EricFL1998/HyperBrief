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
