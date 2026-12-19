package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import io.github.ericfl1998.hyperbrief.data.model.MusicSource
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

internal object MusicRecommendationCodec {
    const val DAILY = "每日推荐"
    const val GUESS = "猜你喜欢"
    private val hashPattern = Regex("[0-9a-fA-F]{32}")

    fun decode(raw: String?, provider: MusicProvider = MusicProvider.QQ_MUSIC): MusicRecommendData? = runCatching {
        val obj = JSONObject(raw ?: return null)
        val rawId = obj.optString("songId").trim()
        val songId = if (provider == MusicProvider.SODA) {
            rawId.takeIf { it.isNotEmpty() } ?: return null
        } else {
            rawId.toLongOrNull()?.takeIf { it > 0 }?.toString() ?: return null
        }
        val title = obj.optString("songTitle").trim().takeIf { it.isNotEmpty() } ?: return null
        val tag = obj.optString("tag").takeIf { it == DAILY || (provider == MusicProvider.QQ_MUSIC && it == GUESS) } ?: return null
        val hash = obj.optString("songHash")
        if (provider == MusicProvider.KUGOU && !hashPattern.matches(hash)) return null
        MusicRecommendData(songTitle = title.take(200), artist = obj.optString("artist").take(200),
            coverUrl = obj.optString("coverUrl").replaceFirst("http://", "https://").takeIf { it.startsWith("https://") }.orEmpty(),
            tag = tag, provider = provider, songId = songId, source = MusicSource.RECOMMENDATION, songHash = hash)
    }.getOrNull()

    fun decodeList(raw: String?, provider: MusicProvider): List<MusicRecommendData> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull()
        if (array == null) return listOfNotNull(decode(raw, provider))
        return (0 until array.length()).mapNotNull { decode(array.optJSONObject(it)?.toString(), provider) }
            .distinctBy { it.songId }.take(10)
    }

    fun encode(data: MusicRecommendData): JSONObject = JSONObject()
        .put("songId", data.songId).put("songTitle", data.songTitle).put("artist", data.artist)
        .put("coverUrl", data.coverUrl).put("tag", data.tag).put("songHash", data.songHash)

    fun playbackUri(data: MusicRecommendData): String? {
        if (data.source != MusicSource.RECOMMENDATION) return null
        if (data.provider == MusicProvider.SODA) {
            val trackId = data.songId.trim()
            if (trackId.isEmpty()) return null
            return "luna://luna.com/playing?track_id=" + URLEncoder.encode(trackId, "UTF-8")
        }
        val songId = data.songId.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return when (data.provider) {
            MusicProvider.QQ_MUSIC -> {
                val payload = JSONObject().put("song", JSONArray().put(JSONObject().put("songid", songId.toString())))
                    .put("action", "play").put("index", "0").put("from", 0L)
                "qqmusic://qq.com/media/playSonglist?p=" + URLEncoder.encode(payload.toString(), "UTF-8")
            }
            MusicProvider.NETEASE -> if (data.tag == DAILY) "orpheus://songrcmd?startId=$songId&openPlayer=true" else null
            MusicProvider.KUGOU -> {
                if (!hashPattern.matches(data.songHash)) return null
                val name = listOf(data.artist, data.songTitle).filter(String::isNotBlank).joinToString(" - ")
                val payload = JSONObject().put("type", 6).put("hash", data.songHash).put("filename", name)
                    .put("mixId", songId).put("autoPlay", 1)
                "kugou://m.kugou.com/custom?json=" + URLEncoder.encode(payload.toString(), "UTF-8")
            }
            MusicProvider.SODA -> null
        }
    }
}
