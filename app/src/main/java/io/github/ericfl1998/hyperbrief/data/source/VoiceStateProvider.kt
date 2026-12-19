package io.github.ericfl1998.hyperbrief.data.source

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
 * 仅向对应的宿主应用提供播报与推理请求，并接收来自指定数据源的回传。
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
        if (uri.path == "/$PATH_MUSIC") return null
        if (uri.path == "/$PATH_LOCAL_MODEL") {
            val modelPrefs = context.getSharedPreferences(MODEL_PREFS, android.content.Context.MODE_PRIVATE)
            val backend = LocalModelBackend.fromApi(modelPrefs.getString(COLUMN_MODEL_BACKEND, null))
            if (callingPackage != context.packageName && (callingPackage != backend.packageName ||
                    BriefingPreferences(context).localModelEnabled != (backend != LocalModelBackend.XIAOAI))) return null
            return localModelCursor(context)
        }
        if (uri.path != "/$PATH_STATE" ||
            (callingPackage != context.packageName && callingPackage != LocalModelBackend.XIAOAI.packageName)) return null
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

    private fun localModelCursor(context: android.content.Context): Cursor {
        val prefs = context.getSharedPreferences(MODEL_PREFS, android.content.Context.MODE_PRIVATE)
        val cursor = MatrixCursor(
            arrayOf(
                COLUMN_MODEL_REQUEST_ID,
                COLUMN_MODEL_PROMPT,
                COLUMN_MODEL_RESULT,
                COLUMN_MODEL_ERROR,
                COLUMN_MODEL_STATUS,
                COLUMN_MODEL_BACKEND,
                COLUMN_MODEL_DEADLINE,
                COLUMN_MODEL_RESULT_BACKEND,
            )
        )
        cursor.addRow(
            arrayOf(
                prefs.getString(KEY_MODEL_REQUEST_ID, "").orEmpty(),
                prefs.getString(KEY_MODEL_PROMPT, "").orEmpty(),
                prefs.getString(KEY_MODEL_RESULT, "").orEmpty(),
                prefs.getString(KEY_MODEL_ERROR, "").orEmpty(),
                prefs.getString(KEY_MODEL_STATUS, STATUS_MODEL_IDLE).orEmpty(),
                prefs.getString(COLUMN_MODEL_BACKEND, LocalModelBackend.QWEN.api).orEmpty(),
                prefs.getLong(COLUMN_MODEL_DEADLINE, 0L).toString(),
                prefs.getString(COLUMN_MODEL_RESULT_BACKEND, "").orEmpty(),
            )
        )
        return cursor
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val context = context ?: return null
        val now = System.currentTimeMillis()
        return when (method) {
            METHOD_ALARM_DISMISSED -> {
                if (callingPackage != "com.android.deskclock" || !BriefingPreferences(context).alarmLinkageEnabled) {
                    result(accepted = false)
                } else {
                    AlarmRefreshTrigger.request(context)
                    result(accepted = true)
                }
            }
            METHOD_HYPERMIND -> {
                val text = arg.orEmpty().trim()
                if (callingPackage != SOURCE_AICR || text.isEmpty()) {
                    result(accepted = false)
                } else {
                    storeSuggestion(context, text, SOURCE_AICR, now)
                    AlarmRefreshTrigger.request(context, notify = false)
                    result(accepted = true)
                }
            }
            METHOD_HEALTH_WIDGET -> {
                val raw = arg.orEmpty().trim()
                val providerKey = extras?.getString(EXTRA_PROVIDER_KEY, HealthProvider.XIAOMI.key)
                    ?: HealthProvider.XIAOMI.key
                val provider = HealthProvider.entries.firstOrNull { it.key == providerKey }
                if (provider == null || callingPackage !in provider.packages || raw.isEmpty()) {
                    result(accepted = false)
                } else {
                    val changed = HookDataCache(context).saveHealthWidget(raw, providerKey)
                    if (changed && BriefingPreferences(context).healthProvider.key == providerKey) {
                        AlarmRefreshTrigger.request(context, notify = false)
                    }
                    result(accepted = true)
                }
            }
            METHOD_HEALTH_WORKOUT -> {
                val raw = arg.orEmpty().trim()
                val provider = HealthProvider.entries.firstOrNull { callingPackage in it.packages }
                if (provider == null || raw.isEmpty()) {
                    result(accepted = false)
                } else {
                    val changed = runCatching { HookDataCache(context).saveWorkout(raw, provider.key, now) }.getOrDefault(false)
                    if (changed) AlarmRefreshTrigger.request(context, notify = false)
                    result(accepted = true)
                }
            }
            METHOD_EXPRESS -> {
                if (callingPackage != "com.miui.personalassistant" || arg.isNullOrBlank()) {
                    result(accepted = false)
                } else {
                    val changed = runCatching { HookDataCache(context).saveExpress(arg) }.getOrDefault(false)
                    if (changed) AlarmRefreshTrigger.request(context, notify = false)
                    result(accepted = true)
                }
            }
            METHOD_COMMUTE_ROUTE -> {
                if (callingPackage != AmapRouteContract.PACKAGE || arg.isNullOrBlank()) {
                    result(accepted = false)
                } else {
                    val saved = runCatching { HookDataCache(context).saveCommuteRoute(arg) }.getOrDefault(false)
                    if (saved) AlarmRefreshTrigger.request(context, notify = false)
                    result(accepted = saved)
                }
            }
            METHOD_MUSIC_RECOMMENDATION -> {
                val raw = arg.orEmpty()
                val provider = MusicProvider.entries.firstOrNull { callingPackage in it.packages }
                if (provider == null || MusicRecommendationCodec.decodeList(raw, provider).isEmpty()) {
                    result(accepted = false)
                } else {
                    val changed = HookDataCache(context).saveMusicRecommendation(raw, now, provider)
                    if (changed && BriefingPreferences(context).musicProvider == provider) {
                        AlarmRefreshTrigger.request(context, notify = false)
                    }
                    result(accepted = true)
                }
            }
            METHOD_LOCAL_MODEL_REQUEST -> {
                val prompt = arg.orEmpty().trim()
                val requestId = extras?.getString(EXTRA_MODEL_REQUEST_ID).orEmpty()
                val backend = LocalModelBackend.fromApi(extras?.getString(EXTRA_MODEL_BACKEND))
                if (callingPackage != context.packageName || prompt.isEmpty() || requestId.isEmpty() ||
                    BriefingPreferences(context).localModelEnabled != (backend != LocalModelBackend.XIAOAI)) {
                    result(accepted = false)
                } else {
                    context.getSharedPreferences(MODEL_PREFS, android.content.Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_MODEL_REQUEST_ID, requestId)
                        .putString(KEY_MODEL_PROMPT, prompt)
                        .putString(KEY_MODEL_RESULT, "")
                        .putString(KEY_MODEL_ERROR, "")
                        .putString(KEY_MODEL_STATUS, STATUS_MODEL_PENDING)
                        .putString(COLUMN_MODEL_BACKEND, backend.api)
                        .putLong(COLUMN_MODEL_DEADLINE, extras?.getLong(EXTRA_MODEL_DEADLINE, now + 45_000L) ?: (now + 45_000L))
                        .putString(COLUMN_MODEL_RESULT_BACKEND, "")
                        .apply()
                    notifyModelChange(context)
                    Bundle().apply {
                        putBoolean(EXTRA_ACCEPTED, true)
                        putString(EXTRA_MODEL_REQUEST_ID, requestId)
                    }
                }
            }
            METHOD_LOCAL_MODEL_RESPONSE -> {
                val requestId = arg.orEmpty()
                val prefs = context.getSharedPreferences(MODEL_PREFS, android.content.Context.MODE_PRIVATE)
                val currentId = prefs.getString(KEY_MODEL_REQUEST_ID, "").orEmpty()
                val backend = LocalModelBackend.fromApi(prefs.getString(COLUMN_MODEL_BACKEND, null))
                if (callingPackage != backend.packageName || requestId.isBlank() || requestId != currentId ||
                    prefs.getString(KEY_MODEL_STATUS, null) != STATUS_MODEL_PENDING ||
                    BriefingPreferences(context).localModelEnabled != (backend != LocalModelBackend.XIAOAI)) {
                    result(accepted = false)
                } else {
                    val resultText = extras?.getString(EXTRA_MODEL_RESULT).orEmpty()
                    val errorText = extras?.getString(EXTRA_MODEL_ERROR).orEmpty()
                    prefs.edit()
                        .putString(COLUMN_MODEL_RESULT_BACKEND, extras?.getString(EXTRA_MODEL_BACKEND).orEmpty())
                        .putString(KEY_MODEL_RESULT, resultText)
                        .putString(KEY_MODEL_ERROR, errorText)
                        .putString(
                            KEY_MODEL_STATUS,
                            if (resultText.isNotBlank()) STATUS_MODEL_DONE else STATUS_MODEL_ERROR,
                        )
                        .apply()
                    notifyModelChange(context)
                    result(accepted = true)
                }
            }
            METHOD_TRAVEL -> {
                if (callingPackage != "com.miui.personalassistant" || arg.isNullOrBlank()) result(false)
                else {
                    val prefs = context.getSharedPreferences(HookDataCache.PREFS_NAME, android.content.Context.MODE_PRIVATE)
                    if (prefs.getString("travel_snapshot", null) != arg) {
                        prefs.edit().putString("travel_snapshot", arg).apply()
                        AlarmRefreshTrigger.request(context, notify = false)
                    }
                    result(true)
                }
            }
            METHOD_MIJIA_DEVICES -> {
                if (callingPackage != "com.xiaomi.smarthome" || arg.isNullOrBlank()) result(false)
                else {
                    val cache = MijiaDeviceCache(context)
                    val before = cache.read()
                    cache.save(arg, executable = cache.canExecute())
                    if (cache.read() != before) {
                        AlarmRefreshTrigger.request(context, notify = false)
                    }
                    result(true)
                }
            }
            METHOD_CAR_DATA -> {
                val provider = CarProvider.entries.firstOrNull { callingPackage in it.packages }
                val carEnabled = provider != null && provider in BriefingPreferences(context).carProviders
                if (provider == null || arg.isNullOrBlank() || !carEnabled) result(false)
                else {
                    val changed = runCatching { CarDataStore(context).save(arg, provider, now) }.getOrDefault(false)
                    if (changed) AlarmRefreshTrigger.request(context, notify = false)
                    result(true)
                }
            }
            METHOD_COMMUTE -> {
                val text = arg.orEmpty().trim()
                if (text.isEmpty() || callingPackage != SOURCE_AMAP) {
                    result(accepted = false)
                } else {
                    storeSuggestion(context, text, SOURCE_AMAP, now, SuggestionCategory.COMMUTE)
                    AlarmRefreshTrigger.request(context, notify = false)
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

    private fun notifyModelChange(context: android.content.Context) {
        try {
            context.contentResolver.notifyChange(LOCAL_MODEL_URI, null)
        } catch (_: Throwable) {
        }
    }

    override fun getType(uri: Uri): String =
        if (uri.path == "/$PATH_LOCAL_MODEL") {
            "vnd.android.cursor.item/vnd.io.github.ericfl1998.hyperbrief.local_model_state"
        } else {
            "vnd.android.cursor.item/vnd.io.github.ericfl1998.hyperbrief.voice_state"
        }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        const val AUTHORITY = "io.github.ericfl1998.hyperbrief.voice"
        const val PATH_STATE = "state"
        const val PATH_LOCAL_MODEL = "local_model"
        const val PATH_MUSIC = "music"
        const val COLUMN_MUTED = "muted"
        const val COLUMN_OVERRIDE = "speech_override"
        const val COLUMN_REQUEST_ID = "request_id"
        const val COLUMN_SPEECH_TEXT = "speech_text"
        const val COLUMN_VOICE = "voice"

        const val COLUMN_MODEL_REQUEST_ID = "request_id"
        const val COLUMN_MODEL_PROMPT = "prompt"
        const val COLUMN_MODEL_RESULT = "result"
        const val COLUMN_MODEL_ERROR = "error"
        const val COLUMN_MODEL_STATUS = "status"
        const val COLUMN_MODEL_BACKEND = "backend"
        const val COLUMN_MODEL_DEADLINE = "deadline"
        const val COLUMN_MODEL_RESULT_BACKEND = "result_backend"

        const val METHOD_ALARM_DISMISSED = "alarm_dismissed"
        const val METHOD_HYPERMIND = "hypermind"
        const val METHOD_COMMUTE = "commute"
        const val METHOD_COMMUTE_ROUTE = "commute_route"
        const val METHOD_EXPRESS = "express_snapshot"
        const val METHOD_TRAVEL = "travel_snapshot"
        const val METHOD_MIJIA_DEVICES = "mijia_devices"
        const val METHOD_CAR_DATA = "car_data"
        const val METHOD_HEALTH_WIDGET = "health_widget"
        const val METHOD_HEALTH_WORKOUT = "health_workout"
        const val METHOD_MUSIC_RECOMMENDATION = "music_recommendation"
        const val METHOD_LOCAL_MODEL_REQUEST = "local_model_request"
        const val METHOD_LOCAL_MODEL_RESPONSE = "local_model_response"
        const val EXTRA_ACCEPTED = "accepted"
        const val EXTRA_PROVIDER_KEY = "provider_key"
        const val EXTRA_MODEL_REQUEST_ID = "model_request_id"
        const val EXTRA_MODEL_RESULT = "model_result"
        const val EXTRA_MODEL_ERROR = "model_error"
        const val EXTRA_MODEL_BACKEND = "model_backend"
        const val EXTRA_MODEL_DEADLINE = "model_deadline"

        const val STATUS_MODEL_IDLE = "idle"
        const val STATUS_MODEL_PENDING = "pending"
        const val STATUS_MODEL_DONE = "done"
        const val STATUS_MODEL_ERROR = "error"

        private const val MODEL_PREFS = "hyperbrief_local_model_state"
        private const val KEY_MODEL_REQUEST_ID = "request_id"
        private const val KEY_MODEL_PROMPT = "prompt"
        private const val KEY_MODEL_RESULT = "result"
        private const val KEY_MODEL_ERROR = "error"
        private const val KEY_MODEL_STATUS = "status"

        const val SOURCE_AICR = "com.xiaomi.aicr"
        const val SOURCE_AMAP = "com.autonavi.minimap"

        val CONTENT_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_STATE")
        val LOCAL_MODEL_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_LOCAL_MODEL")
        val MUSIC_URI: Uri = Uri.parse("content://$AUTHORITY/$PATH_MUSIC")
    }
}
