package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import io.github.ericfl1998.hyperbrief.data.model.CarData

/**
 * 理想汽车车辆数据读取入口：
 * 1. Hook 写入的 cache 文件（桌面小组件文本 / MMKV 状态 JSON）；
 * 2. root 扫描理想汽车 App 的 MMKV、SharedPreferences、数据库缓存；
 * 3. 最近一次 HyperBrief 本地缓存。
 */
internal object LiAutoCarDataReader {
    private val HINTS = listOf(
        "residuebattery", "currentbattery", "batteryendurance", "totalendurance",
        "endurancestatus", "vehenergy", "widget_vehicle_status", "chargestatus",
        "chargesetting", "vehicleName", "batteryEnduranceMileage"
    )

    fun read(context: Context, now: Long = System.currentTimeMillis()): CarData? =
        CarRootReader.read(context, CarProvider.LI_AUTO, HINTS, LiAutoCarDataParser::parse)
            ?: CarDataStore(context).read(CarProvider.LI_AUTO, now)
}
