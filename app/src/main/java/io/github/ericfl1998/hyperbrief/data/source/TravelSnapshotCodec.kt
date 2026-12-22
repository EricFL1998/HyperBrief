package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.TravelTicketData
import org.json.JSONArray
import org.json.JSONObject

internal object TravelSnapshotCodec {
    fun encode(trips: List<TravelTicketData>): String {
        if (trips.isEmpty()) return "{}"
        val array = JSONArray()
        trips.forEach { array.put(toJson(it)) }
        return JSONObject().put("trips", array).toString()
    }

    fun encode(data: TravelTicketData?): String = encode(listOfNotNull(data))

    fun decodeList(raw: String?, now: Long): List<TravelTicketData> = runCatching {
        val root = JSONObject(raw ?: return emptyList())
        val array = root.optJSONArray("trips")
        val tickets = if (array != null) {
            (0 until array.length()).mapNotNull { index -> parseTicket(array.optJSONObject(index), now) }
        } else {
            listOfNotNull(parseTicket(root, now))
        }
        tickets.filter { it.depTime >= now - 2 * 60 * 60_000L }
            .sortedBy { it.depTime }
            .take(6)
    }.getOrDefault(emptyList())

    fun decode(raw: String?, now: Long): TravelTicketData? = decodeList(raw, now).firstOrNull()

    private fun toJson(data: TravelTicketData): JSONObject = JSONObject()
        .put("type", data.ticketType).put("code", data.code).put("depTime", data.depTime)
        .put("gate", data.gate).put("from", data.fromStation).put("to", data.toStation)
        .put("waitingRoom", data.waitingRoom).put("platform", data.platform).put("seat", data.seat)
        .put("status", data.ticketStatus)

    private fun parseTicket(obj: JSONObject?, now: Long): TravelTicketData? = runCatching {
        obj ?: return null
        val code = obj.optString("code").takeIf { it.isNotBlank() } ?: return null
        val time = obj.optLong("depTime").takeIf { it >= now - 2 * 60 * 60_000L } ?: return null
        val type = obj.optString("type").takeIf { it == "TRAIN" || it == "FLIGHT" } ?: return null
        TravelTicketData(type, code, time, obj.optString("gate"), obj.optString("from"), obj.optString("to"),
            obj.optString("waitingRoom"), obj.optString("platform"), obj.optString("seat"),
            obj.optString("status").ifBlank { "已购买" })
    }.getOrNull()
}
