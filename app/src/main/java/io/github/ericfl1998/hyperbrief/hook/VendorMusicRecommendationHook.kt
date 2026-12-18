package io.github.ericfl1998.hyperbrief.hook

import io.github.ericfl1998.hyperbrief.data.source.MusicRecommendationCodec
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import org.json.JSONObject

internal class VendorMusicRecommendationHook {
    fun hookNetease(loader: ClassLoader) {
        install(loader, "com.netease.cloudmusic.module.dailyrecomm.meta.DailyPageData", "getDailySongs", { it.result as? List<*> }, ::neteaseSong)
        install(loader, "com.netease.cloudmusic.module.dailyrecomm.DailyRecommendMusicFragment", "getMusicList", { it.result as? List<*> }, ::neteaseSong)
        install(loader, "com.netease.cloudmusic.module.player.router.PlaySongRcmdUriHandler", "b", { it.result as? List<*> }, ::neteaseSong)
    }

    fun hookKugou(loader: ClassLoader) {
        install(loader, "com.kugou.android.app.newtingtab.widget.TingRecExpandableDailySongView", "setData",
            { XposedHelpers.callMethod(it.thisObject, "getDailySongs") as? List<*> }, ::kugouSong)
    }

    private fun install(loader: ClassLoader, name: String, method: String,
                        list: (XC_MethodHook.MethodHookParam) -> List<*>?, extract: (Any) -> JSONObject?) {
        val type = XposedHelpers.findClassIfExists(name, loader) ?: return
        val hooks = XposedBridge.hookAllMethods(type, method, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.hasThrowable()) return
                runCatching {
                    val songs = list(param).orEmpty().filterNotNull().mapNotNull { song ->
                        runCatching { extract(song) }.getOrNull()
                    }.distinctBy { it.optString("songId") }.take(10)
                    MusicRecommendationBridge.publish(MusicRecommendationCodec.DAILY, songs)
                }.onFailure { XposedBridge.log("[HyperBrief-Hook] $name recommendation failed: ${it.message}") }
            }
        })
        XposedBridge.log("[HyperBrief-Hook] $name installed (${hooks.size} methods)")
    }

    private fun neteaseSong(song: Any): JSONObject? = MusicRecommendationBridge.song(
        (XposedHelpers.callMethod(song, "getMatchedMusicId") as? Number)?.toLong() ?: 0L,
        string(song, "getMusicName"), string(song, "getSingerName"), string(song, "getAlbumCoverUrl"), MusicRecommendationCodec.DAILY
    )

    private fun kugouSong(song: Any): JSONObject? = MusicRecommendationBridge.song(
        (XposedHelpers.callMethod(song, "getMixId") as? Number)?.toLong() ?: 0L,
        string(song, "getDisplayName"), string(song, "getArtistName"), string(song, "P4"), MusicRecommendationCodec.DAILY,
        string(song, "getHashValue")
    )

    private fun string(song: Any, name: String): String = runCatching {
        XposedHelpers.callMethod(song, name)?.toString().orEmpty()
    }.getOrDefault("")
}
