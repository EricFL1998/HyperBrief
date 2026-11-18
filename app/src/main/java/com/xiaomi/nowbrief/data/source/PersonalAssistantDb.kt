package com.xiaomi.nowbrief.data.source

import android.database.sqlite.SQLiteDatabase
import com.xiaomi.nowbrief.data.model.TravelTicketData
import java.io.File

class PersonalAssistantDb(
    val dbPath: String = "/data/data/com.miui.personalassistant/databases/assistant.db"
) {

    fun readActiveTravel(minDepTime: Long = System.currentTimeMillis() - 7200000L): TravelTicketData? {
        val file = File(dbPath)
        if (!file.exists()) {
            return null
        }

        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY)

            // 优先查询当前尚未结束或近期出发的行程
            val cursor = try {
                db.rawQuery(
                    "SELECT * FROM travel_table_crgt WHERE depTime >= ? ORDER BY depTime ASC LIMIT 1",
                    arrayOf(minDepTime.toString())
                )
            } catch (_: Throwable) {
                db.rawQuery(
                    "SELECT * FROM travel_table_crgt ORDER BY depTime ASC LIMIT 1",
                    null
                )
            }

            cursor.use { c ->
                val hasRow = if (c.moveToFirst()) {
                    true
                } else {
                    // 若未来行程为空，回退查询最新一条
                    val fallback = db.rawQuery("SELECT * FROM travel_table_crgt ORDER BY depTime DESC LIMIT 1", null)
                    fallback.use { fb ->
                        if (fb.moveToFirst()) {
                            parseTicket(fb)
                        } else null
                    }?.let { return it }
                    false
                }

                if (hasRow) {
                    return parseTicket(c)
                }
            }
        } catch (_: Throwable) {
            return null
        } finally {
            try {
                db?.close()
            } catch (_: Throwable) {
            }
        }
        return null
    }

    private fun parseTicket(c: android.database.Cursor): TravelTicketData {
        val trainNoIdx = c.getColumnIndex("trainNo")
        val depTimeIdx = c.getColumnIndex("depTime")
        val gateIdx = c.getColumnIndex("gate")
        val waitingRoomIdx = c.getColumnIndex("waitingRoom")
        val travelTypeIdx = c.getColumnIndex("travelType")

        val code = if (trainNoIdx >= 0) c.getString(trainNoIdx) ?: "" else ""
        val depTime = if (depTimeIdx >= 0) c.getLong(depTimeIdx) else 0L
        var gate = if (gateIdx >= 0) c.getString(gateIdx) ?: "" else ""
        if (gate.isEmpty() && waitingRoomIdx >= 0) {
            gate = c.getString(waitingRoomIdx) ?: ""
        }
        val travelType = if (travelTypeIdx >= 0) c.getInt(travelTypeIdx) else 1
        val ticketType = if (travelType == 2) "FLIGHT" else "TRAIN"

        return TravelTicketData(
            ticketType = ticketType,
            code = code,
            depTime = depTime,
            gate = gate
        )
    }
}
