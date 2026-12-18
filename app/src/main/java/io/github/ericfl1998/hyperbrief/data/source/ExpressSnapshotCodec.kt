package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.ExpressParcel
import org.json.JSONArray
import org.json.JSONObject

/**
 * 解析小爱建议 express.db 的 inquiry_history_item_* 缓存，并在 Hook 与 App 之间传递快递快照。
 */
internal object ExpressSnapshotCodec {
    fun parseCacheRows(rows: List<Triple<String, String, String?>>): List<ExpressParcel> {
        val result = mutableListOf<ExpressParcel>()
        rows.forEach { (key, content, etag) ->
            val item = parseCacheEntry(key, content, etag) ?: return@forEach
            result.add(item)
        }
        return result.sortedWith(
            compareByDescending<ExpressParcel> { it.displayOnCard }
                .thenByDescending { it.updatedAt }
                .thenBy { it.order }
        )
    }

    fun parseCacheEntry(key: String, content: String, etag: String?): ExpressParcel? = runCatching {
        val obj = JSONObject(content)
        val order = obj.optString("order").trim().ifBlank { key.removePrefix("inquiry_history_item_") }
        if (order.isBlank()) return null
        val details = obj.optJSONArray("details")
        val firstDetail = details?.optJSONObject(0)
        val status = firstDetail?.optString("desc").orEmpty().ifBlank { obj.optString("detail") }.trim()
        if (status.isBlank()) return null
        val updatedAt = obj.optLong("detailTime", 0L).takeIf { it > 0L }
            ?: firstDetail?.optString("time")?.let { parseTime(it) }
            ?: etag?.toLongOrNull()
            ?: 0L
        ExpressParcel(
            order = order,
            courier = obj.optString("logistics_name").trim().ifBlank { obj.optString("providerName").trim() },
            companyCode = obj.optString("cpCode").trim(),
            provider = obj.optString("providerName").trim(),
            status = status.take(180),
            updatedAt = updatedAt,
            displayOnCard = obj.optBoolean("displayOnCard")
        )
    }.getOrNull()

    fun encode(parcels: List<ExpressParcel>): String = JSONArray(parcels.map { parcel ->
        JSONObject()
            .put("order", parcel.order)
            .put("courier", parcel.courier)
            .put("companyCode", parcel.companyCode)
            .put("provider", parcel.provider)
            .put("status", parcel.status)
            .put("updatedAt", parcel.updatedAt)
            .put("displayOnCard", parcel.displayOnCard)
    }).toString()

    fun decode(raw: String?): List<ExpressParcel> = runCatching {
        val array = JSONArray(raw ?: return emptyList())
        (0 until array.length()).mapNotNull { index ->
            val obj = array.optJSONObject(index) ?: return@mapNotNull null
            val order = obj.optString("order").trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val status = obj.optString("status").trim()
            if (status.isBlank()) return@mapNotNull null
            ExpressParcel(
                order = order,
                courier = obj.optString("courier").trim(),
                companyCode = obj.optString("companyCode").trim(),
                provider = obj.optString("provider").trim(),
                status = status.take(180),
                updatedAt = obj.optLong("updatedAt", 0L),
                displayOnCard = obj.optBoolean("displayOnCard")
            )
        }.sortedWith(
            compareByDescending<ExpressParcel> { it.displayOnCard }
                .thenByDescending { it.updatedAt }
                .thenBy { it.order }
        )
    }.getOrDefault(emptyList())

    private fun parseTime(value: String): Long? = runCatching {
        java.time.LocalDateTime.parse(value.replace(' ', 'T'))
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }.getOrNull()
}
