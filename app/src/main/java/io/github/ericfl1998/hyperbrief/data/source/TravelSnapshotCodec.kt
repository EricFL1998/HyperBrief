package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.TravelTicketData
import org.json.JSONObject

internal object TravelSnapshotCodec {
    fun encode(data: TravelTicketData?): String = if (data == null) "{}" else JSONObject()
        .put("type", data.ticketType).put("code", data.code).put("depTime", data.depTime)
        .put("gate", data.gate).put("from", data.fromStation).put("to", data.toStation)
        .put("waitingRoom", data.waitingRoom).put("platform", data.platform).put("seat", data.seat).toString()

    fun decode(raw: String?, now: Long): TravelTicketData? = runCatching {
        val obj = JSONObject(raw ?: return null)
        val code = obj.optString("code").takeIf { it.isNotBlank() } ?: return null
        val time = obj.optLong("depTime").takeIf { it >= now - 2 * 60 * 60_000L } ?: return null
        val type = obj.optString("type").takeIf { it == "TRAIN" || it == "FLIGHT" } ?: return null
        TravelTicketData(type, code, time, obj.optString("gate"), obj.optString("from"), obj.optString("to"),
            obj.optString("waitingRoom"), obj.optString("platform"), obj.optString("seat"))
    }.getOrNull()
}
