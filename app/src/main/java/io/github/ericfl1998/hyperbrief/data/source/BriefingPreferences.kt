package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.content.SharedPreferences

class BriefingPreferences(context: Context) {
    private val appContext: Context = context.applicationContext ?: context
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var alarmLinkageEnabled: Boolean
        get() = prefs.getBoolean(KEY_ALARM_LINKAGE, true)
        set(value) = prefs.edit().putBoolean(KEY_ALARM_LINKAGE, value).apply()

    var onboardingCompleted: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        set(value) = prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, value).apply()

    var rootGranted: Boolean
        get() = prefs.getBoolean(KEY_ROOT_GRANTED, false)
        set(value) = prefs.edit().putBoolean(KEY_ROOT_GRANTED, value).apply()

    /** 开启时使用端侧模型，关闭时由超级小爱云端 LLM 生成简报决策。 */
    var localModelEnabled: Boolean
        get() = prefs.getBoolean(KEY_LOCAL_MODEL_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_LOCAL_MODEL_ENABLED, value).apply()

    internal var localModelBackend: LocalModelBackend
        get() = LocalModelBackend.fromApi(prefs.getString(KEY_LOCAL_MODEL_BACKEND, LocalModelBackend.QWEN.api))
            .takeUnless { it == LocalModelBackend.XIAOAI } ?: LocalModelBackend.QWEN
        set(value) = prefs.edit().putString(KEY_LOCAL_MODEL_BACKEND, value.api).apply()

    var healthProvider: HealthProvider
        get() = HealthProvider.fromKey(prefs.getString(KEY_HEALTH_PROVIDER, null))
        set(value) = prefs.edit().putString(KEY_HEALTH_PROVIDER, value.key).apply()

    var musicProvider: MusicProvider
        get() = MusicProvider.fromKey(prefs.getString(KEY_MUSIC_PROVIDER, null))
        set(value) = prefs.edit().putString(KEY_MUSIC_PROVIDER, value.key).apply()

    /** 已启用的汽车数据 App，可多选；未设置时默认启用已安装的汽车 App。 */
    var carProviders: Set<CarProvider>
        get() {
            val saved = prefs.getStringSet(KEY_CAR_PROVIDERS, null)
                ?: return CarProvider.entries
                    .filter { provider -> ServiceProviderDetector.isInstalled(appContext, provider.packages) }
                    .toSet()
            return saved.mapNotNull { key -> CarProvider.entries.firstOrNull { it.key == key } }.toSet()
        }
        set(value) = prefs.edit().putStringSet(KEY_CAR_PROVIDERS, value.map { it.key }.toSet()).apply()

    var briefingNotificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_BRIEFING_NOTIFICATIONS, true)
        set(value) = prefs.edit().putBoolean(KEY_BRIEFING_NOTIFICATIONS, value).apply()

    var scheduleEnabled: Boolean
        get() = prefs.getBoolean(KEY_SCHEDULE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SCHEDULE_ENABLED, value).apply()

    /** 主页简报后台自动刷新间隔（分钟），默认 60 分钟；不影响各数据源的单独抓取与提醒。 */
    var homeRefreshIntervalMinutes: Int
        get() = storedRefreshMinutes().coerceIn(MIN_HOME_REFRESH_MINUTES, MAX_HOME_REFRESH_MINUTES)
        set(value) = prefs.edit()
            .putInt(KEY_HOME_REFRESH_INTERVAL_MINUTES, value.coerceIn(MIN_HOME_REFRESH_MINUTES, MAX_HOME_REFRESH_MINUTES))
            .remove(KEY_HOME_REFRESH_INTERVAL_HOURS)
            .apply()

    private fun storedRefreshMinutes(): Int {
        val minutes = prefs.getInt(KEY_HOME_REFRESH_INTERVAL_MINUTES, 0)
        if (minutes > 0) return minutes
        val legacyHours = prefs.getInt(KEY_HOME_REFRESH_INTERVAL_HOURS, 0)
        return if (legacyHours > 0) legacyHours * 60 else DEFAULT_HOME_REFRESH_MINUTES
    }

    var morningTime: String
        get() = prefs.getString(KEY_MORNING_TIME, "07:00") ?: "07:00"
        set(value) = prefs.edit().putString(KEY_MORNING_TIME, value).apply()

    var eveningTime: String
        get() = prefs.getString(KEY_EVENING_TIME, "17:30") ?: "17:30"
        set(value) = prefs.edit().putString(KEY_EVENING_TIME, value).apply()

    var nightTime: String
        get() = prefs.getString(KEY_NIGHT_TIME, "22:00") ?: "22:00"
        set(value) = prefs.edit().putString(KEY_NIGHT_TIME, value).apply()

    var reminderTimes: List<String>
        get() = normalizeReminderTimes(
            prefs.getString(KEY_REMINDER_TIMES, null)?.split(',') ?: listOf(morningTime, eveningTime, nightTime)
        )
        set(value) = prefs.edit().putString(KEY_REMINDER_TIMES, normalizeReminderTimes(value).joinToString(",")).apply()

    var voice: String
        get() = prefs.getString(KEY_VOICE, "茉莉") ?: "茉莉"
        set(value) = prefs.edit().putString(KEY_VOICE, value).apply()

    /** 小爱播报静音。LSPosed hook 会读取同一个键，实现跨进程静音。 */
    var voiceMuted: Boolean
        get() = prefs.getBoolean(KEY_VOICE_MUTED, false)
        set(value) = prefs.edit().putBoolean(KEY_VOICE_MUTED, value).apply()

    /** 待交给小爱 TTS 朗读的简报全文，由 voiceassist 进程的 hook 读取。 */
    var speechText: String
        get() = prefs.getString(KEY_SPEECH_TEXT, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SPEECH_TEXT, value).apply()

    /** 本次播报希望使用的小爱音色（hook 会尝试调用 TTS 实例的音色设置方法）。 */
    var speechVoice: String
        get() = prefs.getString(KEY_SPEECH_VOICE, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SPEECH_VOICE, value).apply()

    /** 每次请求播报自增，hook 用它判断是否有新的播报请求。 */
    var speechRequestId: Long
        get() = prefs.getLong(KEY_SPEECH_REQUEST_ID, 0L)
        set(value) = prefs.edit().putLong(KEY_SPEECH_REQUEST_ID, value).apply()

    /** 后台刷新时根据醒来时间算出的晨间建议时间，主线程只读这里，避免主线程查库。 */
    var suggestedMorningTime: String
        get() = prefs.getString(KEY_SUGGESTED_MORNING, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SUGGESTED_MORNING, value).apply()

    /** 非空时 hook 会把小爱即将播报的内容替换成这段文本（用于插播今日简报）。 */
    var speechOverride: String
        get() = prefs.getString(KEY_SPEECH_OVERRIDE, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SPEECH_OVERRIDE, value).apply()

    fun isCardVisible(cardType: String, default: Boolean = true): Boolean {
        return prefs.getBoolean(KEY_CARD_PREFIX + cardType, default)
    }

    fun setCardVisible(cardType: String, visible: Boolean) {
        prefs.edit().putBoolean(KEY_CARD_PREFIX + cardType, visible).apply()
    }

    companion object {
        const val PREFS_NAME = "hyperbrief_preferences"
        const val KEY_ALARM_LINKAGE = "alarm_linkage_enabled"
        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        const val KEY_ROOT_GRANTED = "root_granted"
        const val KEY_LOCAL_MODEL_ENABLED = "local_model_enabled"
        const val KEY_LOCAL_MODEL_BACKEND = "local_model_backend"
        const val KEY_HEALTH_PROVIDER = "health_provider"
        const val KEY_MUSIC_PROVIDER = "music_provider"
        const val KEY_CAR_PROVIDERS = "car_providers"
        const val KEY_SCHEDULE_ENABLED = "schedule_enabled"
        const val KEY_HOME_REFRESH_INTERVAL_HOURS = "home_refresh_interval_hours"
        const val KEY_HOME_REFRESH_INTERVAL_MINUTES = "home_refresh_interval_minutes"
        const val DEFAULT_HOME_REFRESH_MINUTES = 60
        const val MIN_HOME_REFRESH_MINUTES = 30
        const val MAX_HOME_REFRESH_MINUTES = 24 * 60
        const val KEY_BRIEFING_NOTIFICATIONS = "briefing_notifications_enabled"
        const val KEY_MORNING_TIME = "morning_time"
        const val KEY_EVENING_TIME = "evening_time"
        const val KEY_NIGHT_TIME = "night_time"
        const val KEY_REMINDER_TIMES = "reminder_times"
        const val KEY_VOICE = "xiaoai_voice"
        const val KEY_VOICE_MUTED = "voice_muted"
        const val KEY_SPEECH_OVERRIDE = "speech_override"
        const val KEY_SPEECH_TEXT = "speech_text"
        const val KEY_SPEECH_REQUEST_ID = "speech_request_id"
        const val KEY_SPEECH_VOICE = "speech_voice"
        const val KEY_SUGGESTED_MORNING = "suggested_morning_time"
        const val KEY_CARD_PREFIX = "card_visible_"

        const val CARD_RINGS = "rings"
        const val CARD_SLEEP = "sleep"
        const val CARD_WEATHER = "weather"
        const val CARD_COMMUTE = "commute"
        const val CARD_TRAVEL = "travel"
        const val CARD_MIJIA = "mijia"
        const val CARD_MUSIC = "music"
        const val CARD_NEWS = "news"
        const val CARD_EXPRESS = "express"
        const val CARD_DESTINATION_WEATHER = "destination_weather"
        const val CARD_CAR = "car"

        private fun normalizeReminderTimes(values: List<String>): List<String> = values
            .map { parseTimeOrDefault(it, -1) }
            .filter { it >= 0 }
            .distinct()
            .sorted()
            .map { "${(it / 60).toString().padStart(2, '0')}:${(it % 60).toString().padStart(2, '0')}" }

        fun parseTimeOrDefault(value: String, defaultMinutes: Int): Int {
            val parts = value.split(":")
            if (parts.size != 2) return defaultMinutes
            val hour = parts[0].toIntOrNull() ?: return defaultMinutes
            val minute = parts[1].toIntOrNull() ?: return defaultMinutes
            if (hour !in 0..23 || minute !in 0..59) return defaultMinutes
            return hour * 60 + minute
        }
    }
}
