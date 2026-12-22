package io.github.ericfl1998.hyperbrief.data.source

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import io.github.ericfl1998.hyperbrief.data.model.TravelTicketData
import java.io.File

/**
 * 智能助理行程数据的统一行模型。
 * crgt 表直接提供 depTime/arrTime，手动与短信表提供 deptDate+deptTime。
 * 智能助理约定 travelType: 1 = 航班，2 = 火车/高铁。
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
    val seat: String?,
    val jumpLink: String? = null,
    val ticketStatus: String? = null
)

internal object TravelRowMapper {

    const val TRAVEL_TYPE_FLIGHT = 1
    const val TRAVEL_TYPE_TRAIN = 2

    fun combineDateTime(date: String?, time: String?): String? {
        val d = date?.trim().orEmpty()
        val t = time?.trim().orEmpty()
        return when {
            d.isEmpty() && t.isEmpty() -> null
            d.isEmpty() -> t
            t.isEmpty() -> d
            ' ' in t || 'T' in t -> t
            else -> "$d $t"
        }
    }

    fun toTicket(row: TravelRow, nowMillis: Long): TravelTicketData? {
        val depTime = TravelTimeParser.parse(row.depTimeRaw, nowMillis) ?: return null
        val isFlight = row.travelType == TRAVEL_TYPE_FLIGHT
        return TravelTicketData(
            ticketType = if (isFlight) "FLIGHT" else "TRAIN",
            code = resolveDisplayCode(row.trainNo, row.jumpLink),
            depTime = depTime,
            gate = row.gate.orEmpty(),
            fromStation = row.depStation.orEmpty(),
            toStation = row.arrStation.orEmpty(),
            waitingRoom = row.waitingRoom.orEmpty(),
            platform = row.platform.orEmpty(),
            seat = row.seat.orEmpty(),
            ticketStatus = row.ticketStatus?.trim().orEmpty().ifBlank { "已购买" }
        )
    }

    private fun resolveDisplayCode(rawCode: String?, jumpLink: String?): String {
        val raw = rawCode?.trim().orEmpty()
        if (jumpLink.isNullOrBlank()) return raw
        return runCatching {
            val json = org.json.JSONObject(jumpLink)
            val url = json.optJSONObject("deepLink")?.optString("url").orEmpty()
            Regex("""(?:station_train_code|dispTrainCode|train_code|flightNo)=([A-Za-z0-9]+)""")
                .find(url)?.groupValues?.getOrNull(1)
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: raw
    }

    /**
     * 返回即将出发的多个行程（换乘/多张车票），按出发时间升序。
     * 没有未来行程时，退回到两小时内刚出发的最近一班。
     */
    fun selectActiveList(rows: List<TravelRow>, nowMillis: Long): List<TravelTicketData> {
        val candidates = rows.mapNotNull { row -> toTicket(row, nowMillis) }
            .filter { it.code.isNotBlank() }
            .filter { it.depTime >= nowMillis - 2 * 60 * 60 * 1000L }
        val future = candidates.filter { it.depTime >= nowMillis }.sortedBy { it.depTime }
        if (future.isNotEmpty()) return future.take(MAX_UPCOMING_TRAVELS)
        return candidates.sortedByDescending { it.depTime }.take(1)
    }

    fun selectActive(rows: List<TravelRow>, nowMillis: Long): TravelTicketData? =
        selectActiveList(rows, nowMillis).firstOrNull()

    private const val MAX_UPCOMING_TRAVELS = 6
}

class PersonalAssistantDb(
    val dbPath: String = "/data/data/com.miui.personalassistant/databases/pa_travel.db"
) {

    fun readActiveTravels(nowMillis: Long = System.currentTimeMillis()): List<TravelTicketData> {
        val rows = queryTravelRows() ?: return emptyList()
        return TravelRowMapper.selectActiveList(rows, nowMillis)
    }

    fun readActiveTravel(nowMillis: Long = System.currentTimeMillis()): TravelTicketData? =
        readActiveTravels(nowMillis).firstOrNull()

    internal fun queryTravelRows(): List<TravelRow>? {
        val file = File(dbPath)
        if (!file.exists()) return null

        var db: SQLiteDatabase? = null
        return try {
            db = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY)
            val rows = mutableListOf<TravelRow>()
            var foundTable = false
            queryCrgtRows(db)?.let {
                foundTable = true
                rows += it
            }
            listOf("travel_table_manual", "travel_table_sms").forEach { table ->
                queryLocalTableRows(db, table)?.let {
                    foundTable = true
                    rows += it
                }
            }
            if (foundTable) rows else null
        } catch (_: Throwable) {
            null
        } finally {
            try {
                db?.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun queryCrgtRows(db: SQLiteDatabase): List<TravelRow>? {
        return try {
            db.rawQuery(
                "SELECT trainNo, travelType, depStation, arrStation, depTime, arrTime, waitingRoom, platform, gate, seatNumber, jumpLink, encodeFlag, statusName " +
                    "FROM travel_table_crgt ORDER BY depTime ASC",
                null
            ).use { readRows(it) }
        } catch (_: Throwable) {
            null
        }
    }

    private fun queryLocalTableRows(db: SQLiteDatabase, table: String): List<TravelRow>? {
        return try {
            db.rawQuery(
                "SELECT transportationNo, travelType, deptDate, deptTime, deptName, destName, destDate, destTime, seatNumber " +
                    "FROM $table",
                null
            ).use { cursor ->
                val rows = mutableListOf<TravelRow>()
                while (cursor.moveToNext()) {
                    rows.add(
                        TravelRow(
                            trainNo = cursor.stringOrNull("transportationNo"),
                            travelType = cursor.intOrDefault("travelType", TravelRowMapper.TRAVEL_TYPE_TRAIN),
                            depStation = cursor.stringOrNull("deptName"),
                            arrStation = cursor.stringOrNull("destName"),
                            depTimeRaw = TravelRowMapper.combineDateTime(
                                cursor.stringOrNull("deptDate"),
                                cursor.stringOrNull("deptTime")
                            ),
                            arrTimeRaw = TravelRowMapper.combineDateTime(
                                cursor.stringOrNull("destDate"),
                                cursor.stringOrNull("destTime")
                            ),
                            waitingRoom = null,
                            platform = null,
                            gate = null,
                            seat = cursor.stringOrNull("seatNumber")
                        )
                    )
                }
                rows
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun readRows(cursor: Cursor): List<TravelRow> {
        val rows = mutableListOf<TravelRow>()
        while (cursor.moveToNext()) {
            val encoded = cursor.intOrDefault("encodeFlag", 0) == 1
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
                    seat = if (encoded) null else cursor.stringOrNull("seatNumber"),
                    jumpLink = cursor.stringOrNull("jumpLink"),
                    ticketStatus = cursor.stringOrNull("statusName")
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
