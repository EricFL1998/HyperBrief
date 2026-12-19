package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.StatFs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

internal data class LocalModelDownloadSnapshot(
    val state: State = State.IDLE,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val errorMessage: String? = null,
    val source: LocalModelDownloadSource = LocalModelDownloadSource.MODELSCOPE,
    val updatedAt: Long = 0L,
) {
    enum class State { IDLE, FETCHING_META, DOWNLOADING, PAUSED, VERIFYING, FAILED }

    val isActive: Boolean
        get() = state == State.FETCHING_META || state == State.DOWNLOADING || state == State.VERIFYING

    val progressPercent: Int
        get() = if (totalBytes <= 0L) 0 else ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
}

/**
 * 参考 LocalAiNotif-For-HyperOS 的精简模型下载器：
 * 支持魔搭社区/HF-Mirror/Hugging Face 文件树、断点续传、大小与 SHA-256 校验。
 */
internal object LocalModelDownloader {
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val MAX_REDIRECTS = 8
    private const val STORAGE_HEADROOM_BYTES = 200L * 1024L * 1024L
    private const val USER_AGENT = "HyperBrief/1.0 (Android)"

    private val _state = MutableStateFlow(LocalModelDownloadSnapshot())
    val state = _state.asStateFlow()

    private val lock = Any()
    private var worker: Thread? = null
    @Volatile private var currentConn: HttpURLConnection? = null
    @Volatile private var pauseRequested = false
    @Volatile private var cancelRequested = false

    fun snapshot(): LocalModelDownloadSnapshot = _state.value

    fun isActive(): Boolean = _state.value.isActive

    fun start(context: Context, source: LocalModelDownloadSource? = null) {
        val app = context.applicationContext ?: context
        val resolvedSource = source ?: LocalModelCatalog.downloadSource(app)
        synchronized(lock) {
            if (worker?.isAlive == true || _state.value.isActive) return
            pauseRequested = false
            cancelRequested = false
            val spec = LocalModelCatalog.primary
            val existing = LocalModelCatalog.directorySizeBytes(LocalModelCatalog.stagingDir(app, spec))
            _state.value = LocalModelDownloadSnapshot(
                state = LocalModelDownloadSnapshot.State.FETCHING_META,
                downloadedBytes = existing,
                totalBytes = spec.estimatedSizeBytes,
                source = resolvedSource,
                updatedAt = System.currentTimeMillis(),
            )
            LocalModelDownloadService.start(app)
            worker = Thread({ runDownload(app, spec, resolvedSource) }, "HyperBrief-ModelDownload").apply {
                isDaemon = true
                start()
            }
        }
    }

    fun pause() {
        pauseRequested = true
        abortConnection()
    }

    fun cancel() {
        cancelRequested = true
        abortConnection()
        val app = null
    }

    private fun abortConnection() {
        val conn = currentConn ?: return
        Thread { runCatching { conn.disconnect() } }.start()
    }

    private fun runDownload(context: Context, spec: LocalModelSpec, source: LocalModelDownloadSource) {
        val root = LocalModelCatalog.modelsRoot(context)
        val staging = LocalModelCatalog.stagingDir(context, spec)
        val target = LocalModelCatalog.modelDir(context, spec)
        var lastProgressMs = 0L
        try {
            if (!hasActiveNetwork(context)) throw DownloadError("当前无网络连接，请检查网络后重试")
            if (!root.exists() && !root.mkdirs()) throw DownloadError("无法创建模型目录")
            if (!staging.exists() && !staging.mkdirs()) throw DownloadError("无法创建下载缓存目录")
            runCatching { File(staging, LocalModelCatalog.MARKER_INCOMPLETE).createNewFile() }

            val files = fetchFileTree(spec, source)
            if (files.isEmpty()) throw DownloadError("未从下载源获取到有效模型文件，可稍后重试")
            var hasConfig = false
            var hasMnn = false
            var computedTotal = 0L
            for (rf in files) {
                if (rf.path == "config.json") hasConfig = true
                if (rf.path.endsWith(".mnn")) hasMnn = true
                if (rf.size > 0L) computedTotal += rf.size
            }
            if (!hasConfig || !hasMnn) throw DownloadError("模型文件清单不完整，请切换下载源重试")
            val totalBytes = computedTotal.takeIf { it > 0L } ?: spec.estimatedSizeBytes

            var alreadyDone = 0L
            for (rf in files) {
                val finalFile = File(staging, rf.path)
                val partFile = File(staging, "${rf.path}.part")
                if (finalFile.isFile && (rf.size <= 0L || finalFile.length() == rf.size)) {
                    alreadyDone += finalFile.length()
                } else if (partFile.isFile) {
                    alreadyDone += partFile.length()
                }
            }
            val remaining = (totalBytes - alreadyDone).coerceAtLeast(0L)
            val available = availableStorageBytes(context)
            if (available >= 0L && available < remaining + STORAGE_HEADROOM_BYTES) {
                throw DownloadError("存储空间不足，至少需要 ${LocalModelCatalog.formatBytes(remaining + STORAGE_HEADROOM_BYTES)}")
            }
            publish(LocalModelDownloadSnapshot(
                state = LocalModelDownloadSnapshot.State.DOWNLOADING,
                downloadedBytes = alreadyDone,
                totalBytes = totalBytes,
                source = source,
            ))

            var downloaded = alreadyDone
            val speedAnchorTime = System.nanoTime()
            var speedAnchorBytes = alreadyDone
            var smoothedSpeed = 0L
            for (rf in files) {
                checkInterrupted()
                val finalFile = File(staging, rf.path)
                if (finalFile.isFile && (rf.size <= 0L || finalFile.length() == rf.size)) continue
                val parent = finalFile.parentFile
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    throw DownloadError("无法创建目录：${rf.path}")
                }
                val partFile = File(finalFile.path + ".part")
                val fileBase = downloaded
                val written = downloadSingleFile(spec, source, rf, partFile) { currentPartBytes ->
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastProgressMs >= 350L) {
                        lastProgressMs = nowMs
                        val totalNow = fileBase + currentPartBytes
                        val nowNs = System.nanoTime()
                        val dtNs = nowNs - speedAnchorTime
                        if (dtNs >= 400_000_000L) {
                            val delta = (totalNow - speedAnchorBytes).coerceAtLeast(0L)
                            val instant = (delta * 1_000_000_000L) / dtNs
                            smoothedSpeed = if (smoothedSpeed == 0L) instant else (smoothedSpeed * 6 + instant * 4) / 10
                            speedAnchorBytes = totalNow
                        }
                        publish(LocalModelDownloadSnapshot(
                            state = LocalModelDownloadSnapshot.State.DOWNLOADING,
                            downloadedBytes = totalNow,
                            totalBytes = totalBytes,
                            speedBytesPerSec = smoothedSpeed,
                            source = source,
                        ))
                    }
                }
                if (rf.size > 0L && written != rf.size) {
                    throw DownloadError("文件大小校验失败：${rf.path}")
                }
                if (finalFile.exists() && !finalFile.delete()) throw DownloadError("无法覆盖文件：${rf.path}")
                if (!partFile.renameTo(finalFile)) throw DownloadError("保存文件失败：${rf.path}")
                downloaded += written
                publish(LocalModelDownloadSnapshot(
                    state = LocalModelDownloadSnapshot.State.DOWNLOADING,
                    downloadedBytes = downloaded,
                    totalBytes = totalBytes,
                    speedBytesPerSec = smoothedSpeed,
                    source = source,
                ))
            }

            publish(LocalModelDownloadSnapshot(
                state = LocalModelDownloadSnapshot.State.VERIFYING,
                downloadedBytes = totalBytes,
                totalBytes = totalBytes,
                source = source,
            ))
            for (rf in files) {
                checkInterrupted()
                val file = File(staging, rf.path)
                if (!file.isFile || (rf.size > 0L && file.length() != rf.size)) throw DownloadError("模型文件不完整：${rf.path}")
                if (rf.sha256.length == 64) {
                    val actual = sha256Hex(file)
                    if (!rf.sha256.equals(actual, ignoreCase = true)) {
                        file.delete()
                        throw DownloadError("文件校验失败：${rf.path}，请重新下载")
                    }
                }
            }
            File(staging, LocalModelCatalog.MARKER_INCOMPLETE).delete()
            if (!LocalModelCatalog.isModelDirValid(staging)) throw DownloadError("下载目录缺少有效的 config.json 或模型图文件")
            LocalModelCatalog.deleteRecursively(target)
            if (!staging.renameTo(target)) throw DownloadError("安装模型到应用目录失败")
            _state.value = LocalModelDownloadSnapshot(
                state = LocalModelDownloadSnapshot.State.IDLE,
                downloadedBytes = 0L,
                totalBytes = 0L,
                source = source,
                updatedAt = System.currentTimeMillis(),
            )
        } catch (_: PausedSignal) {
            val partial = LocalModelCatalog.directorySizeBytes(staging)
            _state.value = LocalModelDownloadSnapshot(
                state = LocalModelDownloadSnapshot.State.PAUSED,
                downloadedBytes = partial,
                totalBytes = spec.estimatedSizeBytes,
                source = source,
                updatedAt = System.currentTimeMillis(),
            )
            LocalModelDownloadService.stop(context)
        } catch (_: CancelledSignal) {
            LocalModelCatalog.deleteRecursively(staging)
            _state.value = LocalModelDownloadSnapshot(
                state = LocalModelDownloadSnapshot.State.IDLE,
                source = source,
                updatedAt = System.currentTimeMillis(),
            )
            LocalModelDownloadService.stop(context)
        } catch (t: Throwable) {
            val msg = if (t is DownloadError) t.message ?: "下载失败" else "连接下载源失败，请重试"
            _state.value = LocalModelDownloadSnapshot(
                state = LocalModelDownloadSnapshot.State.FAILED,
                downloadedBytes = LocalModelCatalog.directorySizeBytes(staging),
                totalBytes = spec.estimatedSizeBytes,
                errorMessage = msg,
                source = source,
                updatedAt = System.currentTimeMillis(),
            )
            LocalModelDownloadService.stop(context)
        } finally {
            currentConn = null
            synchronized(lock) {
                if (worker === Thread.currentThread()) worker = null
            }
        }
    }

    private fun publish(snapshot: LocalModelDownloadSnapshot) {
        _state.value = snapshot.copy(updatedAt = System.currentTimeMillis())
    }

    private data class RemoteFile(val path: String, val size: Long, val sha256: String = "")

    private fun downloadSingleFile(
        spec: LocalModelSpec,
        source: LocalModelDownloadSource,
        rf: RemoteFile,
        partFile: File,
        onProgress: (Long) -> Unit
    ): Long {
        var existing = if (partFile.isFile) partFile.length() else 0L
        if (rf.size > 0L && existing == rf.size) {
            onProgress(existing)
            return existing
        }
        if (rf.size > 0L && existing > rf.size) {
            partFile.delete()
            existing = 0L
        }
        val url = if (source == LocalModelDownloadSource.MODELSCOPE) {
            LocalModelCatalog.modelScopeFileUrl(spec, rf.path)
        } else {
            LocalModelCatalog.huggingFaceFileUrl(source, spec, rf.path)
        }
        var useRange = existing > 0L && (rf.size < 0L || rf.size > 64L * 1024L)
        if (!useRange && existing > 0L) {
            partFile.delete()
            existing = 0L
        }
        var conn = openWithRedirects(url, if (useRange) existing else -1L)
        currentConn = conn
        try {
            var code = conn.responseCode
            if (code == 416 && rf.size > 0L && existing >= rf.size) {
                onProgress(existing)
                return existing
            }
            val contentRange = conn.getHeaderField("Content-Range")
            val rangeMatches = useRange && contentRange != null &&
                contentRange.trim().lowercase(Locale.ROOT).startsWith("bytes $existing-")
            var append: Boolean
            if ((code == HttpURLConnection.HTTP_PARTIAL || code == HttpURLConnection.HTTP_OK) && rangeMatches) {
                append = true
            } else if (code == HttpURLConnection.HTTP_OK && (!useRange || contentRange == null)) {
                append = false
                existing = 0L
            } else if ((code == HttpURLConnection.HTTP_OK || code == HttpURLConnection.HTTP_PARTIAL) && useRange) {
                conn.disconnect()
                partFile.delete()
                existing = 0L
                conn = openWithRedirects(url, -1L)
                currentConn = conn
                code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) throw DownloadError("下载源响应异常（HTTP $code）")
                append = false
            } else {
                throw DownloadError("下载源响应异常（HTTP $code）")
            }
            var written = existing
            onProgress(written)
            BufferedInputStream(conn.inputStream, 64 * 1024).use { input ->
                FileOutputStream(partFile, append).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        checkInterrupted()
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        written += read
                        onProgress(written)
                    }
                    out.flush()
                }
            }
            return written
        } finally {
            currentConn = null
            conn.disconnect()
        }
    }

    private fun fetchFileTree(spec: LocalModelSpec, source: LocalModelDownloadSource): List<RemoteFile> {
        return if (source == LocalModelDownloadSource.MODELSCOPE) {
            fetchModelScopeTree(spec)
        } else {
            val out = mutableListOf<RemoteFile>()
            fetchHuggingFaceTree(source, spec, "", out)
            out
        }
    }

    private fun fetchModelScopeTree(spec: LocalModelSpec): List<RemoteFile> {
        val body = httpGetString(LocalModelCatalog.modelScopeTreeUrl(spec))
        val root = JSONObject(body)
        if (!root.optBoolean("Success", false)) throw DownloadError("魔搭社区返回失败，可切换下载源重试")
        val data = root.optJSONObject("Data") ?: throw DownloadError("魔搭社区未返回文件列表")
        val files = data.optJSONArray("Files") ?: throw DownloadError("魔搭社区未返回文件列表")
        val result = mutableListOf<RemoteFile>()
        for (i in 0 until files.length()) {
            val item = files.optJSONObject(i) ?: continue
            if (item.optString("Type") != "blob") continue
            val rawPath = item.optString("Path").removePrefix("./")
            if (!LocalModelCatalog.shouldDownloadFile(rawPath)) continue
            result += RemoteFile(rawPath, item.optLong("Size", -1L), item.optString("Sha256"))
        }
        return result
    }

    private fun fetchHuggingFaceTree(
        source: LocalModelDownloadSource,
        spec: LocalModelSpec,
        subDir: String,
        out: MutableList<RemoteFile>
    ) {
        checkInterrupted()
        val body = httpGetString(LocalModelCatalog.huggingFaceTreeUrl(source, spec, subDir))
        val array = JSONArray(body)
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val type = item.optString("type")
            val path = item.optString("path")
            if (type == "directory" && path.isNotEmpty() && !path.startsWith(".")) {
                fetchHuggingFaceTree(source, spec, path, out)
                continue
            }
            if (type != "file" || !LocalModelCatalog.shouldDownloadFile(path)) continue
            val lfs = item.optJSONObject("lfs")
            val size = if (lfs != null) lfs.optLong("size", item.optLong("size", -1L)) else item.optLong("size", -1L)
            val sha = if (lfs != null) lfs.optString("oid") else ""
            out += RemoteFile(path, size, sha)
        }
    }

    private fun httpGetString(url: String): String {
        val conn = openWithRedirects(url, -1L)
        currentConn = conn
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw DownloadError("获取模型信息失败（HTTP $code）")
            BufferedInputStream(conn.inputStream).use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    checkInterrupted()
                    val read = input.read(buf)
                    if (read == -1) break
                    out.write(buf, 0, read)
                }
                return out.toString("UTF-8")
            }
        } finally {
            currentConn = null
            conn.disconnect()
        }
    }

    private fun openWithRedirects(initialUrl: String, rangeStart: Long): HttpURLConnection {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            checkInterrupted()
            val url = URL(currentUrl)
            val conn = url.openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept-Encoding", "identity")
            if (rangeStart > 0L) conn.setRequestProperty("Range", "bytes=$rangeStart-")
            currentConn = conn
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307, 308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrEmpty()) throw DownloadError("下载链接重定向异常")
                currentUrl = URL(url, location).toString()
                continue
            }
            return conn
        }
        throw DownloadError("下载重定向次数过多")
    }

    private fun checkInterrupted() {
        if (cancelRequested) throw CancelledSignal()
        if (pauseRequested) throw PausedSignal()
    }

    private fun hasActiveNetwork(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
            val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            true
        }
    }

    private fun availableStorageBytes(context: Context): Long = try {
        val dir = context.filesDir.apply { if (!exists()) mkdirs() }
        StatFs(dir.absolutePath).availableBytes
    } catch (_: Throwable) {
        -1L
    }

    private fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        BufferedInputStream(FileInputStream(file), 256 * 1024).use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                checkInterrupted()
                val read = input.read(buf)
                if (read == -1) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private class DownloadError(message: String) : IOException(message)
    private class PausedSignal : RuntimeException()
    private class CancelledSignal : RuntimeException()
}
