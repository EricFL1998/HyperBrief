package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.MusicCard
import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import io.github.ericfl1998.hyperbrief.data.model.MusicSource
import io.github.ericfl1998.hyperbrief.data.model.NewsArticle
import io.github.ericfl1998.hyperbrief.data.model.NewsCard
import io.github.ericfl1998.hyperbrief.data.model.NewsItemData
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationFeedbackTest {
    private val article = NewsArticle("科技报道", "IT之家", "https://www.ithome.com/1")
    private val song = MusicRecommendData(songTitle = "歌曲甲", artist = "歌手甲", songId = "123", source = MusicSource.RECOMMENDATION)

    @Test
    fun `feedback is reversible and persists by stable identity`() {
        val item = RecommendationSubject.news(article)
        val liked = RecommendationFeedback.update(emptyList(), item, RecommendationVote.LIKE, 1L)
        val disliked = RecommendationFeedback.update(liked, item, RecommendationVote.DISLIKE, 2L)
        val decoded = RecommendationFeedback.decode(RecommendationFeedback.encode(disliked))
        assertEquals(RecommendationVote.DISLIKE, decoded.single().vote)
        assertEquals(item.key, RecommendationSubject.news(article.copy(title = " updated title ")).key)
        assertTrue(RecommendationFeedback.update(decoded, item, RecommendationVote.DISLIKE, 3L).isEmpty())
    }

    @Test
    fun `feedback history supplies model with preferences across different news and songs`() {
        val feedback = RecommendationFeedback.update(emptyList(), RecommendationSubject.news(article), RecommendationVote.DISLIKE, 1L) +
            RecommendationFeedback.update(emptyList(), RecommendationSubject.music(song), RecommendationVote.LIKE, 2L)
        val prompt = BriefingAiPlanner.buildPrompt(listOf(
            NewsCard(data = NewsItemData.fromArticles(listOf(article.copy(title = "新科技", url = "https://www.ithome.com/2")))),
            MusicCard(data = song.copy(songTitle = "歌曲乙", songId = "456"))
        ), TimeSlot.AFTERNOON, 1797576300000, feedback)
        assertTrue(prompt.contains("科技报道"))
        assertTrue(prompt.contains("歌手甲"))
        assertTrue(prompt.contains("不喜欢"))
        assertTrue(prompt.contains("喜欢"))
        assertTrue(RecommendationFeedback.isDisliked(RecommendationSubject.news(article), feedback))
        assertFalse(RecommendationFeedback.isDisliked(RecommendationSubject.music(song), feedback))
    }
}
