package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import io.github.ericfl1998.hyperbrief.data.model.NewsArticle
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StressRecommendationTest {
    @Test
    fun `high stress prefers calming music and penalizes intense music`() {
        val calm = MusicRecommendData(songTitle = "雨声助眠钢琴", artist = "自然声")
        val intense = MusicRecommendData(songTitle = "热血摇滚战歌", artist = "乐队")
        val calmBonus = StressRecommendation.musicBonus(calm, 85)
        val intenseBonus = StressRecommendation.musicBonus(intense, 85)
        assertTrue(calmBonus > 0.0)
        assertTrue(intenseBonus < 0.0)
        assertTrue(calmBonus > intenseBonus)
        assertTrue(StressRecommendation.isHigh(85))
        assertFalse(StressRecommendation.isHigh(30))
    }

    @Test
    fun `high stress prefers positive news over negative news`() {
        val positive = NewsArticle("科技新品发布带来便民新体验", "IT之家")
        val negative = NewsArticle("突发事故造成多人伤亡", "新闻")
        val positiveBonus = StressRecommendation.newsBonus(positive, 90)
        val negativeBonus = StressRecommendation.newsBonus(negative, 90)
        assertTrue(positiveBonus > 0.0)
        assertTrue(negativeBonus < 0.0)
        assertTrue(positiveBonus > negativeBonus)
    }

    @Test
    fun `low or missing stress leaves recommendation ordering neutral`() {
        val song = MusicRecommendData(songTitle = "热血摇滚")
        val article = NewsArticle("突发事故", "新闻")
        assertTrue(StressRecommendation.musicBonus(song, null) == 0.0)
        assertTrue(StressRecommendation.musicBonus(song, 20) == 0.0)
        assertTrue(StressRecommendation.newsBonus(article, null) == 0.0)
        assertNull(StressRecommendation.promptLine(null))
        assertNotNull(StressRecommendation.promptLine(80))
        assertTrue(StressRecommendation.promptLine(80)!!.contains("压力"))
    }
}
