package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import io.github.ericfl1998.hyperbrief.data.model.CarData

/**
 * My BMW 车辆数据读取入口。
 *
 * 车辆状态由运行在 My BMW 进程内的 [BmwCarDataHook] 解密后回传并存入 [CarDataStore]；
 * 车型名称位于 root 可读的 rapidos vehicleprofile Hive 缓存中，用于补全卡片标题。
 */
internal object BmwCarDataReader {
    const val CACHE_FILE_NAME = "hyperbrief_bmw_car.json"
    private const val MAX_AGE_MS = 24 * 60 * 60_000L
    @Volatile
    private var modelCache: String? = null
    @Volatile
    private var lastModelAttempt = 0L

    fun read(context: Context, now: Long = System.currentTimeMillis()): CarData? {
        val stored = readHookFile(now)
            ?: CarDataStore(context).read(CarProvider.BMW, now)
            ?: return null
        if (stored.model.isNotBlank()) return stored
        val model = readModel() ?: return stored
        return stored.copy(model = model)
    }

    private fun readHookFile(now: Long): CarData? {
        for (packageName in CarProvider.BMW.packages) {
            val path = "/data/user/0/$packageName/cache/$CACHE_FILE_NAME"
            val raw = RootFileAccess.readText(path, 64 * 1024) ?: continue
            val data = CarDataCodec.decode(raw) ?: continue
            if (data.updatedAt > 0L && now - data.updatedAt > MAX_AGE_MS) continue
            return data
        }
        return null
    }

    private fun readModel(): String? {
        modelCache?.let { return it }
        val now = System.currentTimeMillis()
        if (now - lastModelAttempt < 10 * 60_000L) return null
        lastModelAttempt = now
        for (packageName in CarProvider.BMW.packages) {
            val path = "/data/user/0/$packageName/cache/rapidos_cache/rapidoscache_vehicleapiclient.hive"
            val bytes = RootFileAccess.readBytes(path, 256 * 1024) ?: continue
            val text = String(bytes, Charsets.ISO_8859_1)
            val index = text.indexOf("vehicleprofile_v5_")
            if (index < 0) continue
            val window = text.substring(index, minOf(text.length, index + 4096))
            val runs = Regex("""[\x20-\x7e]{2,}""").findAll(window).map { it.value }.toList()
            val modelIndex = runs.indexOfFirst { it == "model" || it.endsWith("model") }
            val candidate = runs.getOrNull(modelIndex + 1)
                ?.trim()
                ?.takeIf { it.length in 2..40 && it.any { ch -> ch.isLetterOrDigit() } }
            if (candidate != null) {
                modelCache = candidate
                return candidate
            }
        }
        return null
    }
}
