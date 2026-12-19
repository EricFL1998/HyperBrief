package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.WeatherData
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefDimensions
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop

/**
 * 三星 Now brief 天气卡片 (suggestion_ui_view_weather_as_day)：
 * - 固定高度 88dp，内容垂直居中填满卡片
 * - 左侧 44sp 超细温度
 * - 中间三行：城市/天气/空气、体感与今日温度、风力与昼夜温差或预警
 * - 右侧 42dp 天气图标
 */
@Composable
fun Weather1x1Widget(
    data: WeatherData = WeatherData(),
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val tempText = data.temp?.let { "$it°" } ?: "--°"
    val cityText = data.city.ifBlank { "当前位置" }
    val conditionText = data.condition.ifBlank { "天气" }
    val aqiText = data.aqiText.takeIf { data.hasAqi && it.isNotBlank() }
    val feelAndRange = buildString {
        data.feelTemp?.let { append("体感 $it°") }
        if (data.tempMin != null && data.tempMax != null) {
            if (isNotEmpty()) append(" · ")
            append("今日 ${data.tempMin}° ~ ${data.tempMax}°")
        }
    }
    val detailLine = buildString {
        if (data.wind.isNotBlank()) append(data.wind)
        if (data.tempMin != null && data.tempMax != null) {
            val diff = data.tempMax - data.tempMin
            if (diff > 0) {
                if (isNotEmpty()) append(" · ")
                append("昼夜温差 ${diff}°")
            }
        }
        if (isNotEmpty() && aqiText != null) append(" · 空气$aqiText")
    }
    val alertText = if (data.alert.isBlank()) {
        ""
    } else if (data.alert.startsWith("气象台预警")) {
        data.alert
    } else {
        "气象台预警：${data.alert}"
    }

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier.height(HyperBriefDimensions.WeatherCardHeight),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(HyperBriefDimensions.WeatherCardHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = tempText,
                    fontSize = 44.sp,
                    lineHeight = 46.sp,
                    fontWeight = FontWeight.Light,
                    color = HyperBriefColors.TextPrimary,
                )
                val dropBadge = data.effectiveTempDropText
                if (dropBadge.isNotBlank()) {
                    Text(
                        text = dropBadge,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF4B8BFF),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = cityText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HyperBriefColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = conditionText,
                        fontSize = 14.sp,
                        color = HyperBriefColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (aqiText != null && alertText.isNotBlank()) {
                        Text(
                            text = "空气$aqiText",
                            fontSize = 11.sp,
                            color = HyperBriefColors.EmeraldGreen,
                            maxLines = 1,
                        )
                    }
                }
                if (feelAndRange.isNotBlank()) {
                    Text(
                        text = feelAndRange,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = HyperBriefColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val thirdLine = if (alertText.isNotBlank()) alertText else detailLine
                if (thirdLine.isNotBlank()) {
                    Text(
                        text = thirdLine,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = if (alertText.isNotBlank()) HyperBriefColors.RingOrange else HyperBriefColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            WeatherGlyph(
                condition = conditionText,
                modifier = Modifier.size(42.dp),
            )
        }
    }
}

@Composable
internal fun WeatherGlyph(
    condition: String,
    modifier: Modifier = Modifier,
) {
    val dark = isSystemInDarkTheme()
    val sunColor = Color(0xFFFFC766)
    val cloudColor = if (dark) Color(0xFFE8ECF5) else Color(0xFF7E91AC)
    val rainColor = Color(0xFF68B7FF)
    val isRain = condition.contains("雨") || condition.contains("雷")
    val isSnow = condition.contains("雪")
    val isCloudy = isRain || isSnow || condition.contains("云") || condition.contains("阴") ||
        condition.contains("风") || condition.contains("雾") || condition.contains("霾") ||
        condition.contains("沙") || condition.contains("尘")

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sunCenter = Offset(w * if (isCloudy) 0.64f else 0.5f, h * if (isCloudy) 0.32f else 0.5f)
        val sunRadius = w * if (isCloudy) 0.17f else 0.24f

        drawCircle(color = sunColor, radius = sunRadius, center = sunCenter)
        if (!isCloudy) {
            for (i in 0 until 8) {
                val angle = i * (Math.PI / 4.0)
                val start = Offset(
                    sunCenter.x + (kotlin.math.cos(angle) * sunRadius * 1.45f).toFloat(),
                    sunCenter.y + (kotlin.math.sin(angle) * sunRadius * 1.45f).toFloat(),
                )
                val end = Offset(
                    sunCenter.x + (kotlin.math.cos(angle) * sunRadius * 1.9f).toFloat(),
                    sunCenter.y + (kotlin.math.sin(angle) * sunRadius * 1.9f).toFloat(),
                )
                drawLine(
                    color = sunColor,
                    start = start,
                    end = end,
                    strokeWidth = w * 0.055f,
                    cap = StrokeCap.Round,
                )
            }
        }

        if (isCloudy) {
            val cloudY = h * 0.56f
            drawRoundRect(
                color = cloudColor,
                topLeft = Offset(w * 0.12f, cloudY),
                size = Size(w * 0.72f, h * 0.24f),
                cornerRadius = CornerRadius(h * 0.12f, h * 0.12f),
            )
            drawCircle(color = cloudColor, radius = w * 0.18f, center = Offset(w * 0.34f, cloudY + 2f))
            drawCircle(color = cloudColor, radius = w * 0.23f, center = Offset(w * 0.56f, cloudY - h * 0.04f))

            if (isRain) {
                for (i in 0 until 3) {
                    val x = w * (0.32f + i * 0.17f)
                    drawLine(
                        color = rainColor,
                        start = Offset(x, h * 0.82f),
                        end = Offset(x - w * 0.05f, h * 0.95f),
                        strokeWidth = w * 0.055f,
                        cap = StrokeCap.Round,
                    )
                }
            } else if (isSnow) {
                for (i in 0 until 3) {
                    drawCircle(
                        color = rainColor,
                        radius = w * 0.04f,
                        center = Offset(w * (0.33f + i * 0.17f), h * 0.88f),
                        style = Stroke(width = w * 0.03f),
                    )
                }
            }
        }
    }
}
