package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import io.github.ericfl1998.hyperbrief.data.model.NewsArticle
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

internal enum class RecommendationVote(val label: String) {
    LIKE("喜欢"), DISLIKE("不喜欢")
}

internal enum class RecommendationSignal(val label: String, val weight: Double) {
    PLAY("播放", 1.5),
    READ("阅读", 1.0)
}

internal data class RecommendationSubject(val key: String, val category: String, val title: String, val source: String) {
    companion object {
        fun news(article: NewsArticle) = RecommendationSubject(
            "news:${article.url.ifBlank { "${article.source}:${article.title}" }}", "新闻", article.title, article.source
        )

        fun music(song: MusicRecommendData): RecommendationSubject {
            val artist = song.artist.ifBlank {
                if (" - " in song.songTitle) song.songTitle.substringAfterLast(" - ").trim() else ""
            }
            return RecommendationSubject(
                "music:${song.provider.key}:${song.songId.ifBlank { "${song.artist}:${song.songTitle}" }}",
                "音乐",
                song.songTitle,
                artist.ifBlank { song.provider.displayName }
            )
        }
    }
}

internal data class RecommendationRating(val subject: RecommendationSubject, val vote: RecommendationVote, val time: Long)

internal data class RecommendationUsage(
    val subject: RecommendationSubject,
    val signal: RecommendationSignal,
    val time: Long
)

internal data class PreferenceProfile(
    val categoryScores: Map<String, Double>,
    val sourceScores: Map<String, Double>,
    val topicScores: Map<String, Double>,
    val interestRates: Map<String, Double>,
    val promptSummary: String
) {
    fun affinity(subject: RecommendationSubject): Double {
        val category = categoryScores[subject.category] ?: 0.0
        val source = sourceScores[subject.source.trim().lowercase(Locale.ROOT)] ?: 0.0
        val topics = RecommendationFeedback.tokens(subject.title).sumOf { topicScores[it] ?: 0.0 }
            .coerceIn(-1.2, 1.2)
        return category * 0.6 + source + topics
    }

    companion object {
        val EMPTY = PreferenceProfile(
            emptyMap(), emptyMap(), emptyMap(), emptyMap(), "暂无历史偏好"
        )
    }
}

internal object RecommendationFeedback {
    private val STOPWORDS = setOf(
        "今天", "我们", "一个", "中国", "不是", "可以", "没有", "这个", "什么", "以及", "如何",
        "进行", "发布", "已经", "成为", "市场", "公司", "新闻", "报道", "消息", "用户", "国家"
    )

    fun update(history: List<RecommendationRating>, subject: RecommendationSubject, vote: RecommendationVote, now: Long): List<RecommendationRating> {
        val previous = history.firstOrNull { it.subject.key == subject.key }
        val remaining = history.filterNot { it.subject.key == subject.key }
        return if (previous?.vote == vote) remaining else (listOf(RecommendationRating(subject, vote, now)) + remaining).take(100)
    }

    fun updateUsage(
        history: List<RecommendationUsage>,
        subject: RecommendationSubject,
        signal: RecommendationSignal,
        now: Long
    ): List<RecommendationUsage> {
        val remaining = history.filterNot {
            it.subject.key == subject.key && it.signal == signal && now - it.time in 0 until 5 * 60_000L
        }
        return (listOf(RecommendationUsage(subject, signal, now)) + remaining).take(200)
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

    fun encodeUsage(history: List<RecommendationUsage>): String = JSONArray(history.map {
        JSONObject().put("key", it.subject.key).put("category", it.subject.category).put("title", it.subject.title)
            .put("source", it.subject.source).put("signal", it.signal.name).put("time", it.time)
    }).toString()

    fun decodeUsage(raw: String?): List<RecommendationUsage> = runCatching {
        val array = JSONArray(raw ?: "[]")
        (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val key = item.optString("key").takeIf(String::isNotBlank) ?: return@mapNotNull null
            val signal = RecommendationSignal.entries.firstOrNull { it.name == item.optString("signal") } ?: return@mapNotNull null
            RecommendationUsage(RecommendationSubject(key, item.optString("category"), item.optString("title"), item.optString("source")), signal, item.optLong("time"))
        }.take(200)
    }.getOrDefault(emptyList())

    fun promptHistory(history: List<RecommendationRating>): JSONArray {
        val recent = history.sortedByDescending { it.time }.groupBy { it.subject.category }
            .values.flatMap { it.take(6) }.sortedByDescending { it.time }
        return JSONArray(recent.map {
            JSONObject().put("category", it.subject.category).put("title", it.subject.title.take(100))
                .put("source", it.subject.source.take(60)).put("preference", it.vote.label)
        })
    }

    fun buildProfile(
        votes: List<RecommendationRating>,
        usage: List<RecommendationUsage>
    ): PreferenceProfile {
        if (votes.isEmpty() && usage.isEmpty()) return PreferenceProfile.EMPTY
        val categoryScores = mutableMapOf<String, Double>()
        val sourceScores = mutableMapOf<String, Double>()
        val topicScores = mutableMapOf<String, Double>()

        fun addSubject(subject: RecommendationSubject, weight: Double) {
            categoryScores[subject.category] = (categoryScores[subject.category] ?: 0.0) + weight
            val source = subject.source.trim().lowercase(Locale.ROOT)
            if (source.isNotBlank()) sourceScores[source] = (sourceScores[source] ?: 0.0) + weight
            tokens(subject.title).forEach { token ->
                topicScores[token] = (topicScores[token] ?: 0.0) + weight * 0.15
            }
        }

        votes.forEach { rating ->
            addSubject(rating.subject, if (rating.vote == RecommendationVote.LIKE) 3.0 else -4.0)
        }
        usage.forEach { record -> addSubject(record.subject, record.signal.weight) }

        val topTopics = topicScores.entries
            .filter { kotlin.math.abs(it.value) > 0.01 }
            .sortedByDescending { kotlin.math.abs(it.value) }
            .take(40)
            .associate { it.key to it.value.coerceIn(-2.0, 2.0) }

        val interestRates = categoryScores.mapNotNull { (category, score) ->
            val key = when (category) {
                "新闻" -> "news"
                "音乐" -> "music"
                else -> null
            } ?: return@mapNotNull null
            key to (0.5 + score.coerceIn(-4.0, 4.0) / 8.0).coerceIn(0.0, 1.0)
        }.toMap()

        val liked = votes.filter { it.vote == RecommendationVote.LIKE }.sortedByDescending { it.time }
        val disliked = votes.filter { it.vote == RecommendationVote.DISLIKE }.sortedByDescending { it.time }
        val recentUsage = usage.sortedByDescending { it.time }.distinctBy { it.subject.key }.take(6)
        val positiveSources = sourceScores.filterValues { it > 0.0 }.entries.sortedByDescending { it.value }.take(3).map { it.key }
        val negativeSources = sourceScores.filterValues { it < 0.0 }.entries.sortedBy { it.value }.take(3).map { it.key }
        val positiveTopics = topTopics.filterValues { it > 0.0 }.entries.sortedByDescending { it.value }.take(5).map { it.key }

        val parts = buildList {
            if (positiveSources.isNotEmpty()) add("偏好来源或作者=${positiveSources.joinToString(",")}")
            if (negativeSources.isNotEmpty()) add("避开来源或作者=${negativeSources.joinToString(",")}")
            if (positiveTopics.isNotEmpty()) add("偏好主题=${positiveTopics.joinToString(",")}")
            if (liked.isNotEmpty()) add("主动点赞=" + liked.take(4).joinToString("；") {
                "${it.subject.category}《${it.subject.title.take(26)}》(${it.subject.source.take(20)})"
            })
            if (disliked.isNotEmpty()) add("主动点踩=" + disliked.take(4).joinToString("；") {
                "${it.subject.category}《${it.subject.title.take(26)}》(${it.subject.source.take(20)})"
            })
            if (recentUsage.isNotEmpty()) add("使用记录=" + recentUsage.joinToString("；") {
                "${it.signal.label}${it.subject.category}《${it.subject.title.take(24)}》(${it.subject.source.take(18)})"
            })
        }
        return PreferenceProfile(
            categoryScores = categoryScores,
            sourceScores = sourceScores,
            topicScores = topTopics,
            interestRates = interestRates,
            promptSummary = parts.joinToString("；").ifBlank { "暂无历史偏好" }
        )
    }

    fun encodeProfile(profile: PreferenceProfile): String = JSONObject()
        .put("categories", scoreJson(profile.categoryScores))
        .put("sources", scoreJson(profile.sourceScores))
        .put("topics", scoreJson(profile.topicScores))
        .put("interests", scoreJson(profile.interestRates))
        .put("summary", profile.promptSummary)
        .toString()

    fun decodeProfile(raw: String?): PreferenceProfile? = runCatching {
        val obj = JSONObject(raw ?: return null)
        PreferenceProfile(
            categoryScores = obj.optJSONObject("categories").toScoreMap(),
            sourceScores = obj.optJSONObject("sources").toScoreMap(),
            topicScores = obj.optJSONObject("topics").toScoreMap(),
            interestRates = obj.optJSONObject("interests").toScoreMap(),
            promptSummary = obj.optString("summary").ifBlank { "暂无历史偏好" }
        )
    }.getOrNull()

    fun isNightlyConsolidationDue(
        lastConsolidatedAt: Long,
        now: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val hour = Instant.ofEpochMilli(now).atZone(zoneId).hour
        if (hour < NIGHTLY_CONSOLIDATION_HOUR) return false
        if (lastConsolidatedAt <= 0L) return true
        val lastDate = Instant.ofEpochMilli(lastConsolidatedAt).atZone(zoneId).toLocalDate()
        val nowDate = Instant.ofEpochMilli(now).atZone(zoneId).toLocalDate()
        return lastDate != nowDate
    }

    private fun scoreJson(scores: Map<String, Double>): JSONObject = JSONObject().apply {
        scores.forEach { (key, value) -> put(key, value) }
    }

    private fun JSONObject?.toScoreMap(): Map<String, Double> {
        val source = this ?: return emptyMap()
        val result = linkedMapOf<String, Double>()
        val keys = source.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            result[key] = source.optDouble(key, 0.0)
        }
        return result
    }

    internal fun tokens(text: String): Set<String> {
        val result = linkedSetOf<String>()
        Regex("[a-z0-9]{2,}|[\\u4e00-\\u9fff]{2,}").findAll(text.lowercase(Locale.ROOT)).forEach { match ->
            val token = match.value
            if (token.any { it.code > 127 }) {
                for (i in 0 until token.length - 1) {
                    val pair = token.substring(i, i + 2)
                    if (pair !in STOPWORDS) result += pair
                }
            } else if (token.length >= 3) {
                result += token
            }
        }
        return result
    }
}

internal class RecommendationFeedbackStore(context: Context) {
    private val prefs = context.getSharedPreferences("hyperbrief_recommendation_feedback", Context.MODE_PRIVATE)

    fun read(): List<RecommendationRating> = RecommendationFeedback.decode(prefs.getString("votes", null))

    fun readUsage(): List<RecommendationUsage> = RecommendationFeedback.decodeUsage(prefs.getString("usage", null))

    fun revision(): Int = (RecommendationFeedback.encode(read()) + RecommendationFeedback.encodeUsage(readUsage())).hashCode()

    fun consolidatedProfile(): PreferenceProfile? =
        RecommendationFeedback.decodeProfile(prefs.getString(KEY_PROFILE, null))

    /**
     * 推荐画像来自最近一次睡前整合结果；尚未整合过时才使用原始反馈作为回退。
     * 白天的新点赞/点踩先保存在 votes/usage 中，晚间整合后才变成长期偏好。
     */
    fun profile(): PreferenceProfile =
        consolidatedProfile() ?: RecommendationFeedback.buildProfile(read(), readUsage())

    fun consolidatePreferences(now: Long = System.currentTimeMillis()): PreferenceProfile = synchronized(prefs) {
        val profile = RecommendationFeedback.buildProfile(read(), readUsage())
        prefs.edit()
            .putString(KEY_PROFILE, RecommendationFeedback.encodeProfile(profile))
            .putLong(KEY_PROFILE_CONSOLIDATED_AT, now)
            .apply()
        profile
    }

    fun consolidateIfDue(now: Long = System.currentTimeMillis()): Boolean {
        val last = prefs.getLong(KEY_PROFILE_CONSOLIDATED_AT, 0L)
        if (!RecommendationFeedback.isNightlyConsolidationDue(last, now)) return false
        consolidatePreferences(now)
        return true
    }

    fun vote(subject: RecommendationSubject): RecommendationVote? = read().firstOrNull { it.subject.key == subject.key }?.vote

    fun toggle(subject: RecommendationSubject, vote: RecommendationVote): RecommendationVote? = synchronized(prefs) {
        val updated = RecommendationFeedback.update(read(), subject, vote, System.currentTimeMillis())
        val editor = prefs.edit().putString("votes", RecommendationFeedback.encode(updated))
        if (vote == RecommendationVote.DISLIKE) {
            val usage = readUsage().filterNot { it.subject.key == subject.key }
            editor.putString("usage", RecommendationFeedback.encodeUsage(usage))
        }
        editor.apply()
        updated.firstOrNull { it.subject.key == subject.key }?.vote
    }

    fun recordUsage(subject: RecommendationSubject, signal: RecommendationSignal) = synchronized(prefs) {
        val updated = RecommendationFeedback.updateUsage(readUsage(), subject, signal, System.currentTimeMillis())
        prefs.edit().putString("usage", RecommendationFeedback.encodeUsage(updated)).apply()
    }

    private companion object {
        const val KEY_PROFILE = "profile"
        const val KEY_PROFILE_CONSOLIDATED_AT = "profile_consolidated_at"
    }
}

internal const val NIGHTLY_CONSOLIDATION_HOUR = 22
