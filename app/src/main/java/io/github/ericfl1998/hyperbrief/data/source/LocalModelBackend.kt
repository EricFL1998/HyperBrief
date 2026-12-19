package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.BuildConfig

internal enum class LocalModelBackend(val api: String, val label: String, val timeoutMs: Long) {
    MIMO("mimo_lora_offline_xiaoai", "MiMo 3B", 90_000L),
    QWEN("mnn_qwen3_5_2b", "Qwen3.5 2B", 45_000L),
    XIAOAI("xiaoai_cloud", "超级小爱 LLM", 45_000L);

    val packageName: String
        get() = if (this == XIAOAI) "com.miui.voiceassist" else "com.xiaomi.aiservice"

    val isMnnLocal: Boolean
        get() = this == QWEN

    companion object {
        const val MIMO_RETRY_INTERVAL_MS = 30 * 60_000L

        fun candidates(
            now: Long,
            mimoRetryAfter: Long,
            lowMemory: Boolean = false,
            localEnabled: Boolean = true,
            preferred: LocalModelBackend = MIMO
        ): List<LocalModelBackend> = when {
            !localEnabled -> listOf(XIAOAI)
            preferred == MIMO && !BuildConfig.QWEN_ONLY && !lowMemory && now >= mimoRetryAfter -> listOf(MIMO, QWEN)
            else -> listOf(QWEN)
        }

        fun fromApi(api: String?): LocalModelBackend {
            if (api == "vlm" || api == "qwen" || api == "qwen3") return QWEN
            val backend = entries.firstOrNull { it.api == api } ?: QWEN
            return if (BuildConfig.QWEN_ONLY && backend == MIMO) QWEN else backend
        }
    }
}
