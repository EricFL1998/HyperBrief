package com.xiaomi.nowbrief.data.source

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle

/**
 * 只读状态 + 跨进程命令通道。
 *
 * - voiceassist 进程的 hook 通过 query 读取静音/插播/播报请求；
 * - aicr、高德、时钟进程的 hook 通过 call 把 HyperMind 建议、通勤数据、闹钟事件送回本应用。
 *
 * 不暴露任何用户隐私数据，只接收建议文本与刷新指令。
 */
class VoiceStateProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val context = context ?: return null
        val prefs = BriefingPreferences(context)
        val cursor = MatrixCursor(
            arrayOf(
                COLUMN_MUTED,
                COLUMN_OVERRIDE,
                COLUMN_REQUEST_ID,
                COLUMN_SPEECH_TEXT,
                COLUMN_VOICE
            )
        )
        cursor.addRow(
            arrayOf(
                if (prefs.voiceMuted) "1" else "0",
                prefs.speechOverride,
                prefs.speechRequestId.toString(),
                prefs.speechText,
                prefs.speechVoice
            )
        )
        return cursor
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val context = context ?: return null
        val now = System.currentTimeMillis()
        return when (method) {
            METHOD_ALARM_DISMISSED -> {
                if (!BriefingPreferences(context).alarmLinkageEnabled) {
                    result(accepted = false)
                } else {
                    AlarmRefreshTrigger.request(context)
                    result(accepted = true)
                }
            }
            METHOD_HYPERMIND -> {
                val text = arg.orEmpty().trim()
                if (text.isEmpty()) {
                    result(accepted = false)
                } else {
                    storeSuggestion(context, text, SOURCE_AICR, now)
                    result(accepted = true)
                }
            }
            METHOD_COMMUTE -> {
                val text = arg.orEmpty().trim()
                if (text.isEmpty()) {
                    result(accepted = false)
                } else {
                    storeSuggestion(context, text, SOURCE_AMAP, now, SuggestionCategory.COMMUTE)
                    result(accepted = true)
                }
            }
            else -> null
        }
    }

    private fun storeSuggestion(
        context: android.content.Context,
        text: String,
        source: String,
        now: Long,
        forcedCategory: SuggestionCategory? = null
    ) {
        val inbox = SuggestionInbox(context)
        val category = forcedCategory ?: when {
            MijiaSuggestionParser.parse(text, null) != null -> SuggestionCategory.DEVICE
            CommuteSuggestionParser.parse(null, text) != null -> SuggestionCategory.COMMUTE
            else -> SuggestionCategory.DEVICE
        }
        inbox.put(
            SuggestionEntry(
                category = category,
                title = text.take(80),
                body = text,
                packageName = source,
                timestamp = now
            )
        )
    }

    private fun result(accepted: Boolean): Bundle =
        Bundle().apply { putBoolean(EXTRA_ACCEPTED, accepted) }

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/vnd.com.xiaomi.nowbrief.voice_state"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        const val AUTHORITY = "com.xiaomi.nowbrief.voice"
        const val PATH_STATE = "state"
        const val COLUMN_MUTED = "muted"
        const val COLUMN_OVERRIDE = "speech_override"
        const val COLUMN_REQUEST_ID = "request_id"
        const val COLUMN_SPEECH_TEXT = "speech_text"
        const val COLUMN_VOICE = "voice"

        const val METHOD_ALARM_DISMISSED = "alarm_dismissed"
        const val METHOD_HYPERMIND = "hypermind"
        const val METHOD_COMMUTE = "commute"
        const val EXTRA_ACCEPTED = "accepted"

        const val SOURCE_AICR = "com.xiaomi.aicr"
        const val SOURCE_AMAP = "com.autonavi.minimap"

        val CONTENT_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_STATE")
    }
}
