package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.NewsArticle
import io.github.ericfl1998.hyperbrief.data.model.NewsItemData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class NewsAggregationTest {
    private val now = Instant.parse("2026-12-18T06:45:00Z").toEpochMilli()

    @Test
    fun `multiple live sources are represented and duplicate headlines and stale items are removed`() {
        val items = listOf(
            NewsArticle("同一条新闻", "甲", "https://a.example/news/1", now - 1000),
            NewsArticle("同一条 新闻", "乙", "https://b.example/news/1", now - 2000),
            NewsArticle("甲的第二条报道", "甲", "https://a.example/news/2", now - 3000),
            NewsArticle("科技新闻", "乙", "https://b.example/news/2", now - 4000),
            NewsArticle("财经新闻", "丙", "https://c.example/news/3", now - 5000),
            NewsArticle("过期新闻", "丁", "https://d.example/news/4", now - 90_000_000)
        )
        val candidates = NewsAggregator.candidates(items, now)
        assertEquals(listOf("甲", "乙", "丙", "甲"), candidates.map { it.source })
        assertEquals(listOf("同一条新闻", "科技新闻", "财经新闻", "甲的第二条报道"), candidates.map { it.title })
        assertEquals(candidates, NewsItemData.fromArticles(candidates).items)
    }

    @Test
    fun `RSS parser accepts both dates and rejects links outside the source`() {
        val xml = """<rss version="2.0"><channel>
            <item><title>第一条</title><link>https://a.example/first</link><pubDate>Fri, 18 Dec 2026 14:20:00 +0800</pubDate></item>
            <item><title>第二条</title><link>https://a.example/second</link><pubDate>2026-12-18 14:10:00  +0800</pubDate></item>
            <item><title>错误链接</title><link>https://other.example/third</link><pubDate>Fri, 18 Dec 2026 14:21:00 +0800</pubDate></item>
            </channel></rss>"""
        val articles = NewsFeedParser.parse(xml.byteInputStream(), NewsFeedDefinition("test", "甲", "https://a.example/feed", setOf("a.example")), now)
        assertEquals(listOf("第一条", "第二条"), articles.map { it.title })
        assertTrue(articles.all { it.source == "甲" && it.publishedAt < now })
    }

    @Test(expected = IllegalArgumentException::class)
    fun `RSS rejects document type declarations before platform parsing`() {
        val xml = """<!DOCTYPE rss [<!ENTITY example "text">]><rss><channel/></rss>"""
        NewsFeedParser.parse(xml.byteInputStream(), NewsFeedDefinition("test", "甲", "https://a.example/feed", setOf("a.example")), now)
    }

    @Test
    fun `legacy news cache retains each headline's link and source`() {
        val old = NewsItemData(title = "原新闻", source = "原媒体", relatedHeadlines = listOf("另一条"), articleUrls = listOf("https://a.example/1", "https://a.example/2"))
        assertEquals(listOf("原媒体", "原媒体"), old.items.map { it.source })
        assertEquals(listOf("https://a.example/1", "https://a.example/2"), old.items.map { it.url })
    }
}
