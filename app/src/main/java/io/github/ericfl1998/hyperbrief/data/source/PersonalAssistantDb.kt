package io.github.ericfl1998.hyperbrief.data.source

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import io.github.ericfl1998.hyperbrief.data.model.TravelTicketData
import java.io.File

/**
 * 智能助理 `travel_table_crgt` 的真实列（从 25.41.85 版本 DDL 反查得到）：
 * `trainNo / travelType / depStation / arrStation / depTime(TEXT) / arrTime / waitingRoom / platform / gate / seatNumber`
 * travelType: 1 = 火车/高铁，2 = 航班。
 */
internal data class TravelRow(
    val trainNo: String?,
    val travelType: Int,
    val depStation: String?,
    val arrStation: String?,
    val depTimeRaw: String?,
    val arrTimeRaw: String?,
    val waitingRoom: String?,
    val platform: String?,
    val gate: String?,
    val seat: String?
)

internal object TravelRowMapper {

    fun toTicket(row: TravelRow, nowMillis: Long): TravelTicketData? {
        val depTime = TravelTimeParser.parse(row.depTimeRaw, nowMillis) ?: return null
        val isFlight = row.travelType == 2
        return TravelTicketData(
            ticketType = if (isFlight) "FLIGHT" else "TRAIN",
            code = row.trainNo.orEmpty(),
            depTime = depTime,
            gate = row.gate.orEmpty(),
            fromStation = row.depStation.orEmpty(),
            toStation = row.arrStation.orEmpty(),
            waitingRoom = row.waitingRoom.orEmpty(),
            platform = row.platform.orEmpty(),
            seat = row.seat.orEmpty()
        )
    }

    /**
     * 只保留「尚未出发」或「两小时内刚出发」的行程，按出发时间升序取第一条。
     */
    fun selectActive(rows: List<TravelRow>, nowMillis: Long): TravelTicketData? {
        val candidates = rows.mapNotNull { row -> toTicket(row, nowMillis) }
            .filter { it.code.isNotBlank() }
            .filter { it.depTime >= nowMillis - 2 * 60 * 60 * 1000L }

        // 优先取即将出发的最近一班；没有未来行程时，取两小时内刚出发的那一班
        return candidates.filter { it.depTime >= nowMillis }.minByOrNull { it.depTime }
            ?: candidates.maxByOrNull { it.depTime }
    }
}

class PersonalAssistantDb(
    val dbPath: String = "/data/data/com.miui.personalassistant/databases/pa_travel.db"
) {

    fun readActiveTravel(nowMillis: Long = System.currentTimeMillis()): TravelTicketData? {
        val rows = queryTravelRows() ?: return null
        return TravelRowMapper.selectActive(rows, nowMillis)
    }

    internal fun queryTravelRows(): List<TravelRow>? {
        val file = File(dbPath)
        if (!file.exists()) return null

        var db: SQLiteDatabase? = null
        return try {
            db = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY)
            val cursor = db.rawQuery(
                "SELECT trainNo, travelType, depStation, arrStation, depTime, arrTime, waitingRoom, platform, gate, seatNumber " +
                    "FROM travel_table_crgt ORDER BY depTime ASC",
                null
            )
            cursor.use { readRows(it) }
        } catch (_: Throwable) {
            null
        } finally {
            try {
                db?.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun readRows(cursor: Cursor): List<TravelRow> {
        val rows = mutableListOf<TravelRow>()
        while (cursor.moveToNext()) {
            rows.add(
                TravelRow(
                    trainNo = cursor.stringOrNull("trainNo"),
                    travelType = cursor.intOrDefault("travelType", 1),
                    depStation = cursor.stringOrNull("depStation"),
                    arrStation = cursor.stringOrNull("arrStation"),
                    depTimeRaw = cursor.stringOrNull("depTime"),
                    arrTimeRaw = cursor.stringOrNull("arrTime"),
                    waitingRoom = cursor.stringOrNull("waitingRoom"),
                    platform = cursor.stringOrNull("platform"),
                    gate = cursor.stringOrNull("gate"),
                    seat = cursor.stringOrNull("seatNumber")
                )
            )
        }
        return rows
    }
}

internal fun Cursor.stringOrNull(column: String): String? {
    val index = getColumnIndex(column)
    if (index < 0 || isNull(index)) return null
    return try {
        getString(index)
    } catch (_: Throwable) {
        null
    }
}

internal fun Cursor.intOrDefault(column: String, default: Int): Int {
    val index = getColumnIndex(column)
    if (index < 0 || isNull(index)) return default
    return when (getType(index)) {
        Cursor.FIELD_TYPE_INTEGER -> getInt(index)
        Cursor.FIELD_TYPE_FLOAT -> getFloat(index).toInt()
        Cursor.FIELD_TYPE_STRING -> getString(index)?.trim()?.toIntOrNull() ?: default
        else -> default
    }
}
