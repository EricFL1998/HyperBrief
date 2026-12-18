package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.*
import org.json.JSONObject

internal data class FocusNotificationPayload(
    val title: String,
    val summary: String,
    val countText: String,
    val detail: String
) {
    fun toFocusJson(): String {
        fun picture() = JSONObject().put("type", 1).put("pic", PICTURE_KEY)
        val island = JSONObject()
            .put("islandProperty", 1)
            .put("appContentDescription", "$title，$countText")
            .put("bigIslandArea", JSONObject()
                .put("imageTextInfoLeft", JSONObject().put("type", 1).put("picInfo", picture()))
                .put("imageTextInfoRight", JSONObject().put("type", 2)
                    .put("textInfo", JSONObject().put("title", title))))
            .put("smallIslandArea", JSONObject().put("picInfo", picture()))

        val template = JSONObject()
            .put("protocol", 1)
            .put("business", "hyperbrief")
            .put("scene", "template_v2")
            .put("ticker", title)
            .put("tickerPic", PICTURE_KEY)
            .put("tickerPicDark", PICTURE_KEY)
            .put("aodTitle", title)
            .put("aodPic", PICTURE_KEY)
            .put("enableFloat", true)
            .put("islandFirstFloat", true)
            .put("updatable", true)
            .put("param_island", island)
            .put("baseInfo", JSONObject()
                .put("type", 2)
                .put("title", title)
                .put("content", summary)
                .put("subContent", countText))
        return JSONObject().put("param_v2", template).toString()
    }

    companion object {
        const val PICTURE_KEY = "miui.focus.pic_hyperbrief"

        fun from(data: BriefingData): FocusNotificationPayload? {
            if (data.cards.isEmpty()) return null
            val title = when (data.timeSlot) {
                TimeSlot.MORNING -> "晨间简报"
                TimeSlot.AFTERNOON -> "午后简报"
                TimeSlot.NIGHT -> "睡前简报"
            }
            val categories = data.cards.map { card ->
                when (card) {
                    is MeetingCard -> "日程"
                    is TrainCard, is FlightCard -> "出行"
                    is WeatherCard -> "天气"
                    is SleepCard -> "睡眠"
                    is RainbowCard -> "健康"
                    is MijiaCard -> "智能家居"
                    is MusicCard -> "音乐"
                    is NewsCard -> "要闻"
                    is CommuteCard -> "通勤"
                }
            }.distinct().take(3).joinToString(" · ")
            val count = "${data.cards.size} 项内容"
            val detail = data.speechText.trim().ifBlank { "$categories · 点击查看" }
            val greeting = when (data.timeSlot) {
                TimeSlot.MORNING -> "早上好。"
                TimeSlot.AFTERNOON -> "下午好。"
                TimeSlot.NIGHT -> "晚上好。"
            }
            val summary = data.speechText.trim().removePrefix(greeting).trim()
                .substringBefore('。').trim().ifBlank { categories }
            return FocusNotificationPayload(title, summary, count, detail)
        }
    }
}
