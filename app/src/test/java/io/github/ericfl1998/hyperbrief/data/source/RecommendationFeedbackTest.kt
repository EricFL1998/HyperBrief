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

    @Test
    fun `usage records persist and build a shared preference profile`() {
        val usage = RecommendationFeedback.updateUsage(
            emptyList(), RecommendationSubject.music(song), RecommendationSignal.PLAY, 10L
        )
        val decoded = RecommendationFeedback.decodeUsage(RecommendationFeedback.encodeUsage(usage))
        assertEquals(1, decoded.size)
        assertEquals(RecommendationSignal.PLAY, decoded.single().signal)

        val votes = RecommendationFeedback.update(
            emptyList(), RecommendationSubject.news(article), RecommendationVote.LIKE, 20L
        )
        val profile = RecommendationFeedback.buildProfile(votes, decoded)
        assertTrue(profile.promptSummary.contains("播放"))
        assertTrue(profile.promptSummary.contains("歌曲甲"))
        assertTrue(profile.promptSummary.contains("IT之家"))
        assertTrue((profile.interestRates["music"] ?: 0.0) > 0.5)
        assertTrue((profile.interestRates["news"] ?: 0.0) > 0.5)
    }

    @Test
    fun `profile ranks similar sources above unrelated content`() {
        val profile = RecommendationFeedback.buildProfile(
            RecommendationFeedback.update(emptyList(), RecommendationSubject.news(article), RecommendationVote.LIKE, 1L),
            emptyList()
        )
        val similar = RecommendationSubject.news(NewsArticle("新的科技动态", "IT之家", "https://www.ithome.com/2"))
        val unrelated = RecommendationSubject.news(NewsArticle("体育赛事结果", "体育报", "https://sports.example/1"))
        assertTrue(profile.affinity(similar) > profile.affinity(unrelated))
    }

    @Test
    fun `model prompt includes the shared profile regardless of selected backend`() {
        val votes = RecommendationFeedback.update(
            emptyList(), RecommendationSubject.music(song), RecommendationVote.LIKE, 1L
        )
        val profile = RecommendationFeedback.buildProfile(votes, emptyList())
        val prompt = BriefingAiPlanner.buildPrompt(
            listOf(MusicCard(data = song.copy(songTitle = "歌曲乙", songId = "456"))),
            TimeSlot.AFTERNOON,
            1797576300000,
            votes,
            profile
        )
        assertTrue(prompt.contains("用户长期偏好画像"))
        assertTrue(prompt.contains("歌手甲"))
        assertTrue(prompt.contains(profile.promptSummary))
    }

    @Test
    fun `profile round trips through persistent storage format`() {
        val votes = RecommendationFeedback.update(emptyList(), RecommendationSubject.news(article), RecommendationVote.DISLIKE, 1L) +
            RecommendationFeedback.update(emptyList(), RecommendationSubject.music(song), RecommendationVote.LIKE, 2L)
        val usage = RecommendationFeedback.updateUsage(
            emptyList(), RecommendationSubject.music(song), RecommendationSignal.PLAY, 3L
        )
        val profile = RecommendationFeedback.buildProfile(votes, usage)
        val restored = RecommendationFeedback.decodeProfile(RecommendationFeedback.encodeProfile(profile))
        assertEquals(profile, restored)
    }

    @Test
    fun `disliked song becomes negative music artist and category preference`() {
        val votes = RecommendationFeedback.update(
            emptyList(), RecommendationSubject.music(song), RecommendationVote.DISLIKE, 1L
        )
        val profile = RecommendationFeedback.buildProfile(votes, emptyList())
        val artistKey = "歌手甲"
        assertTrue((profile.sourceScores[artistKey] ?: 0.0) < 0.0)
        assertTrue((profile.categoryScores["音乐"] ?: 0.0) < 0.0)
        assertTrue((profile.interestRates["music"] ?: 1.0) < 0.5)
        assertTrue(profile.promptSummary.contains("避开来源或作者"))
        assertTrue(profile.promptSummary.contains("点踩"))
    }

    @Test
    fun `nightly consolidation runs after the evening cutoff once per day`() {
        val zone = java.time.ZoneId.of("Asia/Shanghai")
        fun time(hour: Int, minute: Int): Long =
            java.time.LocalDateTime.of(2026, 12, 18, hour, minute).atZone(zone).toInstant().toEpochMilli()

        assertFalse(RecommendationFeedback.isNightlyConsolidationDue(0L, time(21, 59), zone))
        assertTrue(RecommendationFeedback.isNightlyConsolidationDue(0L, time(22, 0), zone))
        val consolidated = time(23, 30)
        assertFalse(RecommendationFeedback.isNightlyConsolidationDue(consolidated, time(23, 59), zone))
        assertTrue(
            RecommendationFeedback.isNightlyConsolidationDue(
                consolidated,
                java.time.LocalDateTime.of(2026, 12, 19, 22, 0).atZone(zone).toInstant().toEpochMilli(),
                zone
            )
        )
    }
}
