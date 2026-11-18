package com.xiaomi.nowbrief.data.source

import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract
import com.xiaomi.nowbrief.data.model.MeetingCard
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * 真实日程来源：系统日历（含小米日历写入的事件）。
 * 没有 READ_CALENDAR 权限或当天没有日程时返回 null —— 播报里不再出现虚构的「09:30 产品架构研讨会」。
 */
class CalendarEventProvider(private val context: Context) {

    fun readNextEvent(nowMillis: Long = System.currentTimeMillis()): MeetingCard? {
        val zone = ZoneId.systemDefault()
        val endOfDay = Instant.ofEpochMilli(nowMillis).atZone(zone)
            .toLocalDate().atTime(LocalTime.MAX).atZone(zone).toInstant().toEpochMilli()

        return try {
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, nowMillis)
            ContentUris.appendId(builder, endOfDay)

            context.contentResolver.query(
                builder.build(),
                arrayOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.EVENT_LOCATION
                ),
                null,
                null,
                CalendarContract.Instances.BEGIN + " ASC"
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val title = cursor.valueAsString(CalendarContract.Instances.TITLE).orEmpty()
                if (title.isBlank()) return null
                MeetingCard(
                    id = "meeting_${cursor.valueAsString(CalendarContract.Instances.EVENT_ID) ?: "0"}",
                    title = title,
                    startTime = cursor.longOrZero(CalendarContract.Instances.BEGIN),
                    endTime = cursor.longOrZero(CalendarContract.Instances.END),
                    location = cursor.valueAsString(CalendarContract.Instances.EVENT_LOCATION).orEmpty()
                )
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }
    }
}
