package io.github.ericfl1998.hyperbrief.data.model

import io.github.ericfl1998.hyperbrief.data.source.CarProvider
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import io.github.ericfl1998.hyperbrief.data.source.MusicProvider

sealed interface BriefingCard {
    val id: String
}

data class MeetingCard(
    override val id: String,
    val title: String,
    val startTime: Long,
    val endTime: Long = startTime + 3600000L,
    val location: String = "",
    val leaveByTime: Long = 0L,
    val commuteMinutes: Int = 0,
    val trafficCondition: String = ""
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
    val seat: String = "",
    val leaveByTime: Long = 0L,
    val commuteMinutes: Int = 0,
    val trafficCondition: String = "",
    val ticketStatus: String = ""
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
    val seat: String = "",
    val leaveByTime: Long = 0L,
    val commuteMinutes: Int = 0,
    val trafficCondition: String = "",
    val ticketStatus: String = ""
) : BriefingCard

data class WeatherCard(
    override val id: String = "weather",
    val data: WeatherData = WeatherData()
) : BriefingCard

data class WeatherAlertCard(
    override val id: String = "weather_alert",
    val data: WeatherData = WeatherData(),
    val alerts: List<String> = emptyList(),
    val contextHint: String = ""
) : BriefingCard

data class CarData(
    val model: String = "",
    val batteryPercent: Int? = null,
    val fuelPercent: Int? = null,
    val remainingRangeKm: Int? = null,
    val cltcRangeKm: Int? = null,
    val realRangeKm: Int? = null,
    val totalMileageKm: Double? = null,
    val insideTempC: Double? = null,
    val outsideTempC: Double? = null,
    val chargeState: Int? = null,
    val frontLeftTireKpa: Int? = null,
    val frontRightTireKpa: Int? = null,
    val rearLeftTireKpa: Int? = null,
    val rearRightTireKpa: Int? = null,
    val updatedAt: Long = 0L
) {
    val hasData: Boolean
        get() = batteryPercent != null || fuelPercent != null || remainingRangeKm != null || cltcRangeKm != null ||
            realRangeKm != null || totalMileageKm != null || insideTempC != null || outsideTempC != null ||
            hasTirePressure

    val hasTirePressure: Boolean
        get() = frontLeftTireKpa != null || frontRightTireKpa != null ||
            rearLeftTireKpa != null || rearRightTireKpa != null
}

enum class CarClimateMode { HEAT, COOL }

data class CarClimateRequest(
    val mode: CarClimateMode,
    val targetTempC: Int,
    val reason: String = "",
    val outsideTempC: Int? = null,
    val insideTempC: Int? = null,
)

data class CarCard(
    override val id: String = "car",
    val data: CarData = CarData(),
    val provider: CarProvider = CarProvider.XIAOMI,
    val ambientTempC: Int? = null,
    val climate: CarClimateRequest? = null,
    val contextHint: String = ""
) : BriefingCard

data class DestinationWeatherCard(
    override val id: String = "destination_weather",
    val destination: String,
    val travelTime: Long,
    val dateLabel: String = "",
    val data: WeatherData = WeatherData(),
    val clothingAdvice: String = "",
    val daysAway: Int = 0
) : BriefingCard

data class SleepCard(
    override val id: String = "sleep",
    val data: SleepRecord = SleepRecord(),
    val provider: HealthProvider = HealthProvider.XIAOMI
) : BriefingCard

data class RainbowCard(
    override val id: String = "rainbow",
    val data: RainbowRingsData = RainbowRingsData(),
    val provider: HealthProvider = HealthProvider.XIAOMI
) : BriefingCard

data class MijiaCard(
    override val id: String = "mijia",
    val data: MijiaActionData = MijiaActionData()
) : BriefingCard

data class MijiaDeviceAlert(
    val deviceId: String = "",
    val deviceName: String = "",
    val issue: String = "",
    val detail: String = ""
)

data class MijiaAbnormalCard(
    override val id: String = "mijia_abnormal",
    val alerts: List<MijiaDeviceAlert> = emptyList(),
    val contextHint: String = ""
) : BriefingCard

data class MusicCard(
    override val id: String = "music",
    val data: MusicRecommendData = MusicRecommendData(),
    val recommendations: List<MusicRecommendData> = emptyList()
) : BriefingCard

data class NewsCard(
    override val id: String = "news",
    val data: NewsItemData = NewsItemData()
) : BriefingCard

data class CommuteCard(
    override val id: String = "commute",
    val data: CommuteData = CommuteData(),
    val purpose: String = "",
    val targetId: String = "",
    val targetTime: Long = 0L,
    val leaveByTime: Long = 0L
) : BriefingCard

data class ExpressParcel(
    val order: String,
    val courier: String,
    val companyCode: String = "",
    val provider: String = "",
    val status: String = "",
    val updatedAt: Long = 0L,
    val displayOnCard: Boolean = false
) {
    val isPendingPickup: Boolean
        get() = displayOnCard && !status.contains("已签收") && !status.contains("已完成") &&
            !status.contains("已取件") && !status.contains("已代收") && !status.contains("已取走") &&
            !status.contains("已送达")

    val isArrivedForPickup: Boolean
        get() = listOf("待取", "取件", "驿站", "快递柜", "丰巢", "已到", "到达")
            .any { status.contains(it) }
}

data class ExpressCard(
    override val id: String = "express",
    val parcels: List<ExpressParcel> = emptyList()
) : BriefingCard

data class SleepRecord(
    val score: Int = 0,
    val durationMinutes: Int = 0,
    val deepSleepMinutes: Int = 0,
    val remSleepMinutes: Int = 0,
    val lightSleepMinutes: Int = 0,
    val restingHeartRate: Int = 0,
    val awakeMinutes: Int = 0
) {
    val hasStages: Boolean get() = deepSleepMinutes + lightSleepMinutes + remSleepMinutes > 0
}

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

data class WorkoutRecord(
    val sportKey: String = "",
    val displayName: String = "",
    val startTime: Long = 0L,
    val endTime: Long = 0L,
    val durationMinutes: Int = 0,
    val calories: Int? = null,
    val distanceMeters: Int? = null,
    val steps: Int? = null,
    val avgHeartRate: Int? = null,
    val provider: HealthProvider = HealthProvider.XIAOMI
) {
    val hasData: Boolean get() = startTime > 0L && durationMinutes > 0
}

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
    val seat: String = "",
    val ticketStatus: String = ""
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

enum class MusicSource { RECOMMENDATION, MEDIA_SESSION, ENTRY }

data class MusicRecommendData(
    val songTitle: String = "",
    val artist: String = "",
    val coverUrl: String = "",
    val tag: String = "",
    val provider: MusicProvider = MusicProvider.QQ_MUSIC,
    val songId: String = "",
    val source: MusicSource = MusicSource.ENTRY,
    val songHash: String = ""
) {
    val curatorNote: String get() = tag
    val displayTitle: String get() = songTitle.ifBlank { provider.displayName }
}

data class NewsDigestData(
    val headlines: List<String> = emptyList()
)

data class NewsArticle(
    val title: String,
    val source: String,
    val url: String = "",
    val publishedAt: Long = 0L
)

data class NewsItemData(
    val title: String = "",
    val source: String = "",
    val publishTimeAgo: String = "",
    val relatedHeadlines: List<String> = emptyList(),
    val articleUrls: List<String> = emptyList(),
    val articles: List<NewsArticle> = emptyList()
) {
    val items: List<NewsArticle> get() = articles.ifEmpty {
        (listOf(title) + relatedHeadlines).mapIndexedNotNull { index, headline ->
            headline.takeIf { it.isNotBlank() }?.let { NewsArticle(it, source, articleUrls.getOrNull(index).orEmpty()) }
        }
    }

    companion object {
        fun fromArticles(articles: List<NewsArticle>): NewsItemData {
            val first = articles.firstOrNull() ?: return NewsItemData()
            return NewsItemData(first.title, first.source, relatedHeadlines = articles.drop(1).map { it.title },
                articleUrls = articles.map { it.url }, articles = articles)
        }
    }
}
