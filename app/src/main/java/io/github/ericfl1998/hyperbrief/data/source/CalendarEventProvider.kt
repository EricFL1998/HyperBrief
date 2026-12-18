package io.github.ericfl1998.hyperbrief.data.source

import android.content.ContentUris
import android.content.Context
import android.provider.CalendarContract
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * 真实日程来源：系统日历（含小米日历写入的事件）。
 * 通过 CalendarContract 读取未来七天内最近的日程，包括展开后的循环日程。
 */
class CalendarEventProvider(private val context: Context) {

    fun readNextEvent(nowMillis: Long = System.currentTimeMillis()): MeetingCard? {
        val zone = ZoneId.systemDefault()
        val endOfDay = Instant.ofEpochMilli(nowMillis).atZone(zone)
            .toLocalDate().plusDays(6).atTime(LocalTime.MAX).atZone(zone).toInstant().toEpochMilli()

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
                while (cursor.moveToNext()) {
                    val title = cursor.valueAsString(CalendarContract.Instances.TITLE).orEmpty()
                    if (title.isBlank()) continue
                    val start = cursor.longOrZero(CalendarContract.Instances.BEGIN)
                    val end = cursor.longOrZero(CalendarContract.Instances.END)
                    if (end <= nowMillis) continue
                    return MeetingCard(
                        id = "meeting_${cursor.valueAsString(CalendarContract.Instances.EVENT_ID) ?: "0"}_$start",
                        title = title,
                        startTime = start,
                        endTime = end,
                        location = cursor.valueAsString(CalendarContract.Instances.EVENT_LOCATION).orEmpty()
                    )
                }
                null
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }
    }
}
