package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import io.github.ericfl1998.hyperbrief.data.model.MusicSource
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.URLDecoder

class MusicRecommendationTest {
    @Test
    fun `QQ recommendation preserves a real song and its source`() {
        val data = MusicRecommendationCodec.decode(
            """{"songId":"123456","songTitle":"测试歌曲","coverUrl":"https://y.gtimg.cn/cover.jpg","tag":"每日推荐"}"""
        )!!
        assertEquals("123456", data.songId)
        assertEquals("测试歌曲", data.songTitle)
        assertEquals(MusicProvider.QQ_MUSIC, data.provider)
        assertEquals(MusicSource.RECOMMENDATION, data.source)
        assertEquals("每日推荐", data.tag)
        assertEquals("https://y.gtimg.cn/cover.jpg", data.coverUrl)
    }

    @Test
    fun `placeholder or arbitrary recommendation is rejected`() {
        assertNull(MusicRecommendationCodec.decode("""{"songId":"0","songTitle":"占位歌曲","tag":"每日推荐"}"""))
        assertNull(MusicRecommendationCodec.decode("""{"songId":"123","songTitle":"","tag":"每日推荐"}"""))
        assertNull(MusicRecommendationCodec.decode("""{"songId":"123","songTitle":"歌曲","tag":"正在播放"}"""))
    }

    @Test
    fun `playback protocol sends the selected song id`() {
        val uri = MusicRecommendationCodec.playbackUri(
            MusicRecommendData(songTitle = "歌曲", songId = "123456", source = MusicSource.RECOMMENDATION)
        )!!
        assertEquals("qqmusic://qq.com/media/playSonglist", uri.substringBefore("?"))
        val payload = JSONObject(URLDecoder.decode(uri.substringAfter("?p="), "UTF-8"))
        assertEquals("123456", payload.getJSONArray("song").getJSONObject(0).getString("songid"))
        assertEquals("play", payload.getString("action"))
        assertEquals("0", payload.getString("index"))
    }

    @Test
    fun `provider-specific playback routes retain exact song identifiers`() {
        val ne = MusicRecommendationCodec.decode("""{"songId":"123456","songTitle":"歌曲","tag":"每日推荐"}""", MusicProvider.NETEASE)!!
        assertEquals("orpheus://songrcmd?startId=123456&openPlayer=true", MusicRecommendationCodec.playbackUri(ne))
        val kg = MusicRecommendationCodec.decode("""{"songId":"123456","songTitle":"歌曲","artist":"歌手","songHash":"0123456789abcdef0123456789abcdef","tag":"每日推荐"}""", MusicProvider.KUGOU)!!
        val uri = MusicRecommendationCodec.playbackUri(kg)!!
        val payload = JSONObject(URLDecoder.decode(uri.substringAfter("?json="), "UTF-8"))
        assertEquals(123456L, payload.getLong("mixId"))
        assertEquals("0123456789abcdef0123456789abcdef", payload.getString("hash"))
        assertEquals(1, payload.getInt("autoPlay"))
    }

    @Test
    fun `recommendation list keeps valid unique songs`() {
        val songs = MusicRecommendationCodec.decodeList("""[{"songId":"12","songTitle":"A","tag":"每日推荐"},{"songId":"12","songTitle":"A","tag":"每日推荐"},{"songId":"0","songTitle":"占位","tag":"每日推荐"},{"songId":"23","songTitle":"B","tag":"每日推荐"}]""", MusicProvider.NETEASE)
        assertEquals(listOf("12", "23"), songs.map { it.songId })
    }

    @Test
    fun `playback protocol rejects missing IDs`() {
        assertNull(MusicRecommendationCodec.playbackUri(MusicRecommendData(songTitle = "歌曲")))
        assertNull(MusicRecommendationCodec.playbackUri(MusicRecommendData(
            songTitle = "歌曲", songId = "123", provider = MusicProvider.NETEASE, source = MusicSource.RECOMMENDATION
        )))
    }

    @Test
    fun `soda music accepts its track id and builds luna playback link`() {
        val soda = MusicRecommendationCodec.decode(
            """{"songId":"7291837465123456789","songTitle":"汽水歌曲","artist":"歌手","coverUrl":"https://p3.douyinpic.com/cover.jpg","tag":"每日推荐"}""",
            MusicProvider.SODA
        )!!
        assertEquals(MusicProvider.SODA, soda.provider)
        assertEquals("7291837465123456789", soda.songId)
        assertEquals(
            "luna://luna.com/playing?track_id=7291837465123456789",
            MusicRecommendationCodec.playbackUri(soda)
        )
    }
}
