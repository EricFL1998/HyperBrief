package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.system.Os
import io.github.internetbugs.localainotif.LlmEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

data class MnnRuntimeStatus(
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val activeBackend: String = "",
    val activeBackendLabel: String = "",
    val hexagonArch: Int = 0,
    val error: String? = null,
    val updatedAt: Long = 0L,
)

internal enum class MnnBackend(val key: String) {
    HEXAGON("hexagon"),
    VULKAN("vulkan"),
    CPU("cpu"),
}

/**
 * In-process MNN-LLM runtime ported from LocalAiNotif-For-HyperOS.
 * Backend order: Hexagon NPU -> Vulkan GPU -> CPU. The active backend is exposed through status.
 */
object MnnLocalModel {
    private const val PREF_NAME = "hyperbrief_mnn_runtime"
    private const val KEY_BACKEND = "active_backend"
    private const val KEY_BACKEND_LABEL = "active_backend_label"
    private const val KEY_HEXAGON_ARCH = "hexagon_arch"
    private const val LOAD_TIMEOUT_MS = 45_000L
    private const val GENERATE_TIMEOUT_MS = 30_000L
    private const val PROBE_TIMEOUT_MS = 45_000L
    private const val MAX_NEW_TOKENS_DEFAULT = 512

    private val _status = MutableStateFlow(MnnRuntimeStatus())
    val status = _status.asStateFlow()

    private val lock = Any()
    private var pointer: Long = 0L
    private var engineExecutor: ExecutorService? = null
    private var engineBackend: MnnBackend? = null
    private var engineNpuBody: Boolean = false
    private var loadedConfigPath: String = ""
    private var hexagonArch: Int = -1
    private var disabledBackends: MutableSet<MnnBackend> = mutableSetOf()
    @Volatile private var nativeWedged: Boolean = false

    fun bind(context: Context) {
        val app = context.applicationContext ?: context
        if (!LocalModelCatalog.isInstalled(app) && pointer != 0L) {
            resetEngine()
        }
        val prefs = app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val label = prefs.getString(KEY_BACKEND_LABEL, "").orEmpty()
        val arch = prefs.getInt(KEY_HEXAGON_ARCH, 0)
        if (!_status.value.loaded && _status.value.activeBackendLabel.isBlank() && label.isNotBlank()) {
            _status.value = MnnRuntimeStatus(
                loaded = false,
                activeBackend = prefs.getString(KEY_BACKEND, "").orEmpty(),
                activeBackendLabel = label,
                hexagonArch = arch,
                updatedAt = System.currentTimeMillis(),
            )
        }
    }

    fun isInstalled(context: Context): Boolean = LocalModelCatalog.isInstalled(context)

    fun isReady(context: Context): Boolean = LocalModelCatalog.isInstalled(context) && pointer != 0L && !nativeWedged

    fun activeBackendLabel(): String = _status.value.activeBackendLabel

    fun generate(
        context: Context,
        systemPrompt: String,
        userPrompt: String,
        maxNewTokens: Int = MAX_NEW_TOKENS_DEFAULT
    ): String? {
        val engine = ensureLoaded(context) ?: return null
        return try {
            val bytes = engine.executor.submit<ByteArray?> {
                LlmEngine.nativeGenerate(
                    engine.ptr,
                    systemPrompt.toByteArray(Charsets.UTF_8),
                    userPrompt.toByteArray(Charsets.UTF_8),
                    maxNewTokens,
                    0,
                )
            }.get(GENERATE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            if (bytes == null) {
                // Native call returned an error; drop this backend and retry the next one once.
                if (engine.backend != MnnBackend.CPU && !nativeWedged) {
                    synchronized(lock) {
                        disabledBackends += engine.backend
                        closeEngineLocked()
                    }
                    ensureLoaded(context)?.let { next ->
                        val retry = next.executor.submit<ByteArray?> {
                            LlmEngine.nativeGenerate(
                                next.ptr,
                                systemPrompt.toByteArray(Charsets.UTF_8),
                                userPrompt.toByteArray(Charsets.UTF_8),
                                maxNewTokens,
                                0,
                            )
                        }.get(GENERATE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                        return retry?.toString(Charsets.UTF_8)?.let(::cleanOutput)
                    }
                }
                updateError("模型生成失败")
                null
            } else {
                cleanOutput(String(bytes, Charsets.UTF_8))
            }
        } catch (_: TimeoutException) {
            nativeWedged = true
            updateError("模型推理超时（${engine.backend?.key ?: "unknown"}）")
            null
        } catch (t: Throwable) {
            updateError("模型推理失败：${t.message ?: t.javaClass.simpleName}")
            null
        }
    }

    private data class LoadedEngine(
        val ptr: Long,
        val executor: ExecutorService,
        val backend: MnnBackend,
        val npuBody: Boolean,
    )

    private fun ensureLoaded(context: Context): LoadedEngine? {
        synchronized(lock) {
            val app = context.applicationContext ?: context
            if (nativeWedged) return null
            if (pointer != 0L) {
                val exec = engineExecutor ?: return null
                val backend = engineBackend ?: return null
                return LoadedEngine(pointer, exec, backend, engineNpuBody)
            }
            val spec = LocalModelCatalog.primary
            val dir = LocalModelCatalog.modelDir(app, spec)
            if (!LocalModelCatalog.isModelDirValid(dir)) {
                updateError("本地模型未下载")
                return null
            }
            val configPath = File(dir, "config.json").absolutePath
            if (!LlmEngine.ensureBaseLoaded()) {
                updateError("MNN 运行库加载失败")
                return null
            }
            _status.value = _status.value.copy(loading = true, error = null, updatedAt = System.currentTimeMillis())
            val graph = File(dir, "llm.mnn")
            val npuBody = LocalModelCatalog.isNpuBodyGraph(spec, graph)
            val candidates = buildBackendChain(app, spec, graph, npuBody)
            for (backend in candidates) {
                if (backend in disabledBackends) continue
                val created = tryCreateEngine(app, configPath, backend, npuBody)
                if (created != null) {
                    pointer = created.ptr
                    engineExecutor = created.executor
                    engineBackend = backend
                    engineNpuBody = npuBody
                    loadedConfigPath = configPath
                    val label = backendLabel(backend, hexagonArch)
                    val status = MnnRuntimeStatus(
                        loaded = true,
                        loading = false,
                        activeBackend = backend.key,
                        activeBackendLabel = label,
                        hexagonArch = if (hexagonArch > 0) hexagonArch else 0,
                        error = null,
                        updatedAt = System.currentTimeMillis(),
                    )
                    _status.value = status
                    saveStatus(app, status)
                    return created
                }
                disabledBackends += backend
            }
            updateError("MNN 模型加载失败")
            return null
        }
    }

    private fun buildBackendChain(context: Context, spec: LocalModelSpec, graph: File, npuBody: Boolean): List<MnnBackend> {
        val chain = mutableListOf<MnnBackend>()
        if (npuBody && isHexagonAvailable(context)) {
            chain += MnnBackend.HEXAGON
        }
        chain += MnnBackend.VULKAN
        chain += MnnBackend.CPU
        return chain
    }

    private fun isHexagonAvailable(context: Context): Boolean {
        if (ArchitectureProbe.isEmulatorOrUnsupported()) return false
        if (!LlmEngine.ensureHtpOpsLoaded()) return false
        if (hexagonArch < 0) {
            hexagonArch = runCatching { LlmEngine.nativeHexagonArch() }.getOrDefault(0)
        }
        val arch = hexagonArch
        if (arch <= 0) return false
        if (!(arch == 0x75 || arch >= 0x79)) return false
        val skel = File(
            context.applicationInfo.nativeLibraryDir,
            String.format(Locale.ROOT, "libMNN_htpops_skelV%02X.so", arch)
        )
        if (!skel.isFile) return false
        return prepareHexagonEnv(context)
    }

    private fun prepareHexagonEnv(context: Context): Boolean {
        return try {
            val dir = context.applicationInfo.nativeLibraryDir
            for (variable in listOf("DSP_LIBRARY_PATH", "ADSP_LIBRARY_PATH")) {
                val previous = runCatching { Os.getenv(variable) }.getOrNull()
                if (previous == null || previous.isEmpty()) {
                    val base = "/vendor/lib/rfsa/adsp;/system/lib/rfsa/adsp;/dsp"
                    Os.setenv(variable, "$dir;$base", true)
                } else if (!previous.startsWith("$dir;") && previous != dir) {
                    Os.setenv(variable, "$dir;$previous", true)
                }
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun tryCreateEngine(
        context: Context,
        configPath: String,
        backend: MnnBackend,
        npuBody: Boolean
    ): LoadedEngine? {
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "HyperBrief-MNN-${backend.key}").apply { isDaemon = true }
        }
        var ptr = 0L
        try {
            val options = JSONObject()
            options.put("backend_type", backend.key)
            if (backend != MnnBackend.CPU) {
                options.put("precision", "low")
                options.put("thread_num", 1)
                val tmp = File(context.cacheDir, "mnn/${backend.key}").apply { mkdirs() }
                options.put("tmp_path", tmp.absolutePath)
                if (backend == MnnBackend.HEXAGON && npuBody) options.put("llm_model", "llm.mnn")
            }
            val createFuture: Future<Long> = executor.submit<Long> {
                LlmEngine.nativeCreate(
                    configPath.toByteArray(Charsets.UTF_8),
                    backend.key.toByteArray(Charsets.UTF_8),
                    options.toString().toByteArray(Charsets.UTF_8),
                    backend == MnnBackend.HEXAGON && npuBody,
                )
            }
            ptr = createFuture.get(LOAD_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            if (ptr == 0L) {
                executor.shutdownNow()
                return null
            }
            // Hardware backends need a quick smoke probe so broken drivers fall back cleanly.
            if (backend != MnnBackend.CPU) {
                val verify = backend == MnnBackend.HEXAGON
                val probePrompt = if (verify) "What is 2 plus 3? Reply with just the digit 5.\n/no_think" else "1\n/no_think"
                val maxTokens = if (verify) 12 else 2
                val probeFuture: Future<ByteArray?> = executor.submit<ByteArray?> {
                    LlmEngine.nativeGenerate(
                        ptr,
                        ByteArray(0),
                        probePrompt.toByteArray(Charsets.UTF_8),
                        maxTokens,
                        0,
                    )
                }
                val probeBytes = probeFuture.get(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                val probeText = probeBytes?.toString(Charsets.UTF_8)?.trim().orEmpty()
                val ok = if (verify) probeText.contains("5") else probeText.isNotBlank()
                if (!ok) {
                    runCatching { LlmEngine.nativeDestroy(ptr) }
                    executor.shutdownNow()
                    return null
                }
            }
            return LoadedEngine(ptr, executor, backend, npuBody)
        } catch (_: TimeoutException) {
            if (ptr != 0L) runCatching { LlmEngine.nativeDestroy(ptr) }
            executor.shutdownNow()
            return null
        } catch (_: Throwable) {
            if (ptr != 0L) runCatching { LlmEngine.nativeDestroy(ptr) }
            executor.shutdownNow()
            return null
        }
    }

    private fun backendLabel(backend: MnnBackend, arch: Int): String = when (backend) {
        MnnBackend.HEXAGON -> if (arch > 0) String.format(Locale.ROOT, "Hexagon NPU (v%02x)", arch) else "Hexagon NPU"
        MnnBackend.VULKAN -> "Vulkan GPU"
        MnnBackend.CPU -> "CPU"
    }

    private fun cleanOutput(raw: String): String? {
        val trimmed = raw.substringAfterLast("</think>").trim()
        return trimmed.takeIf { it.isNotBlank() }
    }

    private fun updateError(message: String) {
        val appStatus = _status.value.copy(
            loaded = false,
            loading = false,
            error = message,
            updatedAt = System.currentTimeMillis(),
        )
        _status.value = appStatus
    }

    private fun saveStatus(context: Context, status: MnnRuntimeStatus) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_BACKEND, status.activeBackend)
            .putString(KEY_BACKEND_LABEL, status.activeBackendLabel)
            .putInt(KEY_HEXAGON_ARCH, status.hexagonArch)
            .apply()
    }

    private fun resetEngine() {
        synchronized(lock) { closeEngineLocked() }
    }

    private fun closeEngineLocked() {
        val ptr = pointer
        val exec = engineExecutor
        pointer = 0L
        engineExecutor = null
        engineBackend = null
        engineNpuBody = false
        if (ptr != 0L && exec != null) {
            runCatching {
                exec.submit { LlmEngine.nativeDestroy(ptr) }.get(3_000L, TimeUnit.MILLISECONDS)
            }
        }
        exec?.shutdownNow()
        _status.value = _status.value.copy(loaded = false, loading = false)
    }

    private object ArchitectureProbe {
        fun isEmulatorOrUnsupported(): Boolean {
            val abis = android.os.Build.SUPPORTED_ABIS
            return abis.none { it == "arm64-v8a" }
        }
    }
}
