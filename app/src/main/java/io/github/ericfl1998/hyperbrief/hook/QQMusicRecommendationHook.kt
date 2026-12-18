package io.github.ericfl1998.hyperbrief.hook

import android.app.Application
import android.app.Instrumentation
import android.os.Handler
import android.os.Looper
import io.github.ericfl1998.hyperbrief.data.source.MusicRecommendationCodec
import java.lang.reflect.Proxy
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import org.json.JSONObject

internal class QQMusicRecommendationHook {
    fun hook(classLoader: ClassLoader) {
        install(classLoader, "Daily30V21ViewHolder", MusicRecommendationCodec.DAILY)
        install(classLoader, "GuessYouLikeV21ViewHolder", MusicRecommendationCodec.GUESS)
        installDailyPlaylist(classLoader)
    }

    private fun installDailyPlaylist(loader: ClassLoader) {
        val fetcher = XposedHelpers.findClassIfExists("com.tencent.qqmusiccommon.card.WidgetDataFetcher", loader) ?: return
        val callbackType = XposedHelpers.findClassIfExists("kotlin.jvm.functions.Function1", loader) ?: return
        val unit = XposedHelpers.findClass("kotlin.Unit", loader).getField("INSTANCE").get(null)
        XposedHelpers.findAndHookMethod(Instrumentation::class.java, "callApplicationOnCreate", Application::class.java,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    Handler(Looper.getMainLooper()).postDelayed({
                        runCatching {
                            val callback = Proxy.newProxyInstance(loader, arrayOf(callbackType)) { proxy, method, args ->
                                when (method.name) {
                                    "invoke" -> {
                                        val incoming = args?.firstOrNull() as? List<*>
                                        val songs = incoming.orEmpty().mapNotNull { runCatching { extractSongInfo(it) }.getOrNull() }
                                            .distinctBy { it.optString("songId") }.take(10)
                                        XposedBridge.log("[HyperBrief-Hook] QQ Music widget daily playlist: ${incoming?.size ?: 0} songs, ${songs.size} usable")
                                        MusicRecommendationBridge.publish(MusicRecommendationCodec.DAILY, songs)
                                        unit
                                    }
                                    "hashCode" -> System.identityHashCode(proxy)
                                    "equals" -> proxy === args?.firstOrNull()
                                    "toString" -> "HyperBriefDailyPlaylistCallback"
                                    else -> null
                                }
                            }
                            XposedHelpers.callStaticMethod(fetcher, "b", 10, callback)
                        }.onFailure { XposedBridge.log("[HyperBrief-Hook] QQ Music widget playlist failed: ${it.message}") }
                    }, 8_000L)
                }
            })
    }

    private fun extractSongInfo(song: Any?): JSONObject? {
        if (song?.javaClass?.name != "com.tencent.qqmusicplayerprocess.songinfo.SongInfo") return null
        val id = XposedHelpers.getLongField(song, "b").takeIf { it > 0 } ?: return null
        val title = (XposedHelpers.callMethod(song, "s3") as? String)?.trim().orEmpty()
        val singers = runCatching { XposedHelpers.callMethod(song, "l4") as? List<*> }.getOrNull().orEmpty()
        val artist = singers.mapNotNull { singer ->
            singer?.let { runCatching { XposedHelpers.callMethod(it, "getOriginName") as? String }.getOrNull() }
        }.filter(String::isNotBlank).joinToString(" / ")
        val albumMid = runCatching { XposedHelpers.callMethod(song, "E1") as? String }.getOrNull().orEmpty()
        val cover = albumMid.takeIf { it.matches(Regex("[A-Za-z0-9_-]{8,40}")) }
            ?.let { "https://y.gtimg.cn/music/photo_new/T002R300x300M000$it.jpg" }.orEmpty()
        return MusicRecommendationBridge.song(id, title, artist, cover, MusicRecommendationCodec.DAILY)
    }

    private fun install(classLoader: ClassLoader, holderName: String, tag: String) {
        val holder = XposedHelpers.findClassIfExists("$HOLDER_PACKAGE.$holderName", classLoader) ?: return
        val callback = object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.hasThrowable()) return
                runCatching {
                    val songs = XposedHelpers.getObjectField(param.thisObject, "previewSongs") as? List<*>
                    val playback = param.args.firstOrNull { it?.javaClass?.name == PLAYBACK_CLASS }
                    val incoming = if (playback != null) listOf("c", "i").flatMap { method ->
                        (runCatching { XposedHelpers.callMethod(playback, method) }.getOrNull() as? List<*>).orEmpty()
                    } else emptyList<Any>()
                    val recommendations = (songs.orEmpty() + incoming).mapNotNull { extract(it, tag) }.distinctBy { it.optString("songId") }.take(10)
                    MusicRecommendationBridge.publish(tag, recommendations)
                }.onFailure { XposedBridge.log("[HyperBrief-Hook] QQ Music recommendation read failed: ${it.message}") }
            }
        }
        val methods = XposedBridge.hookAllMethods(holder, "updatePreviewSongs", callback)
        XposedBridge.hookAllMethods(holder, "bindCardContent", callback)
        XposedBridge.log("[HyperBrief-Hook] QQ Music $holderName installed (${methods.size} preview methods)")
    }

    private fun extract(song: Any?, tag: String): JSONObject? {
        if (song?.javaClass?.name != SONG_CLASS) return null
        if (XposedHelpers.getBooleanField(song, "d")) return null
        val id = XposedHelpers.getLongField(song, "a").takeIf { it > 0 } ?: return null
        val title = (XposedHelpers.getObjectField(song, "b") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val cover = XposedHelpers.getObjectField(song, "c") as? String ?: ""
        return MusicRecommendationBridge.song(id, title, "", cover, tag)
    }

    private companion object {
        const val HOLDER_PACKAGE = "com.tencent.qqmusic.modular.module.musichall.views.viewholders.v21"
        const val PLAYBACK_CLASS = "com.tencent.qqmusic.modular.module.musichall.views.viewholders.v20.playlistsync.g3"
        const val SONG_CLASS = "com.tencent.qqmusic.modular.module.musichall.views.viewholders.v20.playlistsync.i3"
    }
}
