package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.CarCard
import io.github.ericfl1998.hyperbrief.data.model.MijiaAbnormalCard
import io.github.ericfl1998.hyperbrief.data.model.MijiaDeviceAlert
import io.github.ericfl1998.hyperbrief.data.model.WeatherAlertCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherData
import java.time.Instant
import java.time.ZoneId

/**
 * 把多条独立信号组合成更智能的场景提示，例如：
 * 回家 + 待取快递、回家 + 车辆低电量、出门 + 坏天气、压力高 + 晚间居家等。
 */
internal object BriefingCombinationAdvisor {
    fun build(cards: List<BriefingCard>, situation: BriefingSituation, now: Long): List<String> {
        val result = mutableListOf<String>()
        val weatherAlertCard = cards.filterIsInstance<WeatherAlertCard>().firstOrNull()
        val weatherData = weatherAlertCard?.data ?: cards.filterIsInstance<WeatherCard>().firstOrNull()?.data
        val weatherAlerts = weatherAlertCard?.alerts.orEmpty()
        val weatherText = weatherText(weatherData, weatherAlerts)
        val rainy = listOf("雨", "雷", "台风", "暴雨", "强对流", "阵雨").any { weatherText.contains(it) }
        val snowy = listOf("雪", "寒潮", "结冰", "霜冻", "冻雨", "低温冰冻").any { weatherText.contains(it) }
        val hot = listOf("高温", "酷热", "炙烤", "热浪").any { weatherText.contains(it) } ||
            (weatherData?.tempMax != null && weatherData.tempMax >= 35)
        val polluted = listOf("霾", "雾", "沙尘", "污染").any { weatherText.contains(it) } ||
            (weatherData?.aqi != null && weatherData.aqi >= 151)
        val windy = listOf("大风", "台风", "暴风", "狂风", "龙卷风").any { weatherText.contains(it) }
        val weatherSevere = situation.weatherBad || weatherAlerts.isNotEmpty() || rainy || snowy || hot || polluted || windy
        val carCard = cards.filterIsInstance<CarCard>().firstOrNull()
        val car = carCard?.data
        val carAssessment = carCard?.let { SmartCarAdvisor.assess(it.data, it.provider) }
        val charging = car?.chargeState?.let { it > 0 } == true
        val carLow = carAssessment?.let { it.condition == CarCondition.CRITICAL || it.condition == CarCondition.WARNING } == true
        val tireWarnings = car?.let { TirePressureParser.lowWarnings(it.toTirePressureReading()) }.orEmpty()
        val batteryText = car?.batteryPercent?.let { "电量 $it%" }
            ?: car?.fuelPercent?.let { "油量 $it%" }.orEmpty()
        val rangeText = (car?.remainingRangeKm ?: car?.realRangeKm)?.let { "续航 $it 公里" }.orEmpty()
        val tireText = tireWarnings.joinToString("，") { "${it.positionLabel} ${formatBar(it.kpa)}" }
        val carStateText = listOfNotNull(
            batteryText.takeIf { it.isNotBlank() },
            rangeText.takeIf { it.isNotBlank() },
            tireText.takeIf { it.isNotBlank() }?.let { "胎压异常（$it）" },
            if (charging) "正在充电" else null
        ).joinToString("，")
        val homeContext = situation.atHome || situation.homeReason.isNotBlank()
        val localHour = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour

        if (homeContext && situation.pendingParcels > 0) {
            val arrived = if (situation.arrivedParcels > 0) {
                "其中 ${situation.arrivedParcels} 个已到驿站/快递柜"
            } else {
                "均仍在路上/运输中"
            }
            result += "回家/居家 + 待取快递 ${situation.pendingParcels} 个（$arrived）：把快递卡提前，播报自然提醒取件；只有明确已到才能说已到可取。"
        }
        if (homeContext && car != null && tireWarnings.isNotEmpty()) {
            result += "回家/居家 + 车辆胎压异常（$carStateText）：把车辆卡提前，提醒检查轮胎和补气，不要只按低电量话术提醒充电。"
        }
        if (homeContext && car != null && carLow && !charging && tireWarnings.isEmpty()) {
            result += "回家/居家 + 车辆状态偏低（$carStateText）：把车辆卡提前，提醒到家后尽快充电或补能。"
        }
        if (homeContext && car != null && charging) {
            result += "回家/居家 + 车辆正在充电（$carStateText）：车辆卡按正常充电信息展示，不必重复制造电量焦虑。"
        }
        if (situation.leavingSoon && car != null && tireWarnings.isNotEmpty()) {
            result += "即将出发 + 车辆胎压异常（$carStateText）：优先展示车辆卡，提醒出发前检查胎压并补气。"
        }
        if (situation.leavingSoon && car != null && carLow && !charging && tireWarnings.isEmpty()) {
            result += "即将出发 + 车辆状态偏低（$carStateText）：优先展示车辆卡，提醒出发前充电或确认续航。"
        }
        if (situation.leavingSoon && car != null && car.insideTempC != null && car.outsideTempC != null) {
            val cold = (car.outsideTempC <= 10 && car.insideTempC <= 20)
            val hot = (car.outsideTempC >= 30 && car.insideTempC >= 26)
            if (cold || hot) {
                result += "即将出发 + 车内外温差明显（车外 ${car.outsideTempC.toInt()}℃，车内 ${car.insideTempC.toInt()}℃）：结合上方出行方式判断是否提前开空调，纯飞机/火车出行且无驾车路段时不要建议车控。"
            }
        }
        if (situation.leavingSoon && situation.weatherBad) {
            result += "即将出门 + 天气风险：天气卡与对应出行卡一起靠前，播报同时带出天气和出发时间。"
        }
        if (situation.atHome && situation.weatherBad) {
            result += "居家 + 天气风险：天气变化仍需保留在简报中，但不必压过已到快递或低电量车辆提醒。"
        }
        if (situation.leavingSoon && weatherSevere) {
            if (rainy) {
                result += "异常天气（降雨/雷电/台风）+ 即将出门：提示带伞或雨具，提前出发预留交通时间，避免涉水；有火车/航班时提醒关注延误。"
            }
            if (snowy) {
                result += "寒潮/雨雪 + 即将出门：提示穿暖防滑，驾车预留除冰和路况时间并考虑提前热车；火车/航班提前出发。"
            }
            if (hot) {
                result += "高温 + 即将出门：提示防晒补水，驾车出发前可提前开空调降温，避免长时间暴晒。"
            }
            if (polluted) {
                result += "雾霾/空气污染 + 即将出门：提示戴口罩、减少户外停留，驾车注意能见度；居家时优先关窗和使用净化器。"
            }
            if (windy) {
                result += "大风/台风 + 出行：提示关注航班/火车延误或停运，减少高空和户外停留。"
            }
        }
        val mijiaAlerts = cards.filterIsInstance<MijiaAbnormalCard>().flatMap { it.alerts }
        if (mijiaAlerts.isNotEmpty()) {
            val hint = mijiaSmartHint(mijiaAlerts, weatherData, weatherAlerts, situation)
            if (hint.isNotBlank()) {
                result += "米家设备异常 + 当前情境：${hint.trimEnd('。')}；结合用户即将出门/居家等场景给出具体处理或购买建议，不要只复述设备名称。"
            }
            val alertText = mijiaAlerts.joinToString(" ") { alertText(it) }
            val lowBattery = mijiaAlerts.filter(::isLowBatteryAlert)
            val consumable = mijiaAlerts.filter(::isConsumableAlert)
            val security = mijiaAlerts.filter(::isSecurityAlert)
            if (lowBattery.isNotEmpty() && situation.leavingSoon) {
                result += "设备低电量 + 即将出门：在播报中提示出发前更换/充电，并可顺路购买对应电池；如果是智能门锁低电量，务必带备用钥匙或充电宝。"
            }
            if (lowBattery.isNotEmpty() && (snowy || hot)) {
                result += "低电量设备 + 低温/高温天气：电池掉电更快，尽快更换，必要时出门顺路买电池。"
            }
            if (consumable.isNotEmpty() && situation.leavingSoon) {
                result += "滤芯/耗材即将用尽 + 即将出门：提示顺路购买或尽快下单更换。"
            }
            if (security.isNotEmpty()) {
                result += "居家安全异常 + ${if (situation.leavingSoon) "即将出门" else "当前居家"}：漏水/漏气/门窗未关/烟雾等必须最高优先级立即检查处理，确认安全后再离开。"
            }
            if ((rainy || windy) && listOf("窗", "晾衣", "阳台").any { alertText.contains(it) }) {
                result += "异常天气（风雨）+ 门窗/晾衣设备异常：提醒出门前关窗、收好阳台衣物，避免雨水倒灌。"
            }
            if (polluted && listOf("净化器", "新风", "滤芯", "滤网").any { alertText.contains(it) }) {
                result += "雾霾/污染 + 空气净化设备异常：优先处理净化器或滤芯问题，关窗减少外出。"
            }
            if ((snowy || coldWeather(weatherData)) && listOf("热水器", "取暖", "地暖", "空调", "浴霸").any { alertText.contains(it) }) {
                result += "低温/寒潮 + 取暖或热水设备异常：尽快处理，避免影响取暖和热水。"
            }
        }
        if (situation.stressHigh && (situation.atHome || localHour >= BriefingDecisionPolicy.EVENING_HOUR || localHour < BriefingDecisionPolicy.MORNING_FIRST_HOUR)) {
            result += "健康压力偏高 + 居家/晚间：音乐和新闻优先舒缓、积极、放松的内容，避免紧张负面题材。"
        }
        if (situation.leavingSoon && situation.pendingParcels > 0 && situation.arrivedParcels > 0) {
            result += "即将出门 + 有已到驿站的快递：在出门前提醒顺路取件，快递卡适当靠前。"
        }
        val workout = situation.latestWorkout?.takeIf { it.hasData }
        if (workout != null) {
            val sinceEnd = now - workout.endTime
            val name = workout.displayName.ifBlank { "运动" }
            val duration = workout.durationMinutes
            if (sinceEnd in 0L..3L * 60 * 60_000L) {
                val minutes = (sinceEnd / 60_000L).coerceAtLeast(0L)
                result += "最近刚运动完（${minutes} 分钟前结束 $name ${duration} 分钟）：仅作为分析背景，可让音乐/新闻更偏向舒缓、降低高强度活动推荐；不要生成运动卡片，也不要在摘要或播报中直接提到这次运动。"
            } else if (sameLocalDate(workout.endTime, now)) {
                result += "今天已经运动过（${name} ${duration} 分钟）：仅用于调整内容取向和避免重复鼓励高强度训练，不要直接播报或展示运动数据。"
            } else if (sinceEnd in 0L..7L * 24 * 60 * 60_000L) {
                val days = (sinceEnd / (24L * 60 * 60_000L)).coerceAtLeast(1L)
                result += "最近一次运动在 $days 天前（${name} ${duration} 分钟）：仅作分析背景，不要编造今天运动，也不要直接在摘要或播报中展示。"
            }
        }
        return result
    }

    fun weatherSmartHint(
        alerts: List<String>,
        weather: WeatherData?,
        situation: BriefingSituation
    ): String {
        val text = weatherText(weather, alerts)
        val tips = buildList {
            if (listOf("雨", "雷", "台风", "暴雨", "强对流", "阵雨").any { text.contains(it) }) {
                add(if (situation.leavingSoon) "带好雨具，提前出发预留交通时间" else "外出记得带伞")
            }
            if (listOf("雪", "寒潮", "结冰", "霜冻", "冻雨", "低温冰冻").any { text.contains(it) } || coldWeather(weather)) {
                add("注意保暖防滑，驾车预留除冰时间")
            }
            if (listOf("高温", "酷热", "炙烤", "热浪").any { text.contains(it) } || (weather?.tempMax != null && weather.tempMax >= 35)) {
                add("注意防晒补水，驾车可提前降温")
            }
            if (listOf("霾", "雾", "沙尘", "污染").any { text.contains(it) } || (weather?.aqi != null && weather.aqi >= 151)) {
                add("外出戴口罩，减少户外停留")
            }
            if (listOf("大风", "台风", "暴风", "狂风", "龙卷风").any { text.contains(it) }) {
                add("关注航班/火车延误，减少户外停留")
            }
        }
        return tips.distinct().take(2).joinToString("；").let { if (it.isBlank()) "" else "$it。" }
    }

    fun mijiaSmartHint(
        alerts: List<MijiaDeviceAlert>,
        weather: WeatherData?,
        weatherAlerts: List<String>,
        situation: BriefingSituation
    ): String {
        if (alerts.isEmpty()) return ""
        val lowBattery = alerts.filter(::isLowBatteryAlert)
        val lockBattery = lowBattery.firstOrNull { alertText(it).contains("锁") }
        val consumable = alerts.filter(::isConsumableAlert)
        val security = alerts.filter(::isSecurityAlert)
        val offline = alerts.filter(::isOfflineAlert)
        val weatherText = weatherText(weather, weatherAlerts)
        val cold = coldWeather(weather) || listOf("寒潮", "暴雪", "低温", "结冰", "霜冻").any { weatherText.contains(it) }
        val hints = buildList {
            security.firstOrNull()?.let { alert ->
                val name = alert.deviceName.ifBlank { "米家设备" }
                val issue = alert.issue.ifBlank { "安全异常" }
                add(if (situation.leavingSoon) "${name}${issue}，出门前先处理并确认安全" else "${name}${issue}，请立即检查处理")
            }
            if (lockBattery != null) {
                val name = lockBattery.deviceName.ifBlank { "智能门锁" }
                add(if (situation.leavingSoon) "${name}电量不足，出门前更换电池或带备用钥匙，可顺路买门锁电池" else "${name}电量不足，建议尽快更换电池并备好电池")
            } else if (lowBattery.isNotEmpty()) {
                val device = lowBattery.first().deviceName.ifBlank { "设备" }
                val batteryTip = if (situation.leavingSoon) "出发前更换/充电，可顺路买对应电池" else "尽快购买/更换电池"
                add("${device}${lowBattery.first().issue.ifBlank { "电量不足" }}，$batteryTip")
                if (cold) add("低温会加快电池掉电，低电量设备尽快处理")
            }
            consumable.firstOrNull()?.let { alert ->
                val device = alert.deviceName.ifBlank { "设备" }
                val action = if (situation.leavingSoon) "可顺路购买或出门后下单更换" else "建议尽快购买/更换耗材"
                add("${device}${alert.issue.ifBlank { "耗材即将用尽" }}，$action")
            }
            if (offline.isNotEmpty() && situation.leavingSoon) {
                val device = offline.first().deviceName.ifBlank { "米家设备" }
                add("${device}离线，出门前确认设备状态和网络")
            }
        }
        return hints.distinct().take(2).joinToString("；").let { if (it.isBlank()) "" else "$it。" }
    }

    fun isLowBatteryAlert(alert: MijiaDeviceAlert): Boolean {
        val text = alertText(alert)
        return listOf("低电量", "电量不足", "电量低", "电量耗尽", "电量仅", "电量过低", "电量即将", "没电", "即将没电")
            .any { text.contains(it) } ||
            (text.contains("电池") && listOf("低", "不足", "耗尽", "没电", "更换").any { text.contains(it) })
    }

    fun isConsumableAlert(alert: MijiaDeviceAlert): Boolean {
        val text = alertText(alert)
        return listOf("耗材", "滤芯", "滤网", "寿命不足", "寿命即将", "即将用尽", "到期", "过期", "需要更换", "请更换", "需更换", "更换滤芯")
            .any { text.contains(it) }
    }

    fun isSecurityAlert(alert: MijiaDeviceAlert): Boolean {
        val text = alertText(alert)
        return listOf("漏水", "渗水", "漏气", "烟雾", "报警", "告警", "火警", "未关", "未关闭", "忘记关", "未锁", "未锁定", "门未关", "窗未关", "满溢", "溢出")
            .any { text.contains(it) }
    }

    private fun isOfflineAlert(alert: MijiaDeviceAlert): Boolean {
        val text = alertText(alert)
        return listOf("离线", "掉线", "断连", "断开连接", "连接失败").any { text.contains(it) }
    }

    private fun alertText(alert: MijiaDeviceAlert): String =
        listOf(alert.deviceName, alert.issue, alert.detail).joinToString(" ")

    private fun weatherText(weather: WeatherData?, weatherAlerts: List<String>): String =
        (weatherAlerts + listOfNotNull(weather?.alert, weather?.condition, weather?.wind)).joinToString(" ")

    private fun coldWeather(weather: WeatherData?): Boolean =
        (weather?.tempMin != null && weather.tempMin <= 5) || (weather?.temp != null && weather.temp <= 5)

    private fun sameLocalDate(first: Long, second: Long): Boolean {
        val zone = ZoneId.systemDefault()
        return Instant.ofEpochMilli(first).atZone(zone).toLocalDate() == Instant.ofEpochMilli(second).atZone(zone).toLocalDate()
    }
}
