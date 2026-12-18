package io.github.ericfl1998.hyperbrief.hook

import io.github.ericfl1998.hyperbrief.data.source.MusicRecommendationCodec
import io.github.libxposed.api.XposedInterface.Chain
import org.json.JSONObject

internal class VendorMusicRecommendationHook {
    fun hookNetease(loader: ClassLoader) {
        install(loader, "com.netease.cloudmusic.module.dailyrecomm.meta.DailyPageData", "getDailySongs", { _, result -> result as? List<*> }, ::neteaseSong)
        install(loader, "com.netease.cloudmusic.module.dailyrecomm.DailyRecommendMusicFragment", "getMusicList", { _, result -> result as? List<*> }, ::neteaseSong)
        install(loader, "com.netease.cloudmusic.module.player.router.PlaySongRcmdUriHandler", "b", { _, result -> result as? List<*> }, ::neteaseSong)
    }

    fun hookKugou(loader: ClassLoader) {
        install(loader, "com.kugou.android.app.newtingtab.widget.TingRecExpandableDailySongView", "setData",
            { chain, _ -> Lx.callMethod(chain.thisObject, "getDailySongs") as? List<*> }, ::kugouSong)
    }

    private fun install(
        loader: ClassLoader,
        name: String,
        method: String,
        list: (Chain, Any?) -> List<*>?,
        extract: (Any) -> JSONObject?
    ) {
        val type = Lx.findClass(name, loader) ?: return
        val hooks = Lx.hookAfterAllMethods(type, method) { chain, result ->
            runCatching {
                val songs = list(chain, result).orEmpty().filterNotNull().mapNotNull { song ->
                    runCatching { extract(song) }.getOrNull()
                }.distinctBy { it.optString("songId") }.take(10)
                MusicRecommendationBridge.publish(MusicRecommendationCodec.DAILY, songs)
            }.onFailure { Lx.log("[HyperBrief-Hook] $name recommendation failed: ${it.message}") }
        }
        Lx.log("[HyperBrief-Hook] $name installed (${hooks.size} methods)")
    }

    private fun neteaseSong(song: Any): JSONObject? = MusicRecommendationBridge.song(
        (Lx.callMethod(song, "getMatchedMusicId") as? Number)?.toLong() ?: 0L,
        string(song, "getMusicName"), string(song, "getSingerName"), string(song, "getAlbumCoverUrl"), MusicRecommendationCodec.DAILY
    )

    private fun kugouSong(song: Any): JSONObject? = MusicRecommendationBridge.song(
        (Lx.callMethod(song, "getMixId") as? Number)?.toLong() ?: 0L,
        string(song, "getDisplayName"), string(song, "getArtistName"), string(song, "P4"), MusicRecommendationCodec.DAILY,
        string(song, "getHashValue")
    )

    private fun string(song: Any, name: String): String = runCatching {
        Lx.callMethod(song, name)?.toString().orEmpty()
    }.getOrDefault("")
}
