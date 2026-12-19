package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.WeatherAlertCard
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop

/**
 * 异常天气提醒卡片：只有检测到气象预警或异常天气条件时才会进入简报。
 */
@Composable
fun WeatherAlertCardWidget(
    card: WeatherAlertCard,
    backdrop: Backdrop? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val alerts = card.alerts.filter { it.isNotBlank() }
    if (alerts.isEmpty()) return
    val data = card.data
    val conditionLine = listOfNotNull(
        data.city.takeIf { it.isNotBlank() },
        data.condition.takeIf { it.isNotBlank() },
        if (data.tempMin != null && data.tempMax != null) "${data.tempMin}° ~ ${data.tempMax}°"
        else data.temp?.let { "$it°" }
    ).joinToString(" · ")
    val detailLine = listOfNotNull(
        data.wind.takeIf { it.isNotBlank() },
        data.aqiText.takeIf { data.hasAqi && it.isNotBlank() }?.let { "空气$it" },
        data.tempDropText.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(HyperBriefColors.RingOrange.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "!",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = HyperBriefColors.RingOrange,
                    )
                }
                Text(
                    text = "异常天气",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HyperBriefColors.TextPrimary,
                )
            }
            GlassPill(
                backdrop = backdrop,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                tint = HyperBriefColors.RingOrange.copy(alpha = 0.12f),
            ) {
                Text(
                    text = "需注意",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HyperBriefColors.RingOrange,
                    maxLines = 1,
                )
            }
        }

        Text(
            text = alerts.first(),
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold,
            color = HyperBriefColors.TextPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        if (conditionLine.isNotBlank()) {
            Text(
                text = conditionLine,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = HyperBriefColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (alerts.size > 1) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                alerts.drop(1).take(2).forEach { reason ->
                    Text(
                        text = "· $reason",
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = HyperBriefColors.RingOrange,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (detailLine.isNotBlank()) {
            Text(
                text = detailLine,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = HyperBriefColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (card.contextHint.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(HyperBriefColors.RingOrange.copy(alpha = 0.10f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = card.contextHint,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = HyperBriefColors.RingOrange,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
