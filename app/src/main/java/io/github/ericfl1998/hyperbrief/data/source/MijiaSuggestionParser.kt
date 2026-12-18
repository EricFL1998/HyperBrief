package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.MijiaActionData
import org.json.JSONArray
import org.json.JSONObject

/**
 * 米家设备建议既可以来自通知文本，也可以由端侧模型/LSPosed 直接注入。
 * 这里负责把「关闭客厅的电脑」这类自然语言动作拆成设备名、动作与目标状态。
 */
object MijiaSuggestionParser {

    private val CLOSE_PREFIXES = listOf("关闭", "关掉", "关上", "关")
    private val OPEN_PREFIXES = listOf("开启", "打开", "启动", "开")

    fun parse(title: String?, body: String?): MijiaActionData? {
        val rawAction = title?.trim().orEmpty().ifEmpty { body?.trim().orEmpty() }
        if (rawAction.isEmpty()) return null
        // HyperMind 会把标题与描述用「；」拼在一起，动作只取第一句
        val actionName = rawAction
            .substringBefore("；")
            .substringBefore(";")
            .substringBefore("，")
            .substringBefore("。")
            .trim()
        if (actionName.isEmpty()) return null

        val targetState = when {
            OPEN_PREFIXES.any { actionName.startsWith(it) } -> true
            CLOSE_PREFIXES.any { actionName.startsWith(it) } -> false
            else -> return null
        }

        val deviceName = extractDeviceName(actionName)
        if (deviceName.isEmpty()) return null

        return MijiaActionData(
            deviceId = "",
            deviceName = deviceName,
            actionName = actionName,
            suggestionText = body.orEmpty().trim(),
            isExecutable = false,
            targetState = targetState
        )
    }

    internal fun extractDeviceName(action: String): String {
        var text = action.trim()
        CLOSE_PREFIXES.forEach { text = text.removePrefix(it) }
        OPEN_PREFIXES.forEach { text = text.removePrefix(it) }
        text = text.trim()
        text = text.removeSuffix("电源").removeSuffix("开关").trim()
        if (text.endsWith("的")) text = text.dropLast(1)
        // 「客厅的电脑」→「电脑」，保留房间前缀但去掉结构助词
        val parts = text.split("的").map { it.trim() }.filter { it.isNotEmpty() }
        return parts.lastOrNull().orEmpty()
    }
}

/**
 * 解析米家 IMiuiService.getDeviceList() 返回的 JSON，按设备名匹配 did。
 * 不同版本字段名不一致（did / deviceId / name / deviceName），这里做容错遍历。
 */
object MijiaDeviceResolver {

    fun findDeviceId(deviceListJson: String?, deviceName: String): String? {
        if (deviceListJson.isNullOrBlank() || deviceName.isBlank()) return null
        return try {
            val root: Any = if (deviceListJson.trimStart().startsWith("[")) {
                JSONArray(deviceListJson)
            } else {
                JSONObject(deviceListJson)
            }
            val candidates = mutableListOf<Pair<String, String>>()
            collectDevices(root, candidates)
            candidates.firstOrNull { (_, name) -> name == deviceName }?.first
                ?: candidates.firstOrNull { (_, name) -> name.contains(deviceName) || deviceName.contains(name) }?.first
        } catch (_: Throwable) {
            null
        }
    }

    private fun collectDevices(node: Any?, out: MutableList<Pair<String, String>>) {
        when (node) {
            is JSONObject -> {
                val did = firstString(node, "did", "deviceId", "device_id")
                val name = firstString(node, "name", "deviceName", "device_name")
                if (did != null && name != null) {
                    out.add(did to name)
                }
                node.keys().forEach { key -> collectDevices(node.opt(key), out) }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectDevices(node.opt(i), out)
                }
            }
        }
    }

    private fun firstString(obj: JSONObject, vararg keys: String): String? {
        keys.forEach { key ->
            val value = obj.optString(key, "")
            if (value.isNotBlank()) return value
        }
        return null
    }
}
