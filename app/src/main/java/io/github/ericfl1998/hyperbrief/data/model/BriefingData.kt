package io.github.ericfl1998.hyperbrief.data.model

data class BriefingData(
    val timeSlot: TimeSlot = TimeSlot.MORNING,
    val cards: List<BriefingCard> = emptyList(),
    val speechText: String = "",
    val generatedTimestamp: Long = System.currentTimeMillis()
)
