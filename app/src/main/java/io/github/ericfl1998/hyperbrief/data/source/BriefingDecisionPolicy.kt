package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.CarCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.MijiaAbnormalCard
import io.github.ericfl1998.hyperbrief.data.model.MijiaCard
import io.github.ericfl1998.hyperbrief.data.model.MusicCard
import io.github.ericfl1998.hyperbrief.data.model.NewsCard
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import io.github.ericfl1998.hyperbrief.data.model.WeatherAlertCard
import java.time.Instant
import java.time.ZoneId

/**
 * 简报 LLM 决策规则的唯一来源。
 *
 * 全局规划与逐卡分析都从这里取规则、阈值和输出格式，避免多处 prompt
 * 各自维护一套互相冲突的约束。确定性排序兜底也复用同一组时间/必选策略。
 */
internal object BriefingDecisionPolicy {
    const val URGENT_LEAVE_MINUTES = 30L
    const val LEAVING_SOON_MINUTES = 120L
    const val MORNING_FIRST_HOUR = 5
    const val MORNING_LAST_HOUR = 11
    const val EVENING_HOUR = 18
    const val MAX_MUSIC_SELECTION = 6
    const val MIN_MUSIC_SELECTION = 2
    const val MAX_NEWS_SELECTION = 6
    const val MIN_NEWS_SOURCES = 2

    fun required(card: BriefingCard): Boolean = when (card) {
        is MijiaCard -> false
        is MijiaAbnormalCard -> true
        is WeatherAlertCard -> true
        is CommuteCard -> card.targetId.isNotBlank()
        else -> true
    }

    fun timeFocus(slot: TimeSlot, now: Long): String {
        val hour = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour
        return when (slot) {
            TimeSlot.MORNING -> "晨间关注昨晚睡眠、今天的天气、日程和出行计划。"
            TimeSlot.AFTERNOON -> if (hour >= EVENING_HOUR) {
                "傍晚/晚间关注接下来发生的日程、出行、当天活动进度与实时要闻；降低昨晚睡眠的排序优先级。"
            } else {
                "午后关注接下来发生的日程、出行、当天活动进度与实时要闻；降低昨晚睡眠的排序优先级。"
            }
            TimeSlot.NIGHT -> "晚间关注睡前准备、次日安排、近期出行和当天活动总结；优先适合睡前放松的音乐与设备建议，降低昨晚睡眠记录的排序优先级。"
        }
    }

    fun globalRules(): String = """
        个人简报决策规则（按重要程度判断，优先级从高到低）：
        1. 必选卡不得遗漏，每张卡最多出现一次；可选卡可省略，米家建议和普通通勤最多各保留一张。
        2. 紧急出行：30 分钟内出发或开始的通勤/行程/日程，通勤卡排第一，目标行程/日程卡紧随，天气卡紧随其后；2 小时内出门时，天气卡明显前移，尤其有雨雪、降温、大风、雾霾或预警时，对应的通勤/行程/日程卡保持靠前。
        3. 异常优先：异常天气 > 米家设备异常 > 车辆电量告急/低续航 > 其他异常；异常卡排前并在播报中提醒。
        4. 时段规则：早起/晨间（05:00–11:00）最优先展示睡眠卡和天气卡，二者排在最前；如果候选中有“异常天气”卡，排在最前且不得遗漏；工作日有去公司/单位的通勤卡时，紧跟在睡眠卡、天气卡之后并进入前三，优先于音乐、新闻、活动、快递。晚间（18:00 后）降低睡眠卡，优先音乐、设备建议、次日安排。
        5. 居家与快递：晚间、周末或最近到家且存在未取快递时，把快递卡提到前面，优先于音乐、新闻、活动；已到驿站/快递柜的比在途的更靠前。只有状态原文明确包含“待取/取件/驿站/快递柜/丰巢/已到/到达”时才能说已到，其余只能说在路上/运输中。
        6. 远途出行：有远途火车或航班时保留“目的地天气”卡，并紧邻对应的行程卡；播报自然带出目的地天气和穿衣建议。
        7. 内容选择：音乐至少两首（有两首以上时）最多 6 首，新闻最多 6 条并尽量覆盖至少两家媒体；结合健康压力信号与长期偏好，避免重复新闻和编造候选外内容。
        8. 小米汽车：结合天气、车外温度（outsideTempC/ambientTempC）、车内温度（insideTempC）和近期行程判断是否即将用车；冬天很冷且车内偏冷 -> carClimate="heat"，夏天很热且车内偏热 -> carClimate="cool"，否则 carClimate="none"；选择 heat/cool 时该卡会变成空调控制并在播报中提醒提前开启空调。
    """.trimIndent()

    fun priorityRubric(): String = """
        优先级评分标准（0-100，越高越靠前）：
        - 90-100：30 分钟内出发/开始的通勤、行程或日程；异常天气；米家设备异常；车辆电量≤10% 或低续航告急。
        - 75-89：2 小时内出发/开始的安排；有风险的天气；车辆电量≤20% 或适合提前开空调；晨间睡眠与天气。
        - 60-74：一般通勤、日程、音乐、要闻。
        - 40-59：活动、在途快递、米家建议。
        - 0-39：价值较低的补充内容，可不展示。
    """.trimIndent()

    fun cardRules(card: BriefingCard, slot: TimeSlot, now: Long): String = buildString {
        appendLine(timeFocus(slot, now))
        appendLine(priorityRubric())
        appendLine(
            if (required(card)) "- 该卡片为必选卡，include 必须为 true。"
            else "- 该卡片为可选卡，根据当前场景判断 include 为 true 或 false。"
        )
        appendLine("- summary 为不超过 30 字的自然口语摘要，只依据卡片和场景数据，不出现“卡片”等标签词，不编造。")
        when (card) {
            is CarCard -> appendLine(
                "- 小米汽车：结合天气、车外温度（outsideTempC/ambientTempC）、车内温度（insideTempC）和场景中的 upcoming 行程，判断用户是否即将用车和是否适合提前开空调。冬天很冷且车内偏冷、即将用车 -> carClimate=\"heat\"；夏天很热且车内偏热、即将用车 -> carClimate=\"cool\"；否则 carClimate=\"none\"。"
            )
            is MusicCard -> appendLine(
                "- 音乐：若 include=true，用 music 返回按推荐顺序排列的歌曲 ID，最多 ${MAX_MUSIC_SELECTION} 首；有两首以上时至少 ${MIN_MUSIC_SELECTION} 首，结合健康压力和长期偏好。"
            )
            is NewsCard -> appendLine(
                "- 新闻：若 include=true，用 news 返回按重要性和时效排列的新闻 ID，最多 ${MAX_NEWS_SELECTION} 条；有多个媒体时尽量覆盖至少 ${MIN_NEWS_SOURCES} 家，避免重复。"
            )
            else -> Unit
        }
    }.trim()

    fun cardOutputSchema(card: BriefingCard): String {
        val fields = buildList {
            add("\"cardId\":\"c0\"")
            add("\"include\":true")
            add("\"priority\":70")
            add("\"summary\":\"不超过30字的口语摘要\"")
            when (card) {
                is CarCard -> add("\"carClimate\":\"none\"")
                is MusicCard -> add("\"music\":[\"m0\",\"m1\"]")
                is NewsCard -> add("\"news\":[\"n0\",\"n1\"]")
                else -> Unit
            }
        }
        return "{${fields.joinToString(",")}}"
    }

    fun retryInstruction(card: BriefingCard): String {
        val extra = when (card) {
            is CarCard -> "、carClimate"
            is MusicCard -> "、music"
            is NewsCard -> "、news"
            else -> ""
        }
        return "严格只输出一个完整 JSON 对象，不要解释，字段只包含 cardId、include、priority、summary$extra。"
    }
}
