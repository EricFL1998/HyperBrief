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
    val checkInGate: String = ""
) : BriefingCard

data class FlightCard(
    override val id: String,
    val flightNo: String,
    val depTime: Long,
    val arrTime: Long = depTime + 7200000L,
    val depAirport: String = "",
    val arrAirport: String = "",
    val boardingGate: String = ""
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
    val restingHeartRate: Int = 58
)

data class RainbowRingsData(
    val calories: Int = 0,
    val caloriesTarget: Int = 500,
    val steps: Int = 0,
    val stepsTarget: Int = 8000,
    val standHours: Int = 0,
    val standHoursTarget: Int = 12
)

data class WeatherData(
    val temp: Int = 0,
    val condition: String = "",
    val feelTemp: Int = 0,
    val wind: String = "",
    val tempMin: Int = 0,
    val tempMax: Int = 0,
    val city: String = "海淀区",
    val aqi: Int = 28,
    val aqiText: String = "优"
)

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
    val toStation: String = ""
) {
    val isFlight: Boolean get() = ticketType.equals("FLIGHT", ignoreCase = true)
    val number: String get() = code
    val seatOrGate: String get() = gate
}

data class MijiaActionData(
    val deviceId: String = "living_room_pc",
    val deviceName: String = "客厅电脑",
    val actionName: String = "关闭客厅电脑",
    val suggestionText: String = "",
    val isExecutable: Boolean = true,
    val targetState: Boolean = false
) {
    val title: String get() = actionName
    val summary: String get() = suggestionText.ifBlank { "💻 $deviceName · 当前已运行 2.5 小时" }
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
    val publishTimeAgo: String = ""
)
