package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.BuildConfig

internal enum class LocalModelBackend(val api: String, val label: String, val timeoutMs: Long) {
    MIMO("mimo_lora_offline_xiaoai", "MiMo 3B", 90_000L),
    VLM("vlm", "Qwen3 0.7B", 45_000L),
    XIAOAI("xiaoai_cloud", "超级小爱 LLM", 45_000L);

    val packageName: String
        get() = if (this == XIAOAI) "com.miui.voiceassist" else "com.xiaomi.aiservice"

    companion object {
        const val MIMO_RETRY_INTERVAL_MS = 30 * 60_000L

        fun candidates(now: Long, mimoRetryAfter: Long, lowMemory: Boolean = false, localEnabled: Boolean = true, preferred: LocalModelBackend = MIMO): List<LocalModelBackend> =
            when {
                !localEnabled -> listOf(XIAOAI)
                preferred == MIMO && !BuildConfig.QWEN_ONLY && !lowMemory && now >= mimoRetryAfter -> listOf(MIMO, VLM)
                else -> listOf(VLM)
            }

        fun fromApi(api: String?): LocalModelBackend {
            val backend = entries.firstOrNull { it.api == api } ?: VLM
            return if (BuildConfig.QWEN_ONLY && backend == MIMO) VLM else backend
        }
    }
}
