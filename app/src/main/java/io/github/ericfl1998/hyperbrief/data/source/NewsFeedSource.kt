package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.util.Log
import io.github.ericfl1998.hyperbrief.data.model.NewsArticle
import io.github.ericfl1998.hyperbrief.data.model.NewsItemData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import java.io.StringReader
import java.net.URI
import java.net.URL
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.SAXParserFactory

internal data class NewsFeedDefinition(val key: String, val name: String, val url: String, val hosts: Set<String>)

data class NewsSourceOption(
    val key: String,
    val name: String,
    val url: String
)

internal object NewsFeedParser {
    private val compactDate = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss Z", Locale.US)

    fun parse(stream: InputStream, feed: NewsFeedDefinition, now: Long): List<NewsArticle> {
        val xml = stream.reader(Charsets.UTF_8).let { reader ->
            val buffer = CharArray(8192)
            buildString {
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    require(length + count <= 2 * 1024 * 1024) { "RSS document too large" }
                    append(buffer, 0, count)
                }
            }
        }
        require(!xml.contains("<!DOCTYPE", ignoreCase = true)) { "RSS document contains a DTD" }
        val articles = mutableListOf<NewsArticle>()
        val parser = SAXParserFactory.newInstance().newSAXParser()
        parser.parse(InputSource(StringReader(xml)), object : DefaultHandler() {
            override fun resolveEntity(publicId: String?, systemId: String?): InputSource = InputSource(StringReader(""))
            private var inItem = false
            private var field = ""
            private val text = StringBuilder()
            private var title = ""
            private var link = ""
            private var date = ""

            override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes?) {
                if (qName == "item") {
                    inItem = true; title = ""; link = ""; date = ""
                } else if (inItem && qName in setOf("title", "link", "pubDate")) {
                    field = qName; text.setLength(0)
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (field.isNotEmpty() && text.length < 4096) text.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                if (qName == field) {
                    when (field) {
                        "title" -> title = text.toString().trim()
                        "link" -> link = text.toString().trim()
                        "pubDate" -> date = text.toString().trim()
                    }
                    field = ""
                }
                if (qName != "item") return
                inItem = false
                if (articles.size >= 12 || title.isBlank()) return
                val time = parseDate(date) ?: return
                if (now - time !in 0..NewsAggregator.MAX_AGE) return
                val url = validLink(link, feed) ?: return
                articles.add(NewsArticle(title.take(250), feed.name, url, time))
            }
        })
        return articles
    }

    private fun parseDate(value: String): Long? {
        val normalized = value.replace(Regex("\\s+"), " ").trim()
        return listOf(DateTimeFormatter.RFC_1123_DATE_TIME, compactDate).firstNotNullOfOrNull { format ->
            runCatching { ZonedDateTime.parse(normalized, format).toInstant().toEpochMilli() }.getOrNull()
        }
    }

    private fun validLink(link: String, feed: NewsFeedDefinition): String? = runCatching {
        val normalized = link.replace("https://www.chinanews.com.cnhttps://www.chinanews.com.cn/", "https://www.chinanews.com.cn/")
        val uri = URI(normalized)
        normalized.takeIf { uri.scheme == "https" && uri.host in feed.hosts && uri.userInfo == null }
    }.getOrNull()
}

internal object NewsAggregator {
    const val MAX_AGE = 24 * 60 * 60_000L

    fun candidates(articles: List<NewsArticle>, now: Long): List<NewsArticle> {
        val unique = articles.filter { it.title.isNotBlank() && now - it.publishedAt in 0..MAX_AGE }
            .sortedByDescending { it.publishedAt }
            .distinctBy { it.title.lowercase(Locale.ROOT).replace(Regex("[\\p{P}\\s]+"), "") }
        val groups = unique.groupBy { it.source }.values.map { it.toMutableList() }
        return buildList {
            repeat(12) {
                groups.forEach { group -> if (group.isNotEmpty() && size < 16) add(group.removeAt(0)) }
            }
        }
    }

    fun encode(article: NewsArticle): JSONObject = JSONObject().put("title", article.title).put("source", article.source)
        .put("link", article.url).put("time", article.publishedAt)

    fun decode(array: JSONArray?): List<NewsArticle> = if (array == null) emptyList() else (0 until array.length()).mapNotNull { i ->
        val obj = array.optJSONObject(i) ?: return@mapNotNull null
        val title = obj.optString("title").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        NewsArticle(title, obj.optString("source"), obj.optString("link"), obj.optLong("time"))
    }
}

internal class NewsFeedSource(context: Context) {
    private val prefs = context.getSharedPreferences("hyperbrief_news_feed", Context.MODE_PRIVATE)

    fun enabledSourceKeys(): Set<String> = SOURCES.map { it.key }.filter(::isSourceEnabled).toSet()

    fun isSourceEnabled(key: String): Boolean = key !in prefs.getStringSet(KEY_DISABLED_SOURCES, emptySet()).orEmpty()

    fun setSourceEnabled(key: String, enabled: Boolean) {
        val current = prefs.getStringSet(KEY_DISABLED_SOURCES, emptySet()).orEmpty().toMutableSet()
        val changed = if (enabled) current.remove(key) else current.add(key)
        if (changed) {
            prefs.edit().putStringSet(KEY_DISABLED_SOURCES, current).apply()
            if (!enabled) {
                prefs.edit().remove("items_$key").remove("checked_$key").apply()
            }
        }
    }

    suspend fun read(now: Long, notifications: List<SuggestionEntry> = emptyList()): NewsItemData? = lock.withLock {
        val activeSources = SOURCES.filter { isSourceEnabled(it.key) }
        val feeds = coroutineScope {
            activeSources.map { feed -> async(Dispatchers.IO) { readFeed(feed, now) } }.map { it.await() }.flatten()
        }
        val notices = notifications.filter { it.category == SuggestionCategory.NEWS }.map { entry ->
            val source = NEWS_APPS[entry.packageName] ?: entry.packageName
            NewsArticle(entry.title.ifBlank { entry.body }, source, publishedAt = entry.timestamp)
        }
        val candidates = NewsAggregator.candidates(feeds + notices, now)
        candidates.takeIf { it.isNotEmpty() }?.let(NewsItemData::fromArticles)
    }

    private fun readFeed(feed: NewsFeedDefinition, now: Long): List<NewsArticle> {
        val last = prefs.getLong("checked_${feed.key}", 0L)
        if (now - last >= 60 * 60_000L || last > now) {
            prefs.edit().putLong("checked_${feed.key}", now).apply()
            runCatching {
                val connection = URL(feed.url).openConnection().apply {
                    connectTimeout = 4_000; readTimeout = 4_000
                    setRequestProperty("User-Agent", "HyperBrief/1.0 (RSS reader)")
                }
                val articles = connection.getInputStream().use { NewsFeedParser.parse(it, feed, now) }
                if (articles.isNotEmpty()) prefs.edit().putString("items_${feed.key}", JSONArray(articles.map(NewsAggregator::encode)).toString()).apply()
                Log.i("HyperBrief-News", "${feed.name}: ${articles.size} fresh articles")
            }.onFailure { Log.w("HyperBrief-News", "${feed.name} fetch failed", it) }
        }
        val raw = prefs.getString("items_${feed.key}", null) ?: return emptyList()
        return runCatching { NewsAggregator.decode(JSONArray(raw)) }.getOrDefault(emptyList())
    }

    companion object {
        fun options(): List<NewsSourceOption> = SOURCES.map { NewsSourceOption(it.key, it.name, it.url) }

        private const val KEY_DISABLED_SOURCES = "disabled_sources"
        private val lock = Mutex()
        private val SOURCES = listOf(
            NewsFeedDefinition("chinanews", "中国新闻网", "https://www.chinanews.com/rss/scroll-news.xml", setOf("www.chinanews.com.cn", "www.chinanews.com")),
            NewsFeedDefinition("ithome", "IT之家", "https://www.ithome.com/rss/", setOf("www.ithome.com", "m.ithome.com")),
            NewsFeedDefinition("36kr", "36氪", "https://www.36kr.com/feed", setOf("36kr.com", "www.36kr.com")),
            NewsFeedDefinition("solidot", "Solidot", "https://www.solidot.org/index.rss", setOf("www.solidot.org", "solidot.org")),
            NewsFeedDefinition("sspai", "少数派", "https://sspai.com/feed", setOf("sspai.com", "www.sspai.com")),
            NewsFeedDefinition("ifanr", "爱范儿", "https://www.ifanr.com/feed", setOf("www.ifanr.com", "ifanr.com")),
            NewsFeedDefinition("cnbeta", "cnBeta", "https://www.cnbeta.com.tw/backend.php", setOf("www.cnbeta.com.tw", "cnbeta.com.tw")),
            NewsFeedDefinition("nytimes", "纽约时报中文网", "https://cn.nytimes.com/rss/", setOf("cn.nytimes.com"))
        )
        val NEWS_APPS = mapOf("com.ss.android.article.news" to "今日头条", "com.tencent.news" to "腾讯新闻",
            "com.netease.newsreader.activity" to "网易新闻", "com.ifeng.news2" to "凤凰新闻",
            "com.miui.personalassistant" to "智能助理", "com.xiaomi.aicr" to "系统建议", "com.miui.voiceassist" to "超级小爱")
    }
}
