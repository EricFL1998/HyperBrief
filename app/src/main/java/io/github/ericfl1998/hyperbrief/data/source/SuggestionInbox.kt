package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import io.github.ericfl1998.hyperbrief.data.model.CommuteData
import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import org.json.JSONArray
import org.json.JSONObject

enum class SuggestionCategory { DEVICE, COMMUTE, MUSIC, NEWS }

data class SuggestionEntry(
    val category: SuggestionCategory,
    val title: String,
    val body: String,
    val packageName: String,
    val timestamp: Long
)

/**
 * 小爱建议 / 米家 / 音乐 / 新闻 目前没有公开的读取接口，能拿到的官方数据是
 * 它们各自发出的通知（智能助理的焦点通知、米家的设备提醒等）。
 * 这里把通知文本收敛成一个统一收件箱，另外也支持外部（LSPosed hook、端侧 LLM）
 * 通过显式广播写入。
 */
object SuggestionClassifier {

    private val DEVICE_PACKAGES = setOf("com.xiaomi.smarthome", "com.xiaomi.mihome")
    private val MUSIC_PACKAGES = setOf("com.miui.player") + MusicProvider.entries.flatMap { it.packages }
    private val NEWS_PACKAGES = setOf(
        "com.ss.android.article.news",
        "com.tencent.news",
        "com.netease.newsreader.activity",
        "com.ifeng.news2",
        "com.tencent.reading"
    )

    private val COMMUTE_KEYWORDS = listOf("通勤", "路况", "拥堵", "缓行", "导航", "出行", "出发")
    private val DEVICE_KEYWORDS = listOf("设备", "空调", "灯", "扫地", "净化器", "窗帘", "电脑", "关闭", "开启", "插座")
    private val MUSIC_KEYWORDS = listOf("音乐", "歌曲", "歌单", "播放")
    private val NEWS_KEYWORDS = listOf("新闻", "要闻", "资讯", "热点")

    fun classify(packageName: String?, title: String?, body: String?): SuggestionCategory? {
        val pkg = packageName.orEmpty()
        val text = listOfNotNull(title, body).joinToString(" ")

        if (pkg in DEVICE_PACKAGES) return SuggestionCategory.DEVICE
        if (pkg in MUSIC_PACKAGES) return SuggestionCategory.MUSIC
        if (pkg in NEWS_PACKAGES) return SuggestionCategory.NEWS
        if (text.isBlank()) return null
        if (pkg !in setOf("", "com.miui.personalassistant", "com.xiaomi.aicr", "com.miui.voiceassist", "com.autonavi.minimap")) return null

        return when {
            COMMUTE_KEYWORDS.any { text.contains(it) } -> SuggestionCategory.COMMUTE
            DEVICE_KEYWORDS.any { text.contains(it) } -> SuggestionCategory.DEVICE
            MUSIC_KEYWORDS.any { text.contains(it) } -> SuggestionCategory.MUSIC
            NEWS_KEYWORDS.any { text.contains(it) } && pkg in setOf("", "com.miui.personalassistant", "com.xiaomi.aicr", "com.miui.voiceassist") -> SuggestionCategory.NEWS
            else -> null
        }
    }
}

/**
 * 从通知文本里抽通勤信息：`预计 28 分钟 · 西二旗大街-后厂村路 · 畅通`
 */
object CommuteSuggestionParser {

    private val DURATION_REGEX = Regex("(\\d{1,2})\\s*(?:小时|时)(?:\\s*(\\d{1,3})\\s*分钟)?|(\\d{1,3})\\s*分钟")

    private fun duration(text: String): Int? = DURATION_REGEX.findAll(text).firstNotNullOfOrNull { match ->
        val hours = match.groupValues[1].toIntOrNull() ?: 0
        val minutes = match.groupValues[2].toIntOrNull() ?: match.groupValues[3].toIntOrNull() ?: 0
        (hours * 60 + minutes).takeIf { it > 0 }
    }

    fun parse(title: String?, body: String?): CommuteData? {
        if (body?.trimStart()?.startsWith("{") == true) {
            return runCatching {
                val root = JSONObject(body)
                if (!root.optBoolean("result")) return null
                val data = root.optJSONObject("data") ?: return null
                val drive = data.optJSONObject("driveInfo") ?: return null
                val text = listOf(drive.optString("preTitle"), drive.optString("title"), drive.optString("subTitle")).joinToString(" ")
                val duration = duration(text) ?: return null
                val route = when (data.optString("direction")) {
                    "goHome" -> "公司 → 家"
                    "toCompany" -> "家 → 公司"
                    else -> "通勤路线"
                }
                val condition = listOf("拥堵", "缓行", "畅通").firstOrNull { it in text }.orEmpty()
                CommuteData(duration, route, condition, drive.optString("subTitle"))
            }.getOrNull()
        }
        val text = listOfNotNull(title, body).joinToString(" ").trim()
        if (text.isEmpty()) return null
        val duration = duration(text)

        val condition = when {
            text.contains("拥堵") -> "拥堵"
            text.contains("缓行") -> "缓行"
            text.contains("畅通") -> "畅通"
            else -> ""
        }

        val route = listOfNotNull(title, body)
            .firstOrNull { it.contains("·") }
            ?.split("·")
            ?.getOrNull(1)
            ?.trim()
            .orEmpty()

        if (duration == null && condition.isEmpty() && route.isEmpty()) return null

        return CommuteData(
            durationMinutes = duration ?: 0,
            routeName = route,
            condition = condition,
            suggestion = body.orEmpty().trim()
        )
    }
}

/**
 * 从通知文本里抽音乐推荐：`晨间精选 · 晨曦微风 - 轻快木吉他`
 */
object MusicSuggestionParser {

    fun parse(title: String?, body: String?): MusicRecommendData? {
        val text = body?.trim().takeUnless { it.isNullOrEmpty() } ?: title?.trim().orEmpty()
        if (text.isEmpty()) return null
        val core = text.substringAfterLast("·").trim().ifEmpty { text }
        val song = core.substringBefore("-").trim()
        val artist = core.substringAfter("-", "").trim()
        if (song.isEmpty()) return null
        return MusicRecommendData(songTitle = song, artist = artist, tag = title.orEmpty())
    }
}

class SuggestionInbox(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun put(entry: SuggestionEntry) = synchronized(prefs) {
        val entries = readAllLocked().toMutableList()
        entries.removeAll { it.category == entry.category && it.title == entry.title && it.body == entry.body }
        entries.add(0, entry)
        val trimmed = entries.take(MAX_ENTRIES)
        val array = JSONArray()
        trimmed.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("category", item.category.name)
                    put("title", item.title)
                    put("body", item.body)
                    put("packageName", item.packageName)
                    put("timestamp", item.timestamp)
                }
            )
        }
        prefs.edit().putString(KEY_ENTRIES, array.toString()).apply()
    }

    fun captureNotification(packageName: String?, title: String?, body: String?, nowMillis: Long = System.currentTimeMillis()) {
        val category = SuggestionClassifier.classify(packageName, title, body) ?: return
        if (title.isNullOrBlank() && body.isNullOrBlank()) return
        put(
            SuggestionEntry(
                category = category,
                title = title.orEmpty(),
                body = body.orEmpty(),
                packageName = packageName.orEmpty(),
                timestamp = nowMillis
            )
        )
    }

    fun latest(
        category: SuggestionCategory,
        maxAgeMillis: Long = DEFAULT_MAX_AGE,
        nowMillis: Long = System.currentTimeMillis(),
        preferredPackages: Set<String> = emptySet(),
    ): SuggestionEntry? = synchronized(prefs) {
        val candidates = readAllLocked()
            .filter { it.category == category && nowMillis - it.timestamp <= maxAgeMillis }
        if (preferredPackages.isEmpty()) return@synchronized candidates.maxByOrNull { it.timestamp }
        candidates.firstOrNull { it.packageName in preferredPackages }
            ?: candidates.maxByOrNull { it.timestamp }
    }

    fun readAll(): List<SuggestionEntry> = synchronized(prefs) {
        readAllLocked()
    }

    private fun readAllLocked(): List<SuggestionEntry> {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                val category = runCatching { SuggestionCategory.valueOf(obj.optString("category")) }.getOrNull()
                    ?: return@mapNotNull null
                SuggestionEntry(
                    category = category,
                    title = obj.optString("title"),
                    body = obj.optString("body"),
                    packageName = obj.optString("packageName"),
                    timestamp = obj.optLong("timestamp")
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun clear() = synchronized(prefs) {
        prefs.edit().remove(KEY_ENTRIES).apply()
    }

    companion object {
        const val PREFS_NAME = "hyperbrief_suggestion_inbox"
        const val KEY_ENTRIES = "entries"
        const val MAX_ENTRIES = 20
        const val DEFAULT_MAX_AGE = 6 * 60 * 60 * 1000L
    }
}
