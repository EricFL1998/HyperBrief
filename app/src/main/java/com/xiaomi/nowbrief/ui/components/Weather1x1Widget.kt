package com.xiaomi.nowbrief.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaomi.nowbrief.data.model.WeatherData
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text

/**
 * 小米天气小组件 —— 1:1 照抄官方 HyperOS 生产实测样式：
 * 1. 顶行：左侧「📍 城市 · 预警简报」，右侧气温骤变徽标「骤降 8℃」
 * 2. 主体左右双列排版：
 *    - 左列：48sp 超大极细体温「11°」，正下方「体感 8° · 北风 4-5级」
 *    - 右列：加粗天气现象「冷风呼啸 💨」，正下方今日温差极值「今日 7° ~ 13°」
 * 3. 底部全宽深色圆角气象横幅：「⚠️ 气象台预警：今日强冷空气南下，早晚温差极大...」
 */
@Composable
fun Weather1x1Widget(
    data: WeatherData = WeatherData(),
    modifier: Modifier = Modifier
) {
    val tempText = data.temp?.let { "$it°" } ?: "--°"
    val cityText = data.city.ifBlank { "当前位置" }
    val feelText = buildString {
        data.feelTemp?.let { append("体感 $it°") }
        if (data.wind.isNotBlank()) {
            if (isNotEmpty()) append(" · ")
            append(data.wind)
        }
    }
    val rangeText = when {
        data.tempMin != null && data.tempMax != null -> "今日 ${data.tempMin}° ~ ${data.tempMax}°"
        data.tempMax != null -> "最高 ${data.tempMax}°"
        data.tempMin != null -> "最低 ${data.tempMin}°"
        else -> ""
    }

    val topLocationAlert = buildString {
        append(cityText)
        if (data.alert.isNotBlank()) {
            val alertSummary = data.alert.substringBefore("：").substringBefore("，").take(10)
            append(" · $alertSummary")
        }
    }

    val dropBadge = data.effectiveTempDropText

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 顶行：左侧 📍 城市与预警摘要，右侧气温骤变药丸徽章
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "📍",
                        fontSize = 13.sp
                    )
                    Text(
                        text = topLocationAlert,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = NowBriefColors.TextSecondary
                    )
                }

                if (dropBadge.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0x33448AFF)
                    ) {
                        Text(
                            text = dropBadge,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF64B5F6)
                        )
                    }
                }
            }

            // 主体：纯粹的左右双列排版
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左列：大字极细温度 + 正下方体感风向
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = tempText,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Light,
                        color = NowBriefColors.TextPrimary
                    )
                    if (feelText.isNotBlank()) {
                        Text(
                            text = feelText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal,
                            color = NowBriefColors.TextSecondary
                        )
                    }
                }

                // 右列：天气现象加粗 + 正下方今日温差
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (data.condition.isNotBlank()) {
                        Text(
                            text = data.condition,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = NowBriefColors.TextPrimary
                        )
                    }
                    if (rangeText.isNotBlank()) {
                        Text(
                            text = rangeText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Normal,
                            color = NowBriefColors.TextSecondary
                        )
                    }
                }
            }

            // 底部：全宽深色圆角气象预警横幅
            if (data.alert.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = NowBriefColors.NestedBoxBackground
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "⚠️",
                            fontSize = 14.sp
                        )
                        val alertFullText = if (data.alert.startsWith("气象台预警")) data.alert else "气象台预警：${data.alert}"
                        Text(
                            text = alertFullText,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = NowBriefColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}
