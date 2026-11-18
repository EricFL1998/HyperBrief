package com.xiaomi.nowbrief.data.source

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * 只读状态提供者：把「是否静音 / 待插播文本」暴露给 LSPosed hook。
 * hook 运行在 com.miui.voiceassist 进程，无法直接读本应用的私有 SharedPreferences，
 * 通过 ContentProvider 跨进程读取是最稳的方式；不暴露任何用户隐私数据。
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
        val cursor = MatrixCursor(arrayOf(COLUMN_MUTED, COLUMN_OVERRIDE))
        cursor.addRow(
            arrayOf(
                if (prefs.voiceMuted) "1" else "0",
                prefs.speechOverride
            )
        )
        return cursor
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/vnd.com.xiaomi.nowbrief.voice_state"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        const val AUTHORITY = "com.xiaomi.nowbrief.voice"
        const val PATH_STATE = "state"
        const val COLUMN_MUTED = "muted"
        const val COLUMN_OVERRIDE = "speech_override"
        val CONTENT_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_STATE")
    }
}
