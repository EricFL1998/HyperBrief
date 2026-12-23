package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.CarCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.ExpressCard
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
           - 行程卡均为已购票/已支付订单（booked=true，ticketStatus 为已支付/已购买），严禁在 advice 或 speech 中建议买票、抢票、购票或“别忘了买票/订票”；只提醒检票、候车、登机、出发时间或带好证件。
           - 只有 upcoming 中存在驾车路段（驾车通勤/驾车日程/驾车去车站机场）时才考虑车辆空调建议；纯火车/航班出行不要建议车控。
           - 多段行程/换乘：同一天连续的多张火车/航班卡属于同一行程，必须全部保留并按出发时间顺序排列，不要只保留其中一段。
        3. 异常优先：异常天气 > 米家设备异常 > 车辆电量告急/低续航/胎压告急 > 其他异常；异常卡排前并在播报中提醒。
        4. 时段规则：早起/晨间（05:00–11:00）最优先展示睡眠卡和天气卡，二者排在最前；如果候选中有“异常天气”卡，排在最前且不得遗漏；工作日有去公司/单位的通勤卡时，紧跟在睡眠卡、天气卡之后并进入前三，优先于音乐、新闻、活动、快递。晚间（18:00 后）降低睡眠卡，优先音乐、设备建议、次日安排。
        5. 居家与快递：晚间、周末或最近到家且存在未取快递时，把快递卡提到前面，优先于音乐、新闻、活动；已到驿站/快递柜的比在途的更靠前。只有状态原文明确包含“待取/取件/驿站/快递柜/丰巢/已到/到达”时才能说已到，其余只能说在路上/运输中。
        6. 远途出行：有远途火车或航班时保留“目的地天气”卡，并紧邻对应的行程卡；播报自然带出目的地天气和穿衣建议。
        7. 内容选择：音乐至少两首（有两首以上时）最多 ${MAX_MUSIC_SELECTION} 首，新闻最多 ${MAX_NEWS_SELECTION} 条并尽量覆盖至少 ${MIN_NEWS_SOURCES} 家媒体；结合健康压力信号与长期偏好，避免重复新闻和编造候选外内容。
        8. 车辆：支持小米汽车、比亚迪王朝/海洋和 My BMW，结合天气、车外温度（outsideTempC/ambientTempC）、车内温度（insideTempC）、胎压（tirePressureKpa/tireWarnings）和 upcoming 行程判断车辆状态及是否即将用车；胎压偏低/告急时优先提示检查轮胎并补气，不能只按低电量提醒充电。只有需要驾车时才判断是否适合提前开空调：冬天很冷且车内偏冷 -> carClimate="heat"，夏天很热且车内偏热 -> carClimate="cool"，否则 carClimate="none"；选择 heat/cool 时该卡会变成空调控制并在播报中提醒提前开启空调。
        9. 组合推理：必须依据场景中的 signals 与 combinationSignals 独立信号自行组合判断，不要孤立看单卡。可以跨天气、行程/出行方式、快递、车辆、米家设备、健康压力和最近运动等信号推断用户真正需要什么，并给出对应的优先级和 advice。例如设备低电量/耗材不足 + 即将出门时应提示出发前处理并顺路购买；异常天气应结合行程和米家异常给出雨具、提前出发、保暖、关窗等建议。安全类异常（漏水/漏气、烟雾/报警、门窗未关/未锁）任何时段都最高优先级。禁止编造 signals 中不存在的信息，禁止输出设备控制指令。
        10. 建议输出：在 advices 中只给需要行动的卡片写 advice（不超过 40 字、可执行的一句话）和 urgency（low/normal/high/critical），安全类异常用 critical，不需要行动的卡片可省略。
        11. 时间远近：必须依据卡片中的 when、daysUntil、hoursUntil 判断距离现在的远近。当天、明天或 48 小时内的行程、日程和出发提醒优先排前；3 天以上的远期行程仍要保留，但要排在天气、日程、快递、音乐等当天事项之后，不要因为它是必选出行卡就放在很前面。
    """.trimIndent()

}
