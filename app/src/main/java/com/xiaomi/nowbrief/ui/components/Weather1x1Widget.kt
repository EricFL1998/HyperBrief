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
 * 天气 1x1：大字极细温度，中间空白处横排「体感 · 风向」，右侧天气现象与极值。
 * 数据缺失时显示「--°」，不伪造温度；有气象预警时底部追加预警条。
 */
@Composable
fun Weather1x1Widget(
    data: WeatherData = WeatherData(),
    modifier: Modifier = Modifier
) {
    val tempText = data.temp?.let { "$it°" } ?: "--°"
    val feelText = buildString {
        data.feelTemp?.let { append("体感 $it°") }
        if (data.wind.isNotBlank()) {
            if (isNotEmpty()) append(" · ")
            append(data.wind)
        }
    }
    val rangeText = when {
        data.tempMin != null && data.tempMax != null -> "${data.tempMin}° / ${data.tempMax}°"
        data.tempMax != null -> "最高 ${data.tempMax}°"
        data.tempMin != null -> "最低 ${data.tempMin}°"
        else -> ""
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${data.city.ifBlank { "当前位置" }} 📍",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = NowBriefColors.TextPrimary
                )

                if (data.hasAqi) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = NowBriefColors.EmeraldGreen.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "空气 ${data.aqi}${if (data.aqiText.isNotBlank()) " · ${data.aqiText}" else ""}",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NowBriefColors.EmeraldGreen
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tempText,
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Light,
                    color = NowBriefColors.TextPrimary
                )

                if (feelText.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = NowBriefColors.NestedBoxBackground
                        ) {
                            Text(
                                text = feelText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = NowBriefColors.TextSecondary
                            )
                        }
                    }
                } else {
                    Column(modifier = Modifier.weight(1f)) {}
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (data.condition.isNotBlank()) {
                        Text(
                            text = data.condition,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NowBriefColors.TextPrimary
                        )
                    }
                    if (rangeText.isNotBlank()) {
                        Text(
                            text = rangeText,
                            fontSize = 12.sp,
                            color = NowBriefColors.TextSecondary
                        )
                    }
                }
            }

            if (data.alert.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = NowBriefColors.RingOrange.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "⚠️ ${data.alert}",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = NowBriefColors.RingOrange
                    )
                }
            }
        }
    }
}
