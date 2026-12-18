package io.github.ericfl1998.hyperbrief.hook

import android.app.AndroidAppHelper
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import io.github.ericfl1998.hyperbrief.data.source.WeatherSnapshotCodec
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.util.concurrent.Executors

/**
 * 小米天气（com.miui.weather2）。
 *
 * 天气 provider 虽然 exported，但 `query` 对第三方 UID 返回 null（只对白名单应用开放），
 * 因此由运行在天气进程内的 hook 以自身 UID 查询同一 provider，再把结果回传 HyperBrief。
 */
internal object WeatherBridge {

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "HyperBrief-WeatherBridge").apply { isDaemon = true }
    }

    @Volatile
    private var lastPayload: String? = null

    fun push(context: Context, payload: String) {
        if (payload == lastPayload) return
        lastPayload = payload
        executor.execute {
            try {
                context.contentResolver.call(
                    VoiceStateProvider.CONTENT_URI,
                    VoiceStateProvider.METHOD_WEATHER,
                    payload,
                    null
                )
            } catch (t: Throwable) {
                XposedBridge.log("[HyperBrief-Hook] Weather push failed: ${t.message}")
            }
        }
    }
}

internal object WeatherLocalReader {

    private val WEATHER_URI: Uri = Uri.parse("content://weather/weather")

    fun read(context: Context): String? {
        return try {
            context.contentResolver.query(WEATHER_URI, null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val temp = value(cursor, "temperature")
                val feel = value(cursor, "feel_temperature")
                val high = value(cursor, "tmphighs")
                val low = value(cursor, "tmplows")
                val range = value(cursor, "temperature_range")
                val condition = value(cursor, "description") ?: value(cursor, "weathernamesfrom")
                val wind = value(cursor, "wind")
                val city = value(cursor, "city_name")
                val aqi = value(cursor, "aqilevel")

                val rangeNumbers = Regex("-?\\d+").findAll(range.orEmpty())
                    .mapNotNull { it.value.toIntOrNull() }.toList()
                val min = low?.let(::parseInt) ?: rangeNumbers.getOrNull(0)
                val max = high?.let(::parseInt) ?: rangeNumbers.getOrNull(1)
                val aqiValue = aqi?.let(::parseInt)

                WeatherSnapshotCodec.encode(
                    io.github.ericfl1998.hyperbrief.data.model.WeatherData(
                        temp = temp?.let(::parseInt),
                        condition = condition.orEmpty(),
                        feelTemp = feel?.let(::parseInt),
                        wind = wind.orEmpty(),
                        tempMin = min,
                        tempMax = max,
                        city = city.orEmpty(),
                        aqi = aqiValue,
                        aqiText = aqiTextOf(aqiValue)
                    )
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseInt(raw: String): Int? = Regex("-?\\d+").find(raw)?.value?.toIntOrNull()

    private fun aqiTextOf(aqi: Int?): String = when {
        aqi == null -> ""
        aqi <= 50 -> "优"
        aqi <= 100 -> "良"
        aqi <= 150 -> "轻度污染"
        aqi <= 200 -> "中度污染"
        aqi <= 300 -> "重度污染"
        else -> "严重污染"
    }

    private fun value(cursor: android.database.Cursor, column: String): String? {
        val index = cursor.getColumnIndex(column)
        if (index < 0 || cursor.isNull(index)) return null
        return try {
            when (cursor.getType(index)) {
                android.database.Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index).toString()
                android.database.Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index).toString()
                else -> cursor.getString(index)
            }
        } catch (_: Throwable) {
            null
        }
    }
}

open class WeatherDataPusher : XC_MethodHook() {

    override fun afterHookedMethod(param: MethodHookParam) {
        val context: Context = try {
            AndroidAppHelper.currentApplication()
        } catch (_: Throwable) {
            null
        } ?: return

        val handler = Handler(Looper.getMainLooper())
        handler.post {
            WeatherLocalReader.read(context)?.let { WeatherBridge.push(context, it) }
        }
    }
}

open class WeatherDataHook {

    open fun hook(classLoader: ClassLoader) {
        // 天气 App 启动完成后立即推送一次，并每 15 分钟刷新
        try {
            XposedHelpers.findAndHookMethod(
                "android.app.Application",
                classLoader,
                "onCreate",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val context = param.thisObject as? Context ?: return
                        val handler = Handler(Looper.getMainLooper())
                        val task = object : Runnable {
                            override fun run() {
                                WeatherLocalReader.read(context)?.let { WeatherBridge.push(context, it) }
                                handler.postDelayed(this, 15 * 60 * 1000L)
                            }
                        }
                        handler.postDelayed(task, 2_000L)
                    }
                }
            )
            XposedBridge.log("[HyperBrief-Hook] Weather hook installed")
        } catch (t: Throwable) {
            XposedBridge.log("[HyperBrief-Hook] Weather hook failed: ${t.message}")
        }
    }
}
