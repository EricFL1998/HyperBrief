package com.xiaomi.nowbrief.data.model

data class BriefingData(
    val timeSlot: TimeSlot = TimeSlot.MORNING,
    val cards: List<BriefingCard> = emptyList(),
    val speechText: String = "",
    val generatedTimestamp: Long = System.currentTimeMillis(),
    /**
     * true 表示这份数据来自内置演示数据（本机官方数据源不可读时的首屏兜底），
     * 界面必须明确标注「示例数据」，不得当作实时事实播报。
     */
    val isSampleData: Boolean = false
)
