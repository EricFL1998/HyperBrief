package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.CarCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.FlightCard
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.data.model.MijiaAbnormalCard
import io.github.ericfl1998.hyperbrief.data.model.MijiaCard
import io.github.ericfl1998.hyperbrief.data.model.MusicCard
import io.github.ericfl1998.hyperbrief.data.model.NewsCard
import io.github.ericfl1998.hyperbrief.data.model.TimeSlot
import io.github.ericfl1998.hyperbrief.data.model.TrainCard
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
        个人简报决策规则（按重要程度判断，优先级从高到低；必须综合多张卡片和组合信号判断，不要孤立看单卡）：
        1. 必选卡不得遗漏，每张卡最多出现一次；可选卡可省略，米家建议和普通通勤最多各保留一张。
        2. 区分出行方式，不要对飞机/火车套用驾车规则：
           - 驾车通勤/驾车前往日程：重点看实时路况、建议出发时间（leaveBy）和目的地；30 分钟内出发时通勤卡排第一，目标日程/行程紧随；2 小时内出门时天气卡明显前移。
           - 驾车前往车站/机场：既要保留驾车出发建议，也要服务后续火车/航班；提醒停车和进站时间。
           - 火车出行：至少提前 ${TravelDepartureAdvisor.TRAIN_ARRIVE_BEFORE_MINUTES} 分钟到站，重点展示车次、出发时间、检票口、候车室、座位和建议出发时间；保留目的地天气卡并紧邻该行程，播报带出到达站天气和穿衣建议。
           - 飞机出行：至少提前 ${TravelDepartureAdvisor.FLIGHT_ARRIVE_BEFORE_MINUTES} 分钟到机场，通常比火车更早进入优先队列；重点展示航班号、起飞时间、航站楼/值机柜台、登机口、座位和建议出发时间；保留目的地天气卡并紧邻该行程，播报带出目的地天气和穿衣建议。
           - 只有 upcoming 中存在驾车路段（驾车通勤/驾车日程/驾车去车站机场）时才考虑车辆空调建议；纯火车/航班出行不要建议车控。
        3. 异常优先：异常天气 > 米家设备异常 > 车辆电量告急/低续航 > 其他异常；异常卡排前并在播报中提醒。
        4. 时段规则：早起/晨间（05:00–11:00）最优先展示睡眠卡和天气卡，二者排在最前；如果候选中有“异常天气”卡，排在最前且不得遗漏；工作日有去公司/单位的通勤卡时，紧跟在睡眠卡、天气卡之后并进入前三，优先于音乐、新闻、活动、快递。晚间（18:00 后）降低睡眠卡，优先音乐、设备建议、次日安排。
        5. 居家与快递：晚间、周末或最近到家且存在未取快递时，把快递卡提到前面，优先于音乐、新闻、活动；已到驿站/快递柜的比在途的更靠前。只有状态原文明确包含“待取/取件/驿站/快递柜/丰巢/已到/到达”时才能说已到，其余只能说在路上/运输中。
        6. 远途出行：有远途火车或航班时保留“目的地天气”卡，并紧邻对应的行程卡；播报自然带出目的地天气和穿衣建议。
        7. 内容选择：音乐至少两首（有两首以上时）最多 ${MAX_MUSIC_SELECTION} 首，新闻最多 ${MAX_NEWS_SELECTION} 条并尽量覆盖至少 ${MIN_NEWS_SOURCES} 家媒体；结合健康压力信号与长期偏好，避免重复新闻和编造候选外内容。
        8. 小米汽车：结合天气、车外温度（outsideTempC/ambientTempC）、车内温度（insideTempC）和 upcoming 行程判断是否即将用车；只有需要驾车时才判断是否适合提前开空调：冬天很冷且车内偏冷 -> carClimate="heat"，夏天很热且车内偏热 -> carClimate="cool"，否则 carClimate="none"；选择 heat/cool 时该卡会变成空调控制并在播报中提醒提前开启空调。
        9. 组合场景智能推理（必须参考“组合信号”）：
           - 回家/居家 + 待取快递：快递卡前移，播报自然提醒到家顺路取件；明确区分已到可取与在路上。
           - 回家/居家 + 车辆低电量/低续航且未充电：车辆卡前移，提醒到家后尽快充电；正在充电时按正常信息展示，不重复制造电量焦虑。
           - 即将出发 + 车辆低电量/低续航：车辆卡优先，提醒出发前充电或确认续航；即将驾车出发 + 车内外温差大时再结合空调规则。
           - 即将出门 + 天气风险：天气卡与对应出行卡一起靠前，播报同时带出天气和出发时间。
           - 压力偏高 + 居家/晚间：音乐和新闻偏向舒缓、积极内容。
           - 运动与恢复：最近运动数据只作为分析背景，用于调整音乐/新闻的舒缓程度、活动推荐权重等；不要生成运动卡片，也不要在卡片摘要或播报中直接展示/朗读运动数据；有紧急出行或车辆低电量时仍以安全和出行为先。
           - 异常天气与米家设备异常必须和用户行程组合分析：例如门锁或设备低电量 + 即将出门 -> 出发前更换电池并可顺路买电池；滤芯耗材将尽 + 出门 -> 顺路购买或尽快下单；风雨/寒潮 + 门窗未关 -> 出门前关窗收衣；雾霾 + 净化器异常 -> 优先处理净化器和关窗；漏水/漏气/烟雾/门未关等安全异常任何时段都最高优先级立即处理。
           - 多条同时存在时按紧急度和时间顺序综合排序，并在播报里简洁串联，不要机械地逐张卡片罗列。
    """.trimIndent()

    fun priorityRubric(): String = """
        优先级评分标准（0-100，越高越靠前）：
        - 90-100：30 分钟内出发/开始的驾车通勤或日程；火车出发前 ${TrainUrgency.TRAIN_MINUTES} 分钟内或航班起飞前 ${TrainUrgency.FLIGHT_MINUTES} 小时内；异常天气；米家设备异常；车辆电量≤10% 或低续航告急。
        - 75-89：2 小时内出发的驾车安排；即将出行的火车/航班；有风险的天气；车辆电量≤20% 或适合提前开空调；晨间睡眠与天气。
        - 60-74：一般通勤、日程、音乐、要闻。
        - 40-59：活动、在途快递、米家建议。
        - 0-39：价值较低的补充内容，可不展示。
    """.trimIndent()

    private object TrainUrgency {
        const val TRAIN_MINUTES = 90
        const val FLIGHT_MINUTES = 3
    }

    fun cardRules(card: BriefingCard, slot: TimeSlot, now: Long): String = buildString {
        appendLine(timeFocus(slot, now))
        appendLine(priorityRubric())
        appendLine(
            if (required(card)) "- 该卡片为必选卡，include 必须为 true。"
            else "- 该卡片为可选卡，根据当前场景判断 include 为 true 或 false。"
        )
        appendLine("- summary 为不超过 30 字的自然口语摘要，只依据卡片和场景数据，不出现“卡片”等标签词，不编造。")
        appendLine("- 必须结合场景信号和组合信号综合判断，不要孤立评价单卡：例如回家+待取快递应前移快递，回家+车辆低电量应前移车辆并提醒充电，即将出门+天气风险应同时前移天气和出行卡。")
        appendLine("- 若场景包含最近运动，仅把它作为分析背景调整音乐/新闻取向或推荐权重，不要生成运动卡片，也不要在摘要中直接展示或朗读运动数据。")
        when (card) {
            is CarCard -> appendLine(
                "- 小米汽车：结合天气、车外温度（outsideTempC/ambientTempC）、车内温度（insideTempC）和场景中的 upcoming 行程，判断用户是否即将用车和是否适合提前开空调。只有 upcoming 中存在驾车路段（驾车通勤、驾车前往日程、驾车前往车站/机场）时才考虑开空调；如果只是乘火车/航班且没有驾车路段，返回 carClimate=\"none\"。需要驾车且冬天很冷、车内偏冷 -> carClimate=\"heat\"；夏天很热、车内偏热 -> carClimate=\"cool\"；否则 carClimate=\"none\"。"
            )
            is CommuteCard -> appendLine(
                "- 出行方式：${JourneyClassifier.of(card)?.label ?: "驾车通勤"}。重点依据实时路况、建议出发时间 leaveBy 和目的地判断优先级；驾车通勤/日程优先展示路况和出发建议，驾车去车站/机场还要兼顾后续火车/航班。"
            )
            is MeetingCard -> appendLine(
                "- 日程：有地点或出发时间时按驾车前往处理，结合 startTime 和 leaveBy 判断；开始越近优先级越高。"
            )
            is TrainCard -> appendLine(
                "- 火车出行：${JourneyClassifier.prepLabel(JourneyMode.TRAIN)}；重点保留车次、出发时间、出发/到达站、检票口、候车室、座位和建议出发时间，结合目的地天气；这不是驾车出行。"
            )
            is FlightCard -> appendLine(
                "- 飞机出行：${JourneyClassifier.prepLabel(JourneyMode.FLIGHT)}，通常比火车更早进入优先队列；重点保留航班号、起飞时间、机场、值机柜台、登机口、座位和建议出发时间，结合目的地天气；这不是驾车出行。"
            )
            is MijiaAbnormalCard -> appendLine(
                "- 米家设备异常：结合场景信号给出可执行建议，尤其设备低电量/耗材将尽 + 即将出门时提示出发前处理并可顺路购买对应电池或耗材；安全类异常（漏水/漏气/烟雾/门窗未关）始终最高优先级。如果已有 contextHint，请在摘要里体现其核心建议。"
            )
            is WeatherAlertCard -> appendLine(
                "- 异常天气：结合是否即将出门、出行方式和米家设备异常给出应对建议（雨具/提前出发/保暖/防晒/口罩/航班延误等），并优先于普通天气卡。"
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
