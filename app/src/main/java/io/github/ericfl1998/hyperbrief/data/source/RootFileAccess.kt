package io.github.ericfl1998.hyperbrief.data.source

import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * root 文件读取封装。使用 `su -M` 进入全局挂载命名空间，避免应用隔离命名空间看不到其他 App 的数据目录。
 */
internal object RootFileAccess {
    @Volatile
    private var unavailableUntil = 0L

    fun resetAvailability() {
        unavailableUntil = 0L
    }

    fun readText(path: String, maxBytes: Int = 8 * 1024 * 1024): String? =
        readBytes(path, maxBytes)?.toString(Charsets.UTF_8)

    fun readBytes(path: String, maxBytes: Int = 8 * 1024 * 1024): ByteArray? =
        run("/system/bin/cat ${quote(path)}", maxBytes = maxBytes)

    fun list(dir: String, timeoutMs: Long = 3500L): List<String> {
        val output = run("/system/bin/ls -1 ${quote(dir)} 2>/dev/null", timeoutMs = timeoutMs)
            ?.toString(Charsets.UTF_8) ?: return emptyList()
        return output.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun listEntries(dir: String): List<Pair<String, Boolean>> {
        val output = run("/system/bin/ls -1p ${quote(dir)} 2>/dev/null")
            ?.toString(Charsets.UTF_8) ?: return emptyList()
        return output.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            if (line.endsWith("/")) line.removeSuffix("/") to true else line to false
        }
    }

    fun run(command: String, timeoutMs: Long = 3500L, maxBytes: Int = 8 * 1024 * 1024): ByteArray? {
        val now = System.currentTimeMillis()
        if (now < unavailableUntil) return null
        return try {
            val process = ProcessBuilder(suBinary(), "-M", "-c", command).redirectErrorStream(false).start()
            val output = ByteArrayOutputStream()
            var overflow = false
            val outThread = Thread({
                runCatching {
                    process.inputStream.use { input ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            if (output.size() + read > maxBytes) {
                                overflow = true
                                runCatching { process.destroy() }
                                break
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
            }, "HyperBrief-RootOut").apply {
                isDaemon = true
                start()
            }
            val errThread = Thread({
                runCatching { process.errorStream.use { it.readBytes() } }
            }, "HyperBrief-RootErr").apply {
                isDaemon = true
                start()
            }
            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished || overflow) {
                runCatching { process.destroy() }
                if (!finished) unavailableUntil = now + 30_000L
                return null
            }
            outThread.join(500)
            errThread.join(200)
            if (process.exitValue() != 0) return null
            output.toByteArray()
        } catch (t: Throwable) {
            Log.w("HyperBrief-Car", "root command failed: ${t.message}")
            unavailableUntil = now + 30_000L
            null
        }
    }

    fun suBinary(): String =
        listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/data/adb/ksu/bin/su")
            .firstOrNull { File(it).exists() } ?: "su"

    private fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
