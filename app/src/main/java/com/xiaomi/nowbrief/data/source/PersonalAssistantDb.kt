package com.xiaomi.nowbrief.data.source

import android.database.sqlite.SQLiteDatabase
import com.xiaomi.nowbrief.data.model.TravelTicketData
import java.io.File

class PersonalAssistantDb(
    val dbPath: String = "/data/data/com.miui.personalassistant/databases/assistant.db"
) {

    fun readActiveTravel(): TravelTicketData? {
        val file = File(dbPath)
        if (!file.exists()) {
            return null
        }

        var db: SQLiteDatabase? = null
        try {
            db = SQLiteDatabase.openDatabase(dbPath, null, SQLiteDatabase.OPEN_READONLY)

            val cursor = db.rawQuery(
                "SELECT * FROM travel_table_crgt ORDER BY depTime ASC LIMIT 1",
                null
            )
            cursor.use { c ->
                if (c.moveToFirst()) {
                    val trainNoIdx = c.getColumnIndex("trainNo")
                    val depTimeIdx = c.getColumnIndex("depTime")
                    val gateIdx = c.getColumnIndex("gate")
                    val waitingRoomIdx = c.getColumnIndex("waitingRoom")

                    val code = if (trainNoIdx >= 0) c.getString(trainNoIdx) ?: "" else ""
                    val depTime = if (depTimeIdx >= 0) c.getLong(depTimeIdx) else 0L
                    var gate = if (gateIdx >= 0) c.getString(gateIdx) ?: "" else ""
                    if (gate.isEmpty() && waitingRoomIdx >= 0) {
                        gate = c.getString(waitingRoomIdx) ?: ""
                    }

                    return TravelTicketData(
                        ticketType = "TRAIN",
                        code = code,
                        depTime = depTime,
                        gate = gate
                    )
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
}
