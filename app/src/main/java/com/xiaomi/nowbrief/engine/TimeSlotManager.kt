package com.xiaomi.nowbrief.engine

import com.xiaomi.nowbrief.data.model.TimeSlot
import java.util.Calendar

class TimeSlotManager {

    fun getTimeSlot(hour: Int): TimeSlot {
        return when (hour) {
            in 6..11 -> TimeSlot.MORNING
            in 12..19 -> TimeSlot.AFTERNOON
            else -> TimeSlot.NIGHT
        }
    }

    fun getTimeSlot(timestampMillis: Long): TimeSlot {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = timestampMillis
        }
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        return getTimeSlot(hour)
    }

    fun getCurrentTimeSlot(): TimeSlot {
        return getTimeSlot(System.currentTimeMillis())
    }
}
