package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.content.Intent
import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

data class LocalModelSupportStatus(
    val supported: Boolean,
    val providerLabel: String,
    val packageName: String?,
    val hasLocalTts: Boolean,
    val managerAction: String?,
)

/**
 * 检测 Xiaomi 18 系列等机型上的端侧 AIService。
 */
object LocalModelSupport {
    private const val AI_SERVICE_PACKAGE = "com.xiaomi.aiservice"
    private const val LOCAL_TTS_PACKAGE = "com.xiaomi.mibrain.speech"
    const val MODEL_LOCAL_ACTION = "com.xiaomi.aiservice.MODEL_LOCAL"

    fun detect(context: Context): LocalModelSupportStatus {
        val packageManager = context.packageManager
        val hasAiService = isPackageInstalled(packageManager, AI_SERVICE_PACKAGE) &&
            canResolveActivity(packageManager, MODEL_LOCAL_ACTION, AI_SERVICE_PACKAGE)
        val hasLocalTts = isPackageInstalled(packageManager, LOCAL_TTS_PACKAGE) || hasAiService
        val arm64 = runCatching { android.os.Build.SUPPORTED_ABIS.any { it == "arm64-v8a" } }.getOrDefault(false)
        return when {
            arm64 -> LocalModelSupportStatus(
                supported = true,
                providerLabel = if (hasAiService) "本地 MNN / 小米系统模型" else "本地 MNN 引擎",
                packageName = if (hasAiService) AI_SERVICE_PACKAGE else null,
                hasLocalTts = hasLocalTts,
                managerAction = if (hasAiService) MODEL_LOCAL_ACTION else null,
            )
            else -> LocalModelSupportStatus(
                supported = false,
                providerLabel = "本地模型不可用",
                packageName = null,
                hasLocalTts = hasLocalTts,
                managerAction = null,
            )
        }
    }

    fun openModelManager(context: Context, status: LocalModelSupportStatus): Boolean {
        val action = status.managerAction ?: return false
        val packageName = status.packageName ?: return false
        val intent = Intent(action).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            if (packageName != AI_SERVICE_PACKAGE) return false
            val component = ComponentName(AI_SERVICE_PACKAGE, "com.xiaomi.aiservice.settings.activity.ModelLocalActivity")
            try {
                context.startActivity(Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    private fun isPackageInstalled(packageManager: PackageManager?, packageName: String): Boolean {
        if (packageManager == null) return false
        return try {
            packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun canResolveActivity(packageManager: PackageManager?, action: String, packageName: String): Boolean {
        if (packageManager == null) return false
        return try {
            val query = packageManager.queryIntentActivities(Intent(action).setPackage(packageName), 0)
            query.isNotEmpty()
        } catch (_: Throwable) {
            false
        }
    }
}

/**
 * 通过 VoiceStateProvider 与运行在 com.xiaomi.aiservice 进程中的 LSPosed hook 通信，
 * 使用小米 AIService 端侧模型或超级小爱云端模型生成简报决策。
 */
class LocalModelEngine(
    context: Context,
    private val timeoutMs: Long = 45_000L,
) {
    private val context = context.applicationContext ?: context

    internal suspend fun planBriefing(
        cards: List<BriefingCard>,
        slot: TimeSlot,
        now: Long,
        feedback: List<RecommendationRating>,
        profile: PreferenceProfile = PreferenceProfile.EMPTY,
        situation: BriefingSituation = BriefingSituation.from(cards, now)
    ): AiBriefingPlan? {
        if (cards.isEmpty()) return null
        val settings = BriefingPreferences(context)
        val localEnabled = settings.localModelEnabled
        val preferred = settings.localModelBackend
        fun selectionChanged() = settings.localModelEnabled != localEnabled ||
            localEnabled && settings.localModelBackend != preferred
        if (localEnabled && !LocalModelSupport.detect(context).supported) return null
        if (!localEnabled && runCatching { context.packageManager.getPackageInfo(LocalModelBackend.XIAOAI.packageName, 0) }.getOrNull() == null) return null
        return requestLock.withLock {
            if (selectionChanged()) return@withLock null
            val prefs = context.getSharedPreferences(if (localEnabled) "hyperbrief_ai_plan_${preferred.api}" else "hyperbrief_ai_plan_cloud", Context.MODE_PRIVATE)
            val memory = android.app.ActivityManager.MemoryInfo()
            val lowMemory = localEnabled && preferred == LocalModelBackend.MIMO && !io.github.ericfl1998.hyperbrief.BuildConfig.QWEN_ONLY &&
                (context.getSystemService(android.app.ActivityManager::class.java)?.let { manager ->
                    manager.getMemoryInfo(memory)
                    memory.lowMemory || memory.availMem < 1024 * 1024 * 1024L
                } ?: false)
            if (lowMemory) Log.i("HyperBrief-AI", "Skipping MiMo while available memory is low: ${memory.availMem / (1024 * 1024)} MiB")
            val candidates = LocalModelBackend.candidates(now, prefs.getLong("mimo_retry_after", 0L), lowMemory, localEnabled, preferred)
                .toMutableList()
            val perCardTimeout = minOf(timeoutMs, 30_000L)
            val analyses = mutableMapOf<Int, BriefingAiPlanner.CardAnalysis>()
            for ((index, card) in cards.withIndex()) {
                if (selectionChanged()) return@withLock null
                if (candidates.isEmpty()) break
                val prompt = BriefingAiPlanner.buildCardPrompt(
                    cards, index, slot, now, situation, feedback, profile
                )
                val cacheKey = "card_v1_${preferred.api}_${if (localEnabled) 1 else 0}_${prompt.hashCode()}"
                val previousTime = prefs.getLong("${cacheKey}_time", 0L)
                if (now - previousTime in 0..15 * 60_000L) {
                    val cached = prefs.getString("${cacheKey}_response", null)
                        ?.let { BriefingAiPlanner.applyCardResponse(card, it) }
                    if (cached != null) {
                        analyses[index] = cached
                        continue
                    }
                }
                for (backend in candidates.toList()) {
                    if (selectionChanged()) return@withLock null
                    if (backend == LocalModelBackend.MIMO) {
                        // Survives a process kill during the native model load.
                        prefs.edit().putLong("mimo_retry_after", now + LocalModelBackend.MIMO_RETRY_INTERVAL_MS).commit()
                    }
                    var response = request(prompt, backend, perCardTimeout)
                    if (response == null) {
                        // Backend unavailable or timed out; avoid paying the same wait for every card.
                        candidates.remove(backend)
                        continue
                    }
                    var analysis = BriefingAiPlanner.applyCardResponse(card, response)
                    if (analysis == null && backend == LocalModelBackend.QWEN && !selectionChanged()) {
                        Log.w("HyperBrief-AI", "${backend.label} returned an invalid card analysis; retrying once")
                        val retry = request(
                            "$prompt\n${BriefingDecisionPolicy.retryInstruction(card)}",
                            backend,
                            perCardTimeout
                        )
                        if (retry == null) {
                            candidates.remove(backend)
                            continue
                        }
                        response = retry
                        analysis = BriefingAiPlanner.applyCardResponse(card, retry)
                    }
                    if (selectionChanged()) return@withLock null
                    if (analysis != null) {
                        prefs.edit()
                            .putString("${cacheKey}_response", response)
                            .putLong("${cacheKey}_time", now)
                            .apply()
                        if (backend == LocalModelBackend.MIMO) {
                            prefs.edit().putLong("mimo_retry_after", 0L).apply()
                        }
                        analyses[index] = analysis
                        Log.i("HyperBrief-AI", "${backend.label} analyzed c$index (priority=${analysis.priority}, include=${analysis.include})")
                        break
                    }
                    Log.w("HyperBrief-AI", "${backend.label} failed to analyze c$index")
                }
            }
            if (analyses.isEmpty()) {
                Log.w("HyperBrief-AI", "No card analysis succeeded")
                return@withLock null
            }
            val plan = BriefingAiPlanner.assemblePlan(cards, analyses, slot, now)
            if (plan != null) {
                Log.i("HyperBrief-AI", "Per-card analysis produced ${plan.cards.size} cards (${analyses.size}/${cards.size} analyzed)")
            }
            plan
        }
    }

    private suspend fun request(
        prompt: String,
        backend: LocalModelBackend,
        timeoutMs: Long = this.timeoutMs
    ): String? = withContext(Dispatchers.IO) {
        if (backend.isMnnLocal) {
            val system = "你是个人简报决策助手，只返回用户消息要求的 JSON，不输出解释。"
            val result = MnnLocalModel.generate(context, system, prompt, maxNewTokens = 512)
            if (result == null) {
                Log.w("HyperBrief-AI", "MNN local model unavailable: ${MnnLocalModel.status.value.error.orEmpty()}")
            }
            return@withContext result
        }
        try {
            context.grantUriPermission(backend.packageName, VoiceStateProvider.LOCAL_MODEL_URI, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (failure: Exception) {
            Log.w("HyperBrief-AI", "Unable to grant local model bridge access", failure)
            return@withContext null
        }
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) = Unit
            override fun onServiceDisconnected(name: ComponentName) = Unit
        }
        val intent = if (backend == LocalModelBackend.XIAOAI) {
            Intent().setComponent(ComponentName(backend.packageName, "com.xiaomi.voiceassistant.VoiceService"))
        } else {
            Intent("com.xiaomi.aiservice.LLM_MANAGER").setPackage(backend.packageName)
        }
        val bound = runCatching { context.bindService(intent, connection, Context.BIND_AUTO_CREATE) }
            .onFailure { Log.w("HyperBrief-AI", "Unable to bind ${backend.label}", it) }.getOrDefault(false)
        try {
            awaitResponse(prompt, backend, timeoutMs)
        } finally {
            if (bound) runCatching { context.unbindService(connection) }
        }
    }

    private suspend fun awaitResponse(prompt: String, backend: LocalModelBackend, timeoutMs: Long): String? {
        val resolver = context.contentResolver ?: return null
        val requestId = "hyperbrief-local-${System.nanoTime()}"
        val waitMs = if (backend == LocalModelBackend.MIMO) maxOf(timeoutMs, backend.timeoutMs) else timeoutMs
        val requestExtras = Bundle().apply {
            putString(VoiceStateProvider.EXTRA_MODEL_REQUEST_ID, requestId)
            putString(VoiceStateProvider.EXTRA_MODEL_BACKEND, backend.api)
            putLong(VoiceStateProvider.EXTRA_MODEL_DEADLINE, System.currentTimeMillis() + waitMs)
        }
        val accepted = try {
            resolver.call(
                VoiceStateProvider.CONTENT_URI,
                VoiceStateProvider.METHOD_LOCAL_MODEL_REQUEST,
                prompt,
                requestExtras,
            )?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true
        } catch (_: Throwable) {
            false
        }
        if (!accepted) {
            Log.w("HyperBrief-AI", "Model request rejected")
            return null
        }
        Log.i("HyperBrief-AI", "${backend.label} request accepted")

        val deadline = SystemClock.elapsedRealtime() + waitMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (BriefingPreferences(context).localModelEnabled != (backend != LocalModelBackend.XIAOAI)) return null
            val state = try {
                resolver.query(VoiceStateProvider.LOCAL_MODEL_URI, null, null, null, null)?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    LocalModelState(
                        requestId = cursor.getStringOrEmpty(VoiceStateProvider.COLUMN_MODEL_REQUEST_ID),
                        prompt = cursor.getStringOrEmpty(VoiceStateProvider.COLUMN_MODEL_PROMPT),
                        result = cursor.getStringOrEmpty(VoiceStateProvider.COLUMN_MODEL_RESULT),
                        error = cursor.getStringOrEmpty(VoiceStateProvider.COLUMN_MODEL_ERROR),
                        status = cursor.getStringOrEmpty(VoiceStateProvider.COLUMN_MODEL_STATUS),
                        backend = cursor.getStringOrEmpty(VoiceStateProvider.COLUMN_MODEL_RESULT_BACKEND),
                    )
                }
            } catch (_: Throwable) {
                null
            }
            if (state != null && state.requestId == requestId) {
                when (state.status) {
                    VoiceStateProvider.STATUS_MODEL_DONE -> {
                        if (state.backend == backend.api || state.backend.isBlank()) {
                            return state.result.takeIf { it.isNotBlank() }
                        }
                        Log.w("HyperBrief-AI", "Model bridge returned an unexpected backend: ${state.backend}")
                        return null
                    }
                    VoiceStateProvider.STATUS_MODEL_ERROR -> {
                        Log.w("HyperBrief-AI", "${backend.label} request failed: ${state.error}")
                        return null
                    }
                }
            }
            delay(500)
        }
        Log.w("HyperBrief-AI", "${backend.label} request timed out")
        return null
    }

    private companion object { val requestLock = Mutex() }

    private data class LocalModelState(
        val requestId: String,
        val prompt: String,
        val result: String,
        val error: String,
        val status: String,
        val backend: String,
    )

    private fun android.database.Cursor.getStringOrEmpty(column: String): String {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getString(index).orEmpty() else ""
    }
}
