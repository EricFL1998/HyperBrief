package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.WeatherData

/**
 * 判断天气是否属于异常天气并生成提醒原因。
 * 只有返回非空结果时，上层才会生成 WeatherAlertCard 进入简报。
 */
object WeatherAlertClassifier {
    private val CONDITION_RULES = listOf(
        "暴雨" to listOf("暴雨", "大暴雨", "特大暴雨", "强降水", "强降雨", "短时强降水"),
        "暴雪" to listOf("暴雪", "大雪", "特大暴雪", "强降雪"),
        "雷电" to listOf("雷暴", "雷电", "强对流", "雷雨大风", "雷阵雨"),
        "冰雹" to listOf("冰雹"),
        "台风" to listOf("台风", "飓风", "龙卷风"),
        "沙尘" to listOf("沙尘暴", "强沙尘暴", "扬沙", "浮尘"),
        "大雾" to listOf("大雾", "浓雾", "强浓雾", "特强浓雾"),
        "雾霾" to listOf("重度霾", "严重霾", "雾霾", "霾"),
        "寒潮" to listOf("寒潮", "霜冻", "道路结冰", "冻雨", "雨凇", "结冰"),
        "高温" to listOf("酷热", "高温", "炙烤", "极端高温"),
        "大风" to listOf("大风", "狂风", "暴风", "烈风")
    )

    fun classify(data: WeatherData?): List<String> {
        data ?: return emptyList()
        val reasons = mutableListOf<String>()

        fun add(reason: String, keywordCheck: String = reason) {
            val text = reason.trim()
            if (text.isEmpty()) return
            if (reasons.any { it.contains(keywordCheck) || it == text }) return
            reasons.add(text.take(80))
        }

        val officialAlert = data.alert.trim()
        if (officialAlert.isNotEmpty()) add(officialAlert)

        val condition = data.condition.trim()
        val wind = data.wind.trim()
        CONDITION_RULES.forEach { (category, keywords) ->
            if (keywords.any { condition.contains(it) }) {
                add(category, category)
            }
        }
        if (wind.isNotEmpty()) {
            val windLevel = Regex("(\\d{1,2})\\s*级").find(wind)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if ((windLevel != null && windLevel >= 8) || listOf("台风", "飓风", "龙卷风", "暴风", "狂风").any { wind.contains(it) }) {
                add(if (windLevel != null && windLevel >= 8) "大风 ${windLevel}级" else "大风", "大风")
            }
        }

        data.tempMax?.takeIf { it >= 35 }?.let { add("高温 ${it}℃", "高温") }
        data.tempMin?.takeIf { it <= 0 }?.let { add("低温冰冻 ${it}℃", "低温") }
        data.tempDrop?.takeIf { it >= 8 }?.let { add("气温骤降 ${it}℃", "骤降") }
        data.tempDropText.trim().takeIf { it.isNotEmpty() }?.let { add(it, "骤降") }
        data.aqi?.takeIf { it >= 201 }?.let { add("空气严重污染（AQI $it）", "污染") }

        // alert 文本已涵盖的情形不重复添加同类原因，额外保留温度/污染等独立风险
        if (officialAlert.isNotEmpty()) {
            val filtered = reasons.filterNot { reason ->
                reason != officialAlert && listOf("暴雨", "暴雪", "雷电", "冰雹", "台风", "沙尘", "大雾", "雾霾", "寒潮", "高温", "大风", "低温", "骤降", "污染")
                    .any { keyword -> reason.contains(keyword) && officialAlert.contains(keyword) }
            }
            return if (filtered.isEmpty()) listOf(officialAlert) else filtered
        }
        return reasons
    }

    fun isAbnormal(data: WeatherData?): Boolean = classify(data).isNotEmpty()
}
