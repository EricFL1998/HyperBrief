package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.MijiaDeviceAlert
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * 从米家设备快照和米家通知里识别设备异常。
 * 只有识别到异常设备时才返回结果，上层据此生成 MijiaAbnormalCard。
 */
object MijiaAbnormalDetector {
    private const val ALERT_MAX_AGE = 24 * 60 * 60_000L
    const val OFFLINE_ALERT_WINDOW_MS = 48 * 60 * 60_000L

    private val ABNORMAL_KEYWORDS = listOf(
        "异常", "故障", "离线", "掉线", "断连", "断开连接", "连接失败",
        "低电量", "电量低", "电量不足", "电量耗尽", "电量仅", "电量过低",
        "未关", "未关闭", "忘记关", "未锁", "未锁定", "门未关", "窗未关",
        "漏水", "渗水", "漏气", "烟雾", "报警", "告警", "火警",
        "到期", "过期", "失效", "不足", "需要更换", "请更换", "需更换", "更换滤芯",
        "滤芯寿命", "寿命不足", "耗材不足", "耗材即将", "即将用尽",
        "卡住", "堵塞", "错误", "失败", "过载", "短路", "高温", "低温",
        "满溢", "已满", "溢出", "水位低", "滤网脏", "污染"
    )

    private val LOW_BATTERY_KEYS = listOf("battery", "电量", "electric", "power", "battery_level", "batterylevel")
    private val CONSUMABLE_KEYS = listOf("filter", "滤芯", "滤网", "life", "remaining", "remain", "耗材", "寿命", "消耗")
    private val FAULT_BOOLEAN_KEYS = listOf("fault", "error", "abnormal", "alarm", "warn", "issue", "故障", "异常", "报警", "告警", "leak", "漏水", "door_open", "window_open")
    private val GENERIC_TITLES = setOf("米家", "小米", "米家提醒", "米家通知", "设备提醒", "智能家居", "米家设备", "米家服务")
    private val OFFLINE_WORDS = listOf("离线", "掉线", "断连", "断开连接", "连接失败")
    private val OFFLINE_WORD_REGEX = Regex("已?离线|掉线|断连|断开连接|连接失败")

    fun detect(
        deviceListJson: String?,
        suggestions: List<SuggestionEntry> = emptyList(),
        now: Long = System.currentTimeMillis(),
        offlineSince: Map<String, Long> = emptyMap(),
        offlineAlertWindowMs: Long = OFFLINE_ALERT_WINDOW_MS
    ): List<MijiaDeviceAlert> {
        val devices = parseDevices(deviceListJson)
        val alerts = mutableListOf<MijiaDeviceAlert>()

        for (device in devices) {
            val reasons = mutableListOf<String>()
            val subtitleOffline = OFFLINE_WORDS.any { device.subtitle.contains(it) }
            val offline = device.online == false || (device.online == null && subtitleOffline)
            if (offline) {
                val key = device.did.ifBlank { device.name }
                val since = offlineSince[key] ?: now
                if (now - since in 0..offlineAlertWindowMs) reasons.add("设备离线")
            }
            val subtitleNonOffline = device.subtitle.replace(OFFLINE_WORD_REGEX, "").trim()
            if (subtitleNonOffline.isNotBlank() && isAbnormalText(subtitleNonOffline)) {
                reasons.add(device.subtitle.trim().take(40))
            }
            reasons.addAll(issuesFromProperties(device.properties))
            val unique = reasons.distinct()
            if (unique.isNotEmpty()) {
                alerts.add(
                    MijiaDeviceAlert(
                        deviceId = device.did,
                        deviceName = device.name.ifBlank { "米家设备" },
                        issue = unique.joinToString("，").take(80),
                        detail = listOfNotNull(
                            device.subtitle.takeIf { it.isNotBlank() && it !in unique }?.take(60),
                            device.model.takeIf { it.isNotBlank() }?.let { "型号 $it" }
                        ).joinToString(" · ")
                    )
                )
            }
        }

        suggestions.filter { entry ->
            now - entry.timestamp in 0..ALERT_MAX_AGE && isMijiaSuggestion(entry)
        }.forEach { entry ->
            val title = entry.title.trim()
            val body = entry.body.trim()
            val text = listOf(title, body).filter { it.isNotBlank() }.joinToString(" ")
            if (text.isBlank() || !isAbnormalText(text)) return@forEach
            if (MijiaSuggestionParser.parse(title, body) != null) return@forEach

            val matched = findDevice(text, devices)
            val deviceName = matched?.name?.takeIf { it.isNotBlank() }
                ?: extractDeviceName(title, body)
            val nonOfflineText = text.replace(OFFLINE_WORD_REGEX, "").trim()
            val offlineOnly = OFFLINE_WORDS.any { text.contains(it) } && !isAbnormalText(nonOfflineText)
            if (offlineOnly) {
                val key = matched?.did?.takeIf { it.isNotBlank() } ?: deviceName
                val since = offlineSince[key] ?: now
                if (now - since !in 0..offlineAlertWindowMs) return@forEach
            }
            val issue = if (body.isNotBlank() && body != title) body.take(80) else title.take(80)
            val detail = if (title.isNotBlank() && title != issue && title !in GENERIC_TITLES) {
                title.take(60)
            } else {
                ""
            }
            val existingIndex = alerts.indexOfFirst { alert ->
                (matched != null && alert.deviceId.isNotBlank() && alert.deviceId == matched.did) ||
                    alert.deviceName == deviceName
            }
            if (existingIndex >= 0) {
                val existing = alerts[existingIndex]
                val mergedIssue = listOf(existing.issue, issue)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString("；")
                    .take(120)
                alerts[existingIndex] = existing.copy(
                    issue = mergedIssue,
                    detail = listOf(existing.detail, detail).filter { it.isNotBlank() }.distinct().joinToString(" · ").take(100)
                )
            } else {
                alerts.add(
                    MijiaDeviceAlert(
                        deviceId = matched?.did.orEmpty(),
                        deviceName = deviceName,
                        issue = issue,
                        detail = detail
                    )
                )
            }
        }

        return alerts.distinctBy { it.deviceId.ifBlank { it.deviceName } + ":" + it.issue }
            .take(4)
    }

    internal fun isAbnormalText(text: String?): Boolean {
        val value = text?.trim().orEmpty()
        if (value.isEmpty()) return false
        if (listOf("正常", "无异常", "没有异常", "无故障", "已关闭", "已锁定").any { value.contains(it) }) return false
        return ABNORMAL_KEYWORDS.any { value.contains(it, ignoreCase = true) }
    }

    private fun isMijiaSuggestion(entry: SuggestionEntry): Boolean =
        entry.category == SuggestionCategory.DEVICE ||
            entry.packageName == "com.xiaomi.smarthome" ||
            entry.packageName == "com.xiaomi.mihome"

    internal data class DeviceOnlineState(val key: String, val online: Boolean?)

    internal fun onlineStates(raw: String?): List<DeviceOnlineState> =
        parseDevices(raw).mapNotNull { device ->
            device.online?.let { online ->
                DeviceOnlineState(device.did.ifBlank { device.name }, online)
            }
        }

    private data class DeviceSnapshot(
        val did: String,
        val name: String,
        val online: Boolean?,
        val subtitle: String,
        val model: String,
        val properties: JSONObject?
    )

    private fun parseDevices(raw: String?): List<DeviceSnapshot> {
        if (raw.isNullOrBlank()) return emptyList()
        val root: Any = runCatching {
            if (raw.trimStart().startsWith("[")) JSONArray(raw) else JSONObject(raw)
        }.getOrNull() ?: return emptyList()
        val out = mutableListOf<DeviceSnapshot>()
        collectDevices(root, out)
        return out.distinctBy { it.did.ifBlank { it.name } }
    }

    private fun collectDevices(node: Any?, out: MutableList<DeviceSnapshot>) {
        when (node) {
            is JSONObject -> {
                val did = firstString(node, "did", "deviceId", "device_id")
                val name = firstString(node, "name", "deviceName", "device_name")
                if (did != null && name != null) {
                    val online = readOnline(node)
                    val subtitle = firstString(node, "subtitle", "status", "state", "statusText", "status_text").orEmpty()
                    val model = firstString(node, "model", "productModel", "product_model").orEmpty()
                    val properties = runCatching { node.optJSONObject("properties") }.getOrNull()
                        ?: runCatching { node.optString("properties").takeIf { it.startsWith("{") }?.let { JSONObject(it) } }.getOrNull()
                    out.add(DeviceSnapshot(did, name, online, subtitle, model, properties))
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectDevices(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) collectDevices(node.opt(i), out)
            }
            else -> Unit
        }
    }

    private fun readOnline(node: JSONObject): Boolean? {
        for (key in listOf("online", "isOnline", "is_online")) {
            if (!node.has(key) || node.isNull(key)) continue
            val value = node.opt(key)
            return when {
                value is Boolean -> value
                value is Number -> value.toInt() != 0
                value is String -> when (value.trim().lowercase()) {
                    "true", "1", "online", "在线" -> true
                    "false", "0", "offline", "离线" -> false
                    else -> null
                }
                else -> null
            }
        }
        return null
    }

    private fun issuesFromProperties(properties: JSONObject?): List<String> {
        if (properties == null) return emptyList()
        val issues = mutableListOf<String>()
        val keys = properties.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val value = properties.opt(key)
            val keyLower = key.lowercase()
            val valueText = value?.toString()?.trim().orEmpty()
            val combined = "$key $valueText"
            val number = valueText.toDoubleOrNull() ?: Regex("-?\\d+(?:\\.\\d+)?").find(valueText)?.value?.toDoubleOrNull()

            if (isAbnormalText(combined)) {
                val readable = valueText.takeIf { it.isNotBlank() && it.length <= 40 && it != "true" && it != "false" }
                issues.add(readable ?: "$key 异常")
                continue
            }
            if (value is Boolean && value && FAULT_BOOLEAN_KEYS.any { keyLower.contains(it) }) {
                issues.add("$key 异常")
                continue
            }
            if (number == null) continue
            if (LOW_BATTERY_KEYS.any { keyLower.contains(it) } && number in 0.0..19.0) {
                val percent = if (number <= 100.0) number.roundToInt() else number.roundToInt()
                issues.add("电量不足 $percent%")
            } else if (CONSUMABLE_KEYS.any { keyLower.contains(it) } && number in 0.0..10.0) {
                issues.add("耗材即将用尽（剩余 ${number.roundToInt()}%）")
            } else if (FAULT_BOOLEAN_KEYS.any { keyLower.contains(it) } && number != 0.0) {
                issues.add("$key 异常")
            }
        }
        return issues
    }

    private fun findDevice(text: String, devices: List<DeviceSnapshot>): DeviceSnapshot? =
        devices.filter { it.name.isNotBlank() && text.contains(it.name) }
            .maxByOrNull { it.name.length }

    private fun extractDeviceName(title: String, body: String): String {
        if (title.isNotBlank() && title !in GENERIC_TITLES) return title.take(24)
        val text = body.ifBlank { title }
            .replace(Regex("^(今天|今晚|昨晚|刚才|刚刚|你的|您的|家中|家里|检测到|发现)+"), "")
            .trim()
        val matched = KNOWN_DEVICE_REGEX.find(text)?.value?.trim()
        if (!matched.isNullOrBlank()) return matched.take(16)
        val candidate = text.substringBefore("，").substringBefore(",")
            .substringBefore("。").substringBefore("：").substringBefore(":")
            .substringBefore("提醒").substringBefore("通知")
            .trim()
        return candidate.takeIf { it.isNotBlank() }?.take(16) ?: "米家设备"
    }

    private val KNOWN_DEVICE_REGEX = Regex(
        "(?:客厅|卧室|主卧|次卧|厨房|卫生间|阳台|书房|餐厅|玄关|儿童房|老人房|办公室)?[\\u4e00-\\u9fffA-Za-z0-9]{0,8}" +
            "(?:空调|冰箱|洗衣机|净水器|扫地机器人|扫地机|门锁|摄像头|净化器|加湿器|灯具|灯|插座|窗帘|热水器|路由器|音箱|电视|电饭煲|风扇|传感器|晾衣架)"
    )

    private fun firstString(obj: JSONObject, vararg keys: String): String? {
        keys.forEach { key ->
            val value = obj.optString(key, "")
            if (value.isNotBlank()) return value
        }
        return null
    }
}
