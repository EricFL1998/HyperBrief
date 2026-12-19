package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import java.io.File

/**
 * Reference local MNN-LLM model catalog (ported from LocalAiNotif-For-HyperOS).
 * Uses ModelScope (default) / HF-Mirror / Hugging Face file trees with resumable downloads.
 */
internal data class LocalModelSpec(
    val id: String,
    val displayName: String,
    val dirName: String,
    val modelScopeRepo: String,
    val modelScopeRevision: String,
    val huggingFaceRepo: String,
    val huggingFaceRevision: String,
    val estimatedSizeBytes: Long,
    val npuGraphBytes: Long,
    val npuGraphSha256: String,
)

internal enum class LocalModelDownloadSource(val key: String, val displayName: String) {
    MODELSCOPE("modelscope", "魔搭社区"),
    HF_MIRROR("hf_mirror", "HF-Mirror"),
    HUGGINGFACE("huggingface", "Hugging Face");

    companion object {
        fun fromKey(key: String?): LocalModelDownloadSource =
            entries.firstOrNull { it.key == key } ?: MODELSCOPE
    }
}

internal object LocalModelCatalog {
    private const val NPU_BODY_SHA256 = "537118e2cd5228c87d05f7e32774625f4087e2cd4b14fc338f960951d695cfcd"

    val QWEN: LocalModelSpec = LocalModelSpec(
        id = "qwen3.5-2b",
        displayName = "Qwen3.5 2B",
        dirName = "qwen3.5-2b-mnn",
        modelScopeRepo = "MNN/Qwen3.5-2B-MNN",
        modelScopeRevision = "607d5f78a6f34edebf27c2e60ca726ff77341ae7",
        huggingFaceRepo = "taobao-mnn/Qwen3.5-2B-MNN",
        huggingFaceRevision = "77cc78a9ec864f0a7067a4458c181a9c7c0f0378",
        estimatedSizeBytes = 1_271_728_585L,
        npuGraphBytes = 2_603_920L,
        npuGraphSha256 = NPU_BODY_SHA256,
    )

    val primary: LocalModelSpec = QWEN
    val presets: List<LocalModelSpec> = listOf(QWEN)
    const val MARKER_INCOMPLETE = ".incomplete"
    private const val SOURCE_PREFS = "hyperbrief_local_model_prefs"
    private const val KEY_SOURCE = "download_source"

    fun modelsRoot(context: Context): File = File(context.filesDir, "models")
    fun modelDir(context: Context, spec: LocalModelSpec = primary): File = File(modelsRoot(context), spec.dirName)
    fun stagingDir(context: Context, spec: LocalModelSpec = primary): File =
        File(modelsRoot(context), ".${spec.dirName}.downloading")

    fun isInstalled(context: Context, spec: LocalModelSpec = primary): Boolean =
        isModelDirValid(modelDir(context, spec))

    fun isInstalledAt(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return isModelDirValid(File(path))
    }

    fun isModelDirValid(dir: File): Boolean {
        if (!dir.isDirectory) return false
        if (File(dir, MARKER_INCOMPLETE).exists()) return false
        val config = File(dir, "config.json")
        if (!config.isFile || config.length() <= 16L) return false
        return hasNonEmptyFileWithSuffix(dir, ".mnn", 1024L)
    }

    fun isNpuBodyGraph(spec: LocalModelSpec, graph: File): Boolean {
        if (spec.npuGraphBytes <= 0L || spec.npuGraphSha256.isBlank()) return false
        if (graph.length() != spec.npuGraphBytes) return false
        return runCatching {
            val digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(graph.readBytes())
            spec.npuGraphSha256.equals(digest.joinToString("") { "%02x".format(it) })
        }.getOrDefault(false)
    }

    private fun hasNonEmptyFileWithSuffix(dir: File, suffix: String, minBytes: Long): Boolean {
        val files = dir.listFiles() ?: return false
        for (file in files) {
            if (file.isFile && file.name.endsWith(suffix) && file.length() >= minBytes) return true
            if (file.isDirectory && hasNonEmptyFileWithSuffix(file, suffix, minBytes)) return true
        }
        return false
    }

    fun shouldDownloadFile(relPath: String?): Boolean {
        if (relPath.isNullOrEmpty()) return false
        if (relPath.startsWith("/") || relPath.contains("\\") || relPath.contains("..")) return false
        val lower = relPath.lowercase()
        val fileName = lower.substringAfterLast('/')
        if (fileName.isEmpty() || fileName.startsWith(".")) return false
        if (fileName in setOf("readme.md", "license", "license.txt", "notice", "configuration.json")) return false
        if (listOf(".md", ".png", ".jpg", ".jpeg", ".gif", ".webp", ".svg").any { fileName.endsWith(it) }) return false
        return true
    }

    fun downloadSource(context: Context): LocalModelDownloadSource {
        val prefs = context.getSharedPreferences(SOURCE_PREFS, Context.MODE_PRIVATE)
        return LocalModelDownloadSource.fromKey(prefs.getString(KEY_SOURCE, null))
    }

    fun setDownloadSource(context: Context, source: LocalModelDownloadSource) {
        context.getSharedPreferences(SOURCE_PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_SOURCE, source.key).apply()
    }

    fun modelScopeTreeUrl(spec: LocalModelSpec): String =
        "https://www.modelscope.cn/api/v1/models/${spec.modelScopeRepo}/repo/files?Revision=${spec.modelScopeRevision}&Recursive=true"

    fun modelScopeFileUrl(spec: LocalModelSpec, relPath: String): String =
        "https://www.modelscope.cn/api/v1/models/${spec.modelScopeRepo}/repo?FilePath=${urlEncode(relPath)}&Revision=${spec.modelScopeRevision}"

    fun huggingFaceTreeUrl(source: LocalModelDownloadSource, spec: LocalModelSpec, subDir: String = ""): String {
        val host = if (source == LocalModelDownloadSource.HF_MIRROR) "hf-mirror.com" else "huggingface.co"
        val base = "https://$host/api/models/${spec.huggingFaceRepo}/tree/${spec.huggingFaceRevision}"
        if (subDir.isEmpty()) return base
        return "$base/" + encodePathSegments(subDir)
    }

    fun huggingFaceFileUrl(source: LocalModelDownloadSource, spec: LocalModelSpec, relPath: String): String {
        val host = if (source == LocalModelDownloadSource.HF_MIRROR) "hf-mirror.com" else "huggingface.co"
        return "https://$host/${spec.huggingFaceRepo}/resolve/${spec.huggingFaceRevision}/" + encodePathSegments(relPath)
    }

    fun directorySizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { directorySizeBytes(it) } ?: 0L
    }

    fun deleteRecursively(file: File?) {
        if (file == null || !file.exists()) return
        if (file.isDirectory) file.listFiles()?.forEach { deleteRecursively(it) }
        runCatching { file.delete() }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "未知"
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return "%.0f KB".format(kb)
        val mb = kb / 1024.0
        if (mb < 1024) return if (mb >= 100) "%.0f MB".format(mb) else "%.1f MB".format(mb)
        return "%.2f GB".format(mb / 1024.0)
    }

    private fun urlEncode(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun encodePathSegments(path: String): String =
        path.split('/').joinToString("/") { urlEncode(it) }
}
