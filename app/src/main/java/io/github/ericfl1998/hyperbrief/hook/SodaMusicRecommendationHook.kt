package io.github.ericfl1998.hyperbrief.hook

import io.github.ericfl1998.hyperbrief.data.source.MusicRecommendationCodec
import io.github.ericfl1998.hyperbrief.data.source.SodaMusicCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.concurrent.Executors

/**
 * 汽水音乐推荐流采集。
 *
 * 汽水音乐首页/听歌推荐流响应模型 com.luna.biz.playing.net.FeedResponse
 * 的 getItems() 返回 NetFeedItem 列表，其中 trackWrapper.track 即歌曲。
 * Hook 解码后写入汽水音乐自己的 cache 目录，HyperBrief 用 root 读取，
 * 避免汽水音乐受包可见性限制无法访问 HyperBrief 的 ContentProvider。
 */
internal class SodaMusicRecommendationHook {
    @Volatile
    private var lastPayload: String? = null

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "HyperBrief-SodaMusic").apply { isDaemon = true }
    }

    fun hook(classLoader: ClassLoader) {
        val feedResponse = Lx.findClass("com.luna.biz.playing.net.FeedResponse", classLoader)
        if (feedResponse == null) {
            Lx.log("[HyperBrief-Hook] Soda Music FeedResponse unavailable")
            return
        }
        val hooks = Lx.hookAfterAllMethods(feedResponse, "getItems") { _, result ->
            runCatching {
                val items = result as? List<*> ?: return@runCatching
                val songs = items.mapNotNull { extractTrack(it) }
                    .distinctBy { it.optString("songId") }
                    .take(10)
                if (songs.isNotEmpty()) publish(songs)
            }.onFailure { Lx.log("[HyperBrief-Hook] Soda Music feed extract failed: ${it.message}") }
        }
        Lx.log("[HyperBrief-Hook] Soda Music FeedResponse installed (${hooks.size} methods)")
    }

    private fun extractTrack(item: Any?): JSONObject? {
        val entity = Lx.callMethod(item, "getEntity") ?: return null
        val wrapper = Lx.callMethod(entity, "getTrackWrapper") ?: return null
        val track = Lx.callMethod(wrapper, "getTrack") ?: return null
        val id = Lx.callMethod(track, "getId")?.toString()?.trim().orEmpty()
        val title = Lx.callMethod(track, "getName")?.toString()?.trim().orEmpty()
        val artists = Lx.callMethod(track, "getArtists") as? List<*>
        val artist = artists.orEmpty().mapNotNull { value ->
            runCatching { Lx.callMethod(value, "getName")?.toString()?.trim() }.getOrNull()
        }.filter(String::isNotEmpty).joinToString(" / ")
        val album = runCatching { Lx.callMethod(track, "getAlbum") }.getOrNull()
        val cover = runCatching {
            album?.let { Lx.callMethod(it, "getCoverUrl")?.toString() }
        }.getOrNull().orEmpty()
        return MusicRecommendationBridge.song(id, title, artist, cover, MusicRecommendationCodec.DAILY)
    }

    private fun publish(songs: List<JSONObject>) {
        val payload = JSONObject()
            .put("day", LocalDate.now().toString())
            .put("songs", JSONArray(songs))
            .toString()
        if (payload == lastPayload) return
        val context = Lx.currentApplication() ?: return
        executor.execute {
            try {
                if (payload == lastPayload) return@execute
                val file = File(context.cacheDir, SodaMusicCache.FILE_NAME)
                val temp = File(context.cacheDir, "${SodaMusicCache.FILE_NAME}.tmp")
                temp.writeText(payload)
                if (!temp.renameTo(file)) {
                    file.writeText(payload)
                    temp.delete()
                }
                lastPayload = payload
                Lx.log("[HyperBrief-Hook] Soda Music recommendations written (${songs.size} songs)")
            } catch (t: Throwable) {
                Lx.log("[HyperBrief-Hook] Soda Music write failed: ${t.message}")
            }
        }
    }
}
