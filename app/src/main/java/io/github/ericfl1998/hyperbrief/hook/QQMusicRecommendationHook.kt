package io.github.ericfl1998.hyperbrief.hook

import android.app.Application
import android.app.Instrumentation
import android.os.Handler
import android.os.Looper
import io.github.ericfl1998.hyperbrief.data.source.MusicRecommendationCodec
import org.json.JSONObject
import java.lang.reflect.Proxy

internal class QQMusicRecommendationHook {
    fun hook(classLoader: ClassLoader) {
        install(classLoader, "Daily30V21ViewHolder", MusicRecommendationCodec.DAILY)
        install(classLoader, "GuessYouLikeV21ViewHolder", MusicRecommendationCodec.GUESS)
        installDailyPlaylist(classLoader)
    }

    private fun installDailyPlaylist(loader: ClassLoader) {
        val fetcher = Lx.findClass("com.tencent.qqmusiccommon.card.WidgetDataFetcher", loader) ?: return
        val callbackType = Lx.findClass("kotlin.jvm.functions.Function1", loader) ?: return
        val unit = Lx.requireClass("kotlin.Unit", loader).getField("INSTANCE").get(null)
        Lx.findMethod(Instrumentation::class.java, "callApplicationOnCreate", Application::class.java)
            ?.let { method ->
                Lx.hook(method) { chain ->
                    val result = chain.proceed()
                    Handler(Looper.getMainLooper()).postDelayed({
                        runCatching {
                            val callback = Proxy.newProxyInstance(loader, arrayOf(callbackType)) { proxy, method, args ->
                                when (method.name) {
                                    "invoke" -> {
                                        val incoming = args?.firstOrNull() as? List<*>
                                        val songs = incoming.orEmpty().mapNotNull { runCatching { extractSongInfo(it) }.getOrNull() }
                                            .distinctBy { it.optString("songId") }.take(10)
                                        Lx.log("[HyperBrief-Hook] QQ Music widget daily playlist: ${incoming?.size ?: 0} songs, ${songs.size} usable")
                                        MusicRecommendationBridge.publish(MusicRecommendationCodec.DAILY, songs)
                                        unit
                                    }
                                    "hashCode" -> System.identityHashCode(proxy)
                                    "equals" -> proxy === args?.firstOrNull()
                                    "toString" -> "HyperBriefDailyPlaylistCallback"
                                    else -> null
                                }
                            }
                            Lx.callStaticMethod(fetcher, "b", 10, callback)
                        }.onFailure { Lx.log("[HyperBrief-Hook] QQ Music widget playlist failed: ${it.message}") }
                    }, 8_000L)
                    result
                }
            }
    }

    private fun extractSongInfo(song: Any?): JSONObject? {
        if (song?.javaClass?.name != "com.tencent.qqmusicplayerprocess.songinfo.SongInfo") return null
        val id = Lx.getLongField(song, "b").takeIf { it > 0 } ?: return null
        val title = (Lx.callMethod(song, "s3") as? String)?.trim().orEmpty()
        val singers = runCatching { Lx.callMethod(song, "l4") as? List<*> }.getOrNull().orEmpty()
        val artist = singers.mapNotNull { singer ->
            singer?.let { runCatching { Lx.callMethod(it, "getOriginName") as? String }.getOrNull() }
        }.filter(String::isNotBlank).joinToString(" / ")
        val albumMid = runCatching { Lx.callMethod(song, "E1") as? String }.getOrNull().orEmpty()
        val cover = albumMid.takeIf { it.matches(Regex("[A-Za-z0-9_-]{8,40}")) }
            ?.let { "https://y.gtimg.cn/music/photo_new/T002R300x300M000$it.jpg" }.orEmpty()
        return MusicRecommendationBridge.song(id, title, artist, cover, MusicRecommendationCodec.DAILY)
    }

    private fun install(classLoader: ClassLoader, holderName: String, tag: String) {
        val holder = Lx.findClass("$HOLDER_PACKAGE.$holderName", classLoader) ?: return
        val callback: (io.github.libxposed.api.XposedInterface.Chain, Any?) -> Unit = { chain, _ ->
            runCatching {
                val songs = Lx.getObjectField(chain.thisObject, "previewSongs") as? List<*>
                val playback = chain.args.firstOrNull { it?.javaClass?.name == PLAYBACK_CLASS }
                val incoming = if (playback != null) listOf("c", "i").flatMap { method ->
                    (runCatching { Lx.callMethod(playback, method) }.getOrNull() as? List<*>).orEmpty()
                } else emptyList<Any>()
                val recommendations = (songs.orEmpty() + incoming).mapNotNull { extract(it, tag) }.distinctBy { it.optString("songId") }.take(10)
                MusicRecommendationBridge.publish(tag, recommendations)
            }.onFailure { Lx.log("[HyperBrief-Hook] QQ Music recommendation read failed: ${it.message}") }
        }
        val methods = Lx.hookAfterAllMethods(holder, "updatePreviewSongs", callback)
        Lx.hookAfterAllMethods(holder, "bindCardContent", callback)
        Lx.log("[HyperBrief-Hook] QQ Music $holderName installed (${methods.size} preview methods)")
    }

    private fun extract(song: Any?, tag: String): JSONObject? {
        if (song?.javaClass?.name != SONG_CLASS) return null
        if (Lx.getBooleanField(song, "d")) return null
        val id = Lx.getLongField(song, "a").takeIf { it > 0 } ?: return null
        val title = (Lx.getObjectField(song, "b") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val cover = Lx.getObjectField(song, "c") as? String ?: ""
        return MusicRecommendationBridge.song(id, title, "", cover, tag)
    }

    private companion object {
        const val HOLDER_PACKAGE = "com.tencent.qqmusic.modular.module.musichall.views.viewholders.v21"
        const val PLAYBACK_CLASS = "com.tencent.qqmusic.modular.module.musichall.views.viewholders.v20.playlistsync.g3"
        const val SONG_CLASS = "com.tencent.qqmusic.modular.module.musichall.views.viewholders.v20.playlistsync.i3"
    }
}
