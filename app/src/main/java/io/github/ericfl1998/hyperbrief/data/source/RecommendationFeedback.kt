package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import io.github.ericfl1998.hyperbrief.data.model.NewsArticle
import org.json.JSONArray
import org.json.JSONObject

internal enum class RecommendationVote(val label: String) {
    LIKE("喜欢"), DISLIKE("不喜欢")
}

internal data class RecommendationSubject(val key: String, val category: String, val title: String, val source: String) {
    companion object {
        fun news(article: NewsArticle) = RecommendationSubject(
            "news:${article.url.ifBlank { "${article.source}:${article.title}" }}", "新闻", article.title, article.source
        )

        fun music(song: MusicRecommendData) = RecommendationSubject(
            "music:${song.provider.key}:${song.songId.ifBlank { "${song.artist}:${song.songTitle}" }}", "音乐", song.songTitle,
            song.artist.ifBlank { song.provider.displayName }
        )
    }
}

internal data class RecommendationRating(val subject: RecommendationSubject, val vote: RecommendationVote, val time: Long)

internal object RecommendationFeedback {
    fun update(history: List<RecommendationRating>, subject: RecommendationSubject, vote: RecommendationVote, now: Long): List<RecommendationRating> {
        val previous = history.firstOrNull { it.subject.key == subject.key }
        val remaining = history.filterNot { it.subject.key == subject.key }
        return if (previous?.vote == vote) remaining else (listOf(RecommendationRating(subject, vote, now)) + remaining).take(100)
    }

    fun isDisliked(subject: RecommendationSubject, history: List<RecommendationRating>): Boolean =
        history.any { it.subject.key == subject.key && it.vote == RecommendationVote.DISLIKE }

    fun encode(history: List<RecommendationRating>): String = JSONArray(history.map {
        JSONObject().put("key", it.subject.key).put("category", it.subject.category).put("title", it.subject.title)
            .put("source", it.subject.source).put("vote", it.vote.name).put("time", it.time)
    }).toString()

    fun decode(raw: String?): List<RecommendationRating> = runCatching {
        val array = JSONArray(raw ?: "[]")
        (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val key = item.optString("key").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val vote = RecommendationVote.entries.firstOrNull { it.name == item.optString("vote") } ?: return@mapNotNull null
            RecommendationRating(RecommendationSubject(key, item.optString("category"), item.optString("title"), item.optString("source")), vote, item.optLong("time"))
        }.distinctBy { it.subject.key }.take(100)
    }.getOrDefault(emptyList())

    fun promptHistory(history: List<RecommendationRating>): JSONArray {
        val recent = history.sortedByDescending { it.time }.groupBy { it.subject.category }
            .values.flatMap { it.take(6) }.sortedByDescending { it.time }
        return JSONArray(recent.map {
            JSONObject().put("category", it.subject.category).put("title", it.subject.title.take(100))
                .put("source", it.subject.source.take(60)).put("preference", it.vote.label)
        })
    }
}

internal class RecommendationFeedbackStore(context: Context) {
    private val prefs = context.getSharedPreferences("hyperbrief_recommendation_feedback", Context.MODE_PRIVATE)

    fun read(): List<RecommendationRating> = RecommendationFeedback.decode(prefs.getString("votes", null))

    fun vote(subject: RecommendationSubject): RecommendationVote? = read().firstOrNull { it.subject.key == subject.key }?.vote

    fun toggle(subject: RecommendationSubject, vote: RecommendationVote): RecommendationVote? = synchronized(prefs) {
        val updated = RecommendationFeedback.update(read(), subject, vote, System.currentTimeMillis())
        prefs.edit().putString("votes", RecommendationFeedback.encode(updated)).apply()
        updated.firstOrNull { it.subject.key == subject.key }?.vote
    }
}
