package com.xiaomi.nowbrief.data.source

import android.content.Context
import android.content.SharedPreferences

class BriefingPreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var alarmLinkageEnabled: Boolean
        get() = prefs.getBoolean(KEY_ALARM_LINKAGE, true)
        set(value) = prefs.edit().putBoolean(KEY_ALARM_LINKAGE, value).apply()

    var scheduleEnabled: Boolean
        get() = prefs.getBoolean(KEY_SCHEDULE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SCHEDULE_ENABLED, value).apply()

    var morningTime: String
        get() = prefs.getString(KEY_MORNING_TIME, "07:00") ?: "07:00"
        set(value) = prefs.edit().putString(KEY_MORNING_TIME, value).apply()

    var eveningTime: String
        get() = prefs.getString(KEY_EVENING_TIME, "17:30") ?: "17:30"
        set(value) = prefs.edit().putString(KEY_EVENING_TIME, value).apply()

    var nightTime: String
        get() = prefs.getString(KEY_NIGHT_TIME, "22:00") ?: "22:00"
        set(value) = prefs.edit().putString(KEY_NIGHT_TIME, value).apply()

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
        const val PREFS_NAME = "nowbrief_preferences"
        const val KEY_ALARM_LINKAGE = "alarm_linkage_enabled"
        const val KEY_SCHEDULE_ENABLED = "schedule_enabled"
        const val KEY_MORNING_TIME = "morning_time"
        const val KEY_EVENING_TIME = "evening_time"
        const val KEY_NIGHT_TIME = "night_time"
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
