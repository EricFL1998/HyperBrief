package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import java.time.Instant
import java.time.ZoneId

/**
 * LSPosed hook 从其它进程回传的原始数据快照。
 * 健康数据无法被普通应用直接读取，只能由运行在 com.mi.health 进程内的 hook
 * 读取官方组件渲染结果后回传，这里按 key 落盘供预排流水线使用。
 */
class HookDataCache(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveHealthWidget(raw: String?, providerKey: String = HealthProvider.XIAOMI.key): Boolean {
        if (raw.isNullOrBlank()) return false
        val snapshot = HealthWidgetParser.parse(raw, HealthProvider.fromKey(providerKey)) ?: return false
        val key = healthKey(providerKey)
        val changed = (snapshot.sleep != null && prefs.getString("${key}_sleep", null) != raw) ||
            (snapshot.rings != null && prefs.getString("${key}_activity", null) != raw)
        if (!changed) return false
        val editor = prefs.edit().putString(key, raw).putLong(KEY_HEALTH_WIDGET_TIME, System.currentTimeMillis())
        if (snapshot.sleep != null) {
            editor.putString("${key}_sleep", raw)
            if (snapshot.sleep.hasStages) editor.putString("${key}_stages", raw).putString("${key}_stages_date", java.time.LocalDate.now().toString())
        }
        if (snapshot.rings != null) editor.putString("${key}_activity", raw)
        editor.apply()
        return true
    }

    fun readHealthWidget(providerKey: String = HealthProvider.XIAOMI.key): String? =
        prefs.getString(healthKey(providerKey), null)
            ?: if (providerKey == HealthProvider.XIAOMI.key) {
                prefs.getString(KEY_HEALTH_WIDGET, null)
            } else {
                null
            }

    fun readHealthSnapshot(provider: HealthProvider): HealthSnapshot? {
        val key = healthKey(provider.key)
        val latest = HealthWidgetParser.parse(readHealthWidget(provider.key), provider)
        val summary = HealthWidgetParser.parse(prefs.getString("${key}_sleep", null), provider)?.sleep ?: latest?.sleep
        val stages = if (prefs.getString("${key}_stages_date", null) == java.time.LocalDate.now().toString())
            HealthWidgetParser.parse(prefs.getString("${key}_stages", null), provider)?.sleep else null
        val sleep = if (stages != null && (summary == null || summary.durationMinutes <= 0 || kotlin.math.abs(summary.durationMinutes - stages.durationMinutes) <= 5)) {
            stages.copy(score = summary?.score?.takeIf { it > 0 } ?: stages.score,
                restingHeartRate = summary?.restingHeartRate ?: stages.restingHeartRate)
        } else summary
        val rings = HealthWidgetParser.parse(prefs.getString("${key}_activity", null), provider)?.rings ?: latest?.rings
        return if (sleep != null || rings != null) HealthSnapshot(sleep, rings) else null
    }

    private fun healthKey(providerKey: String): String =
        if (providerKey == HealthProvider.XIAOMI.key) KEY_HEALTH_WIDGET else "${KEY_HEALTH_WIDGET}_$providerKey"

    fun saveWeather(raw: String?) {
        if (raw.isNullOrBlank()) return
        prefs.edit().putString(KEY_WEATHER, raw).apply()
    }

    fun readWeather(): String? = prefs.getString(KEY_WEATHER, null)

    fun saveMusicRecommendation(raw: String, now: Long = System.currentTimeMillis(), provider: MusicProvider = MusicProvider.QQ_MUSIC): Boolean {
        val songs = MusicRecommendationCodec.decodeList(raw, provider)
        val tag = songs.firstOrNull()?.tag ?: return false
        if (songs.any { it.tag != tag }) return false
        val key = musicKey(provider, tag)
        synchronized(prefs) {
            val previous = readMusicAt(key, now, provider)
            val combined = (songs + previous).distinctBy { it.songId }.take(10)
            if (previous == combined) return false
            val encoded = org.json.JSONArray(combined.map(MusicRecommendationCodec::encode)).toString()
            prefs.edit().putString(key, encoded).putLong("${key}_time", now).apply()
            return true
        }
    }

    fun readMusicRecommendation(provider: MusicProvider, now: Long = System.currentTimeMillis()): MusicRecommendData? =
        readMusicRecommendations(provider, now).firstOrNull()

    fun readMusicRecommendations(provider: MusicProvider, now: Long = System.currentTimeMillis()): List<MusicRecommendData> {
        val daily = readMusicAt(musicKey(provider, MusicRecommendationCodec.DAILY), now, provider)
        val guess = if (provider == MusicProvider.QQ_MUSIC) readMusicAt(musicKey(provider, MusicRecommendationCodec.GUESS), now, provider) else emptyList()
        return (daily + guess).distinctBy { it.songId }.take(10)
    }

    private fun readMusicAt(key: String, now: Long, provider: MusicProvider): List<MusicRecommendData> {
        val time = prefs.getLong("${key}_time", 0L)
        if (time <= 0L || time > now) return emptyList()
        val zone = ZoneId.systemDefault()
        if (Instant.ofEpochMilli(time).atZone(zone).toLocalDate() != Instant.ofEpochMilli(now).atZone(zone).toLocalDate()) return emptyList()
        return MusicRecommendationCodec.decodeList(prefs.getString(key, null), provider)
    }

    private fun musicKey(provider: MusicProvider, tag: String): String {
        val type = if (tag == MusicRecommendationCodec.DAILY) "daily" else "guess"
        return if (provider == MusicProvider.QQ_MUSIC) "music_$type" else "music_${provider.key}_$type"
    }

    companion object {
        const val PREFS_NAME = "hyperbrief_hook_cache"
        const val KEY_HEALTH_WIDGET = "health_widget"
        const val KEY_HEALTH_WIDGET_TIME = "health_widget_time"
        const val KEY_WEATHER = "weather"
    }
}
