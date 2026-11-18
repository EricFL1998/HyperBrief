package com.xiaomi.nowbrief.data.model

sealed interface BriefingCard {
    val id: String
}

data class MeetingCard(
    override val id: String,
    val title: String,
    val startTime: Long,
    val endTime: Long = startTime + 3600000L,
    val location: String = ""
) : BriefingCard

data class TrainCard(
    override val id: String,
    val trainNo: String,
    val depTime: Long,
    val arrTime: Long = depTime + 7200000L,
    val fromStation: String = "",
    val toStation: String = "",
    val checkInGate: String = "",
    val waitingRoom: String = "",
    val seat: String = ""
) : BriefingCard

data class FlightCard(
    override val id: String,
    val flightNo: String,
    val depTime: Long,
    val arrTime: Long = depTime + 7200000L,
    val depAirport: String = "",
    val arrAirport: String = "",
    val boardingGate: String = "",
    val counter: String = "",
    val seat: String = ""
) : BriefingCard

data class WeatherCard(
    override val id: String = "weather",
    val data: WeatherData = WeatherData()
) : BriefingCard

data class SleepCard(
    override val id: String = "sleep",
    val data: SleepRecord = SleepRecord()
) : BriefingCard

data class RainbowCard(
    override val id: String = "rainbow",
    val data: RainbowRingsData = RainbowRingsData()
) : BriefingCard

data class MijiaCard(
    override val id: String = "mijia",
    val data: MijiaActionData = MijiaActionData()
) : BriefingCard

data class MusicCard(
    override val id: String = "music",
    val data: MusicRecommendData = MusicRecommendData()
) : BriefingCard

data class NewsCard(
    override val id: String = "news",
    val data: NewsItemData = NewsItemData()
) : BriefingCard

data class CommuteCard(
    override val id: String = "commute",
    val data: CommuteData = CommuteData()
) : BriefingCard

data class SleepRecord(
    val score: Int = 0,
    val durationMinutes: Int = 0,
    val deepSleepMinutes: Int = 0,
    val remSleepMinutes: Int = 0,
    val lightSleepMinutes: Int = 0,
    val restingHeartRate: Int = 0
)

data class RainbowRingsData(
    val calories: Int = 0,
    val caloriesTarget: Int = 500,
    val steps: Int = 0,
    val stepsTarget: Int = 8000,
    val standHours: Int = 0,
    val standHoursTarget: Int = 12,
    val activeMinutes: Int = if (standHours > 0) standHours else 0,
    val activeMinutesTarget: Int = 40
)

/**
 * 温度统一使用可空整数：null 表示数据源未提供，0 表示真实的 0℃。
 */
data class WeatherData(
    val temp: Int? = null,
    val condition: String = "",
    val feelTemp: Int? = null,
    val wind: String = "",
    val tempMin: Int? = null,
    val tempMax: Int? = null,
    val city: String = "",
    val aqi: Int? = null,
    val aqiText: String = "",
    val alert: String = "",
    val tempDrop: Int? = null,
    val tempDropText: String = ""
) {
    val hasTemperature: Boolean get() = temp != null
    val hasAqi: Boolean get() = aqi != null && aqi >= 0
    val effectiveTempDropText: String
        get() = when {
            tempDropText.isNotBlank() -> tempDropText
            tempDrop != null && tempDrop > 0 -> "骤降 ${tempDrop}℃"
            else -> ""
        }
}

data class CommuteData(
    val durationMinutes: Int = 0,
    val routeName: String = "",
    val condition: String = "",
    val suggestion: String = ""
) {
    val routeSummary: String get() = routeName
    val trafficCondition: String get() = condition
    val avoidCongestionSuggestion: String get() = suggestion
}

data class TravelTicketData(
    val ticketType: String = "",
    val code: String = "",
    val depTime: Long = 0L,
    val gate: String = "",
    val fromStation: String = "",
    val toStation: String = "",
    val waitingRoom: String = "",
    val platform: String = "",
    val seat: String = ""
) {
    val isFlight: Boolean get() = ticketType.equals("FLIGHT", ignoreCase = true)
    val number: String get() = code
    val seatOrGate: String get() = gate
}

data class MijiaActionData(
    val deviceId: String = "",
    val deviceName: String = "",
    val actionName: String = "",
    val suggestionText: String = "",
    val isExecutable: Boolean = true,
    val targetState: Boolean = false
) {
    val title: String get() = actionName
    val summary: String get() = suggestionText.ifBlank { actionName }
}

data class MusicRecommendData(
    val songTitle: String = "",
    val artist: String = "",
    val coverUrl: String = "",
    val tag: String = ""
) {
    val curatorNote: String get() = tag
}

data class NewsDigestData(
    val headlines: List<String> = emptyList()
)

data class NewsItemData(
    val title: String = "",
    val source: String = "",
    val publishTimeAgo: String = "",
    val relatedHeadlines: List<String> = emptyList()
)
