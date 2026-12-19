package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import io.github.ericfl1998.hyperbrief.data.model.CarData

/**
 * 小鹏汽车车辆数据读取入口：
 * 1. Hook 写入的 cache 文件（桌面小组件文本 / MMKV 状态 JSON）；
 * 2. root 扫描小鹏汽车 App 的 XpMMKV、SharedPreferences、Room 数据库缓存；
 * 3. 最近一次 HyperBrief 本地缓存。
 */
internal object XpengCarDataReader {
    private val HINTS = listOf(
        "batterysoc", "chargesoc", "chargeinfo", "availabledistance", "remainingrange",
        "odometerinfo", "chargingstate", "chargestate", "chargestatus", "totalmileage",
        "tpms", "tirepressure", "fuelAvailableDistance"
    )

    fun read(context: Context, now: Long = System.currentTimeMillis()): CarData? =
        CarRootReader.read(context, CarProvider.XPENG, HINTS, XpengCarDataParser::parse)
            ?: CarDataStore(context).read(CarProvider.XPENG, now)
}
