package io.github.ericfl1998.hyperbrief.hook

import android.app.AndroidAppHelper
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import de.robv.android.xposed.XposedBridge
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.Executors

internal object MusicRecommendationBridge {
    private val executor = Executors.newSingleThreadExecutor()
    private val sent = mutableMapOf<String, Pair<LocalDate, String>>()

    fun publish(tag: String, songs: List<JSONObject>) {
        if (songs.isEmpty()) return
        val context = AndroidAppHelper.currentApplication() ?: return
        val raw = JSONArray(songs).toString()
        executor.execute {
            val day = LocalDate.now()
            if (sent[tag] == (day to raw)) return@execute
            runCatching {
                val accepted = context.contentResolver.call(VoiceStateProvider.MUSIC_URI,
                    VoiceStateProvider.METHOD_MUSIC_RECOMMENDATION, raw, null)
                    ?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true
                if (accepted) {
                    sent[tag] = day to raw
                    XposedBridge.log("[HyperBrief-Hook] ${context.packageName} $tag received (${songs.size} songs)")
                }
            }.onFailure { XposedBridge.log("[HyperBrief-Hook] Music recommendation push failed: ${it.message}") }
        }
    }

    fun song(id: Long, title: String, artist: String, cover: String, tag: String, hash: String = ""): JSONObject? {
        if (id <= 0L || title.isBlank()) return null
        return JSONObject().put("songId", id.toString()).put("songTitle", title).put("artist", artist)
            .put("coverUrl", cover).put("tag", tag).put("songHash", hash)
    }
}
