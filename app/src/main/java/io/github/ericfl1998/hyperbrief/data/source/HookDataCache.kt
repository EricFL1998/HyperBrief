package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import io.github.ericfl1998.hyperbrief.data.model.CommuteData
import io.github.ericfl1998.hyperbrief.data.model.ExpressParcel
import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import io.github.ericfl1998.hyperbrief.data.model.WorkoutRecord
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class CommuteRouteSnapshot(
    val routeKey: String,
    val originName: String,
    val destinationName: String,
    val durationMinutes: Int,
    val condition: String,
    val suggestion: String,
    val updatedAt: Long,
) {
    fun toCommuteData(): CommuteData = CommuteData(
        durationMinutes = durationMinutes,
        routeName = "家 → ${destinationName.take(18)}",
        condition = condition,
        suggestion = suggestion
    )
}

/**
 * LSPosed hook 从其它进程回传的原始数据快照。
 * 健康数据无法被普通应用直接读取，只能由运行在 com.mi.health 进程内的 hook
 * 读取官方组件渲染结果后回传，这里按 key 落盘供预排流水线使用。
 */
class HookDataCache(context: Context) {
    private val appContext = context
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveHealthWidget(raw: String?, providerKey: String = HealthProvider.XIAOMI.key): Boolean {
        if (raw.isNullOrBlank()) return false
        val snapshot = HealthWidgetParser.parse(raw, HealthProvider.fromKey(providerKey)) ?: return false
        val key = healthKey(providerKey)
        val now = System.currentTimeMillis()
        val changed = (snapshot.sleep != null && prefs.getString("${key}_sleep", null) != raw) ||
            (snapshot.rings != null && prefs.getString("${key}_activity", null) != raw) ||
            (snapshot.stress != null && prefs.getString("${key}_stress", null) != raw)
        if (!changed) return false
        val editor = prefs.edit().putLong(KEY_HEALTH_WIDGET_TIME, now)
        if (snapshot.sleep != null) {
            editor.putString(key, raw)
            editor.putString("${key}_sleep", raw)
            if (snapshot.sleep.hasStages) editor.putString("${key}_stages", raw).putString("${key}_stages_date", java.time.LocalDate.now().toString())
        }
        if (snapshot.rings != null) {
            editor.putString(key, raw)
            editor.putString("${key}_activity", raw)
        }
        if (snapshot.stress != null) {
            editor.putString("${key}_stress", raw)
            editor.putLong("${key}_stress_time", now)
        }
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
        val now = System.currentTimeMillis()
        val stressRaw = prefs.getString("${key}_stress", null)
        val stressTime = prefs.getLong("${key}_stress_time", 0L)
        val stress = if (stressRaw != null && stressTime > 0L && sameLocalDate(stressTime, now)) {
            HealthWidgetParser.parse(stressRaw, provider)?.stress ?: HealthWidgetParser.extractStress(stressRaw)
        } else latest?.stress?.takeIf { stressRaw == null }
        return if (sleep != null || rings != null || stress != null) HealthSnapshot(sleep, rings, stress) else null
    }

    fun saveWorkout(raw: String?, providerKey: String = HealthProvider.XIAOMI.key, now: Long = System.currentTimeMillis()): Boolean {
        if (raw.isNullOrBlank()) return false
        val provider = HealthProvider.fromKey(providerKey)
        val record = WorkoutRecordCodec.decode(raw, provider) ?: return false
        val key = workoutKey(providerKey)
        val existing = WorkoutRecordCodec.decode(prefs.getString(key, null), provider)
        if (existing != null && record.startTime < existing.startTime) return false
        val encoded = WorkoutRecordCodec.encode(record)
        if (prefs.getString(key, null) == encoded) return false
        prefs.edit().putString(key, encoded).putLong("${key}_time", now).apply()
        return true
    }

    fun readWorkout(
        providerKey: String = HealthProvider.XIAOMI.key,
        now: Long = System.currentTimeMillis(),
        maxAgeMillis: Long = WORKOUT_MAX_AGE
    ): WorkoutRecord? {
        val key = workoutKey(providerKey)
        val savedAt = prefs.getLong("${key}_time", 0L)
        if (savedAt <= 0L || now < savedAt || now - savedAt > maxAgeMillis) return null
        return WorkoutRecordCodec.decode(prefs.getString(key, null), HealthProvider.fromKey(providerKey))
    }

    private fun workoutKey(providerKey: String): String =
        if (providerKey == HealthProvider.XIAOMI.key) KEY_HEALTH_WORKOUT else "${KEY_HEALTH_WORKOUT}_$providerKey"

    private fun sameLocalDate(first: Long, second: Long): Boolean {
        val zone = ZoneId.systemDefault()
        return Instant.ofEpochMilli(first).atZone(zone).toLocalDate() == Instant.ofEpochMilli(second).atZone(zone).toLocalDate()
    }

    private fun healthKey(providerKey: String): String =
        if (providerKey == HealthProvider.XIAOMI.key) KEY_HEALTH_WIDGET else "${KEY_HEALTH_WIDGET}_$providerKey"

    fun saveCommuteRoute(raw: String, now: Long = System.currentTimeMillis()): Boolean {
        return runCatching {
            val payload = JSONObject(raw)
            val routeKey = payload.optString("routeKey").trim()
            val duration = payload.optInt("durationMinutes")
            if (routeKey.isBlank() || duration <= 0) return false
            val routes = routePrefs()
            routes.put(routeKey, payload.apply { put("updatedAt", now) })
            val keys = routes.keys().asSequence().toList()
                .sortedBy { routes.optJSONObject(it)?.optLong("updatedAt", 0L) ?: 0L }
            if (keys.size > 12) keys.take(keys.size - 12).forEach { routes.remove(it) }
            routePreferences.edit().putString(KEY_COMMUTE_ROUTES, routes.toString()).apply()
            true
        }.getOrDefault(false)
    }

    fun readCommuteRoute(
        routeKey: String,
        now: Long = System.currentTimeMillis(),
        maxAgeMillis: Long = COMMUTE_ROUTE_MAX_AGE
    ): CommuteRouteSnapshot? {
        if (routeKey.isBlank()) return null
        return runCatching {
            val entry = routePrefs().optJSONObject(routeKey) ?: return null
            val updatedAt = entry.optLong("updatedAt", 0L)
            if (updatedAt <= 0L || now < updatedAt || now - updatedAt > maxAgeMillis) return null
            CommuteRouteSnapshot(
                routeKey = routeKey,
                originName = entry.optString("originName"),
                destinationName = entry.optString("destinationName"),
                durationMinutes = entry.optInt("durationMinutes"),
                condition = entry.optString("condition"),
                suggestion = entry.optString("suggestion"),
                updatedAt = updatedAt
            ).takeIf { it.durationMinutes > 0 }
        }.getOrNull()
    }

    fun saveExpress(raw: String, now: Long = System.currentTimeMillis()): Boolean {
        val parcels = ExpressSnapshotCodec.decode(raw)
        if (parcels.isEmpty()) return false
        val normalized = ExpressSnapshotCodec.encode(parcels)
        val changed = prefs.getString(KEY_EXPRESS, null) != normalized
        prefs.edit()
            .putString(KEY_EXPRESS, normalized)
            .putLong(KEY_EXPRESS_TIME, now)
            .apply()
        return changed
    }

    fun readExpress(
        now: Long = System.currentTimeMillis(),
        maxAgeMillis: Long = EXPRESS_MAX_AGE
    ): List<ExpressParcel> {
        val savedAt = prefs.getLong(KEY_EXPRESS_TIME, 0L)
        if (savedAt <= 0L || now < savedAt || now - savedAt > maxAgeMillis) return emptyList()
        return ExpressSnapshotCodec.decode(prefs.getString(KEY_EXPRESS, null))
    }

    private fun routePrefs(): JSONObject =
        runCatching { JSONObject(routePreferences.getString(KEY_COMMUTE_ROUTES, "{}")) }.getOrElse { JSONObject() }

    private val routePreferences get() = appContext.getSharedPreferences(ROUTE_PREFS_NAME, Context.MODE_PRIVATE)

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
        if (provider == MusicProvider.SODA) {
            readSodaMusicFile()?.takeIf { it.isNotEmpty() }?.let { return it }
        }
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

    private fun readSodaMusicFile(): List<MusicRecommendData>? {
        val path = "/data/user/0/${SodaMusicCache.PACKAGE}/cache/${SodaMusicCache.FILE_NAME}"
        val raw = RootFileAccess.readText(path, 512 * 1024) ?: return null
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (obj.optString("day") != LocalDate.now().toString()) return null
        val array = obj.optJSONArray("songs") ?: return null
        return MusicRecommendationCodec.decodeList(array.toString(), MusicProvider.SODA)
    }

    private fun musicKey(provider: MusicProvider, tag: String): String {
        val type = if (tag == MusicRecommendationCodec.DAILY) "daily" else "guess"
        return if (provider == MusicProvider.QQ_MUSIC) "music_$type" else "music_${provider.key}_$type"
    }

    companion object {
        const val PREFS_NAME = "hyperbrief_hook_cache"
        const val KEY_HEALTH_WIDGET = "health_widget"
        const val KEY_HEALTH_WIDGET_TIME = "health_widget_time"
        const val KEY_HEALTH_WORKOUT = "health_workout"
        const val WORKOUT_MAX_AGE = 30 * 24 * 60 * 60_000L
        const val KEY_EXPRESS = "express_snapshot"
        const val KEY_EXPRESS_TIME = "express_snapshot_time"
        const val EXPRESS_MAX_AGE = 24 * 60 * 60_000L
        const val ROUTE_PREFS_NAME = "hyperbrief_commute_routes"
        const val KEY_COMMUTE_ROUTES = "routes"
        const val COMMUTE_ROUTE_MAX_AGE = 30 * 60_000L
    }
}
