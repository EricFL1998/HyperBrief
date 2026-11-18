package com.xiaomi.nowbrief.data.source

import android.content.Context
import android.content.SharedPreferences

class BriefingPreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var alarmLinkageEnabled: Boolean
        get() = prefs.getBoolean(KEY_ALARM_LINKAGE, true)
        set(value) = prefs.edit().putBoolean(KEY_ALARM_LINKAGE, value).apply()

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

    fun isCardVisible(cardType: String, default: Boolean = true): Boolean {
        return prefs.getBoolean(KEY_CARD_PREFIX + cardType, default)
    }

    fun setCardVisible(cardType: String, visible: Boolean) {
        prefs.edit().putBoolean(KEY_CARD_PREFIX + cardType, visible).apply()
    }

    companion object {
        const val PREFS_NAME = "nowbrief_preferences"
        const val KEY_ALARM_LINKAGE = "alarm_linkage_enabled"
        const val KEY_MORNING_TIME = "morning_time"
        const val KEY_EVENING_TIME = "evening_time"
        const val KEY_NIGHT_TIME = "night_time"
        const val KEY_VOICE = "xiaoai_voice"
        const val KEY_CARD_PREFIX = "card_visible_"

        const val CARD_RINGS = "rings"
        const val CARD_SLEEP = "sleep"
        const val CARD_WEATHER = "weather"
        const val CARD_COMMUTE = "commute"
        const val CARD_TRAVEL = "travel"
        const val CARD_MIJIA = "mijia"
        const val CARD_MUSIC = "music"
        const val CARD_NEWS = "news"
    }
}
