package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

object RootAccess {
    fun request(context: Context, timeoutMs: Long = 15_000L): Boolean {
        val ok = executeSu("id && appops set ${context.packageName} 10020 allow", timeoutMs)
        if (ok) RootFileAccess.resetAvailability()
        BriefingPreferences(context).rootGranted = ok
        return ok
    }

    fun ensureLockScreenDisplay(context: Context, timeoutMs: Long = 8_000L): Boolean {
        return executeSu("id && appops set ${context.packageName} 10020 allow", timeoutMs)
    }

    private fun executeSu(command: String, timeoutMs: Long): Boolean {
        val su = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/data/adb/ksu/bin/su")
            .firstOrNull { File(it).exists() } ?: "su"
        return try {
            val process = ProcessBuilder(su, "-M", "-c", command).redirectErrorStream(true).start()
            val output = ByteArrayOutputStream()
            val reader = Thread({
                runCatching {
                    process.inputStream.use { input -> input.copyTo(output) }
                }
            }, "HyperBrief-RootAccess").apply {
                isDaemon = true
                start()
            }
            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                runCatching { process.destroy() }
                false
            } else {
                reader.join(500)
                process.exitValue() == 0 && String(output.toByteArray(), Charsets.UTF_8).contains("uid=0")
            }
        } catch (t: Throwable) {
            Log.w("HyperBrief-Car", "root request failed: ${t.message}")
            false
        }
    }
}
