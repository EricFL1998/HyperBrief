package io.github.ericfl1998.hyperbrief.data.model

data class BriefingContext(
    val timeSlot: TimeSlot = TimeSlot.MORNING,
    val userName: String = "",
    val sleepScore: Int = 0,
    val sleepHours: Int = 0,
    val sleepMinutes: Int = 0,
    val temperature: Int? = null,
    val tempCondition: String = "",
    val firstEventTitle: String? = null,
    val firstEventTime: String? = null,
    val trainNo: String? = null,
    val flightNo: String? = null,
    val songTitle: String? = null,
    val deviceNotice: String? = null,
    val newsHighlight: String? = null,
    val weatherAlert: String? = null,
    val commuteSummary: String? = null
)
