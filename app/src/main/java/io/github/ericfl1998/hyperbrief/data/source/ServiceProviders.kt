package io.github.ericfl1998.hyperbrief.data.source

import android.content.Context
import android.content.pm.PackageManager

/**
 * 健康数据来源：不局限于小米运动健康，也支持三星 / OPPO / vivo 健康。
 * 非小米来源优先读取对应应用小组件通过 LSPosed 回传的文本快照。
 */
enum class HealthProvider(
    val key: String,
    val displayName: String,
    val packages: List<String>,
) {
    XIAOMI("xiaomi", "小米运动健康", listOf("com.mi.health")),
    SAMSUNG("samsung", "三星健康", listOf("com.sec.android.app.shealth")),
    OPPO("oppo", "OPPO 健康", listOf("com.coloros.health", "com.heytap.health", "com.oplus.health")),
    VIVO("vivo", "vivo 健康", listOf("com.vivo.health"));

    companion object {
        fun fromKey(key: String?): HealthProvider =
            entries.firstOrNull { it.key == key } ?: XIAOMI
    }
}

enum class MusicProvider(
    val key: String,
    val displayName: String,
    val packages: List<String>,
) {
    QQ_MUSIC("qq_music", "QQ音乐", listOf("com.tencent.qqmusic")),
    NETEASE("netease", "网易云音乐", listOf("com.netease.cloudmusic")),
    KUGOU("kugou", "酷狗音乐", listOf("com.kugou.android")),
    SODA("soda", "汽水音乐", listOf("com.luna.music"));

    companion object {
        fun fromKey(key: String?): MusicProvider =
            entries.firstOrNull { it.key == key } ?: if (key == "sogou") KUGOU else QQ_MUSIC
    }
}

/**
 * 汽车数据来源 App，可多选。目前接入小米汽车、比亚迪王朝/海洋、My BMW、理想汽车和小鹏汽车，后续可继续扩展。
 */
enum class CarProvider(
    val key: String,
    val displayName: String,
    val packages: List<String>,
) {
    XIAOMI("xiaomi", "小米汽车", listOf("com.mi.car.mobile")),
    BYD("byd_wangchao", "比亚迪王朝/海洋", listOf("com.byd.sea", "com.byd.aeri.caranywhere")),
    BMW("bmw", "My BMW", listOf("de.bmw.connected.mobile20.cn", "de.bmw.connected.mobile20.row")),
    LI_AUTO("li_auto", "理想汽车", listOf("com.chehejia.oc.m01")),
    XPENG("xpeng", "小鹏汽车", listOf("com.xiaopeng.mycarinfo"));

    companion object {
        fun fromKey(key: String?): CarProvider =
            entries.firstOrNull { it.key == key } ?: XIAOMI

        fun fromPackage(packageName: String?): CarProvider? =
            entries.firstOrNull { provider -> packageName in provider.packages }
    }
}

object ServiceProviderDetector {

    fun installedPackage(context: Context, packages: List<String>): String? {
        val packageManager = context.packageManager ?: return null
        for (packageName in packages) {
            try {
                packageManager.getPackageInfo(packageName, 0)
                return packageName
            } catch (_: PackageManager.NameNotFoundException) {
            } catch (_: Throwable) {
            }
        }
        return null
    }

    fun isInstalled(context: Context, packages: List<String>): Boolean =
        installedPackage(context, packages) != null
}
