package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import io.github.ericfl1998.hyperbrief.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val versionName: String,
    val releaseUrl: String,
    val notes: String = "",
    val publishedAt: String = ""
)

class UpdatePreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var lastCheckedAt: Long
        get() = prefs.getLong(KEY_LAST_CHECKED_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_CHECKED_AT, value).apply()

    var lastPromptedVersion: String
        get() = prefs.getString(KEY_LAST_PROMPTED_VERSION, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_LAST_PROMPTED_VERSION, value).apply()

    var lastPromptedAt: Long
        get() = prefs.getLong(KEY_LAST_PROMPTED_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_PROMPTED_AT, value).apply()

    fun shouldAutoCheck(now: Long, minIntervalMillis: Long = AUTO_CHECK_INTERVAL_MS): Boolean {
        val last = lastCheckedAt
        return last <= 0L || now < last || now - last >= minIntervalMillis
    }

    fun shouldShowReminder(info: UpdateInfo, now: Long): Boolean {
        if (InfoVersion.isNewer(info.versionName, currentVersion())) {
            val sameVersion = lastPromptedVersion == info.versionName
            return !sameVersion || now - lastPromptedAt >= REMINDER_INTERVAL_MS
        }
        return false
    }

    fun markPrompted(versionName: String, now: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putString(KEY_LAST_PROMPTED_VERSION, versionName)
            .putLong(KEY_LAST_PROMPTED_AT, now)
            .apply()
    }

    private fun currentVersion(): String = BuildConfig.VERSION_NAME

    companion object {
        const val PREFS_NAME = "hyperbrief_update"
        const val KEY_LAST_CHECKED_AT = "last_checked_at"
        const val KEY_LAST_PROMPTED_VERSION = "last_prompted_version"
        const val KEY_LAST_PROMPTED_AT = "last_prompted_at"
        const val AUTO_CHECK_INTERVAL_MS = 12 * 60 * 60_000L
        const val REMINDER_INTERVAL_MS = 24 * 60 * 60_000L
    }
}

internal object InfoVersion {
    fun isNewer(latest: String, current: String): Boolean = compare(latest, current) > 0

    fun compare(left: String, right: String): Int {
        val a = segments(left)
        val b = segments(right)
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val diff = (a.getOrNull(i) ?: 0).compareTo(b.getOrNull(i) ?: 0)
            if (diff != 0) return diff
        }
        return 0
    }

    fun normalize(versionName: String): String =
        versionName.trim().removePrefix("v").removePrefix("V").takeIf { it.isNotBlank() } ?: versionName.trim()

    private fun segments(value: String): List<Int> =
        normalize(value).split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
}

object UpdateChecker {
    const val RELEASES_PAGE = "https://github.com/EricFL1998/HyperBrief/releases"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/EricFL1998/HyperBrief/releases/latest"

    suspend fun checkLatest(currentVersion: String = BuildConfig.VERSION_NAME): Result<UpdateInfo?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = httpGet(LATEST_RELEASE_API)
                val json = JSONObject(raw)
                val tag = json.optString("tag_name").ifBlank { json.optString("name") }
                if (tag.isBlank()) return@runCatching null
                val version = InfoVersion.normalize(tag)
                val info = UpdateInfo(
                    versionName = version,
                    releaseUrl = json.optString("html_url").ifBlank { RELEASES_PAGE },
                    notes = json.optString("body", "").trim(),
                    publishedAt = json.optString("published_at", "")
                )
                info.takeIf { InfoVersion.isNewer(it.versionName, currentVersion) }
            }
        }

    fun parseLatestRelease(raw: String, currentVersion: String): UpdateInfo? = runCatching {
        val json = JSONObject(raw)
        val tag = json.optString("tag_name").ifBlank { json.optString("name") }
        if (tag.isBlank()) return null
        val version = InfoVersion.normalize(tag)
        UpdateInfo(
            versionName = version,
            releaseUrl = json.optString("html_url").ifBlank { RELEASES_PAGE },
            notes = json.optString("body", "").trim(),
            publishedAt = json.optString("published_at", "")
        ).takeIf { InfoVersion.isNewer(it.versionName, currentVersion) }
    }.getOrNull()

    private fun httpGet(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "HyperBrief/${BuildConfig.VERSION_NAME}")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) error("HTTP $code")
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
