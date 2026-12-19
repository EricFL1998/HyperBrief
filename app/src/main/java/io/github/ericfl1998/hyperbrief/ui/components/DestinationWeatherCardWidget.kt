package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.DestinationWeatherCard
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop

/**
 * 远途出行目的地天气与穿衣推荐卡片。
 */
@Composable
fun DestinationWeatherCardWidget(
    card: DestinationWeatherCard,
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val data = card.data
    val place = card.destination.ifBlank { data.city.ifBlank { "目的地" } }
    val city = data.city.takeIf { it.isNotBlank() && it != place }
    val range = if (data.tempMin != null && data.tempMax != null) {
        "${data.tempMin}° ~ ${data.tempMax}°"
    } else data.temp?.let { "$it°" }.orEmpty()
    val aqi = data.aqiText.takeIf { data.hasAqi && it.isNotBlank() }

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "目的地天气",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            GlassPill(
                backdrop = backdrop,
                contentPadding = PaddingValues(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text = card.dateLabel.ifBlank { if (card.daysAway == 0) "今天" else "出行日" },
                    fontSize = 11.sp,
                    color = HyperBriefColors.TextSecondary,
                    maxLines = 1,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = place,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HyperBriefColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!city.isNullOrBlank()) {
                        Text(
                            text = city,
                            fontSize = 11.sp,
                            color = HyperBriefColors.TextTertiary,
                            maxLines = 1,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (data.condition.isNotBlank()) {
                        Text(
                            text = data.condition,
                            fontSize = 13.sp,
                            color = HyperBriefColors.TextSecondary,
                        )
                    }
                    if (aqi != null) {
                        Text(
                            text = "空气$aqi",
                            fontSize = 11.sp,
                            color = HyperBriefColors.EmeraldGreen,
                        )
                    }
                    if (data.wind.isNotBlank()) {
                        Text(
                            text = data.wind,
                            fontSize = 11.sp,
                            color = HyperBriefColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (range.isNotBlank()) {
                Text(
                    text = range,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Light,
                    color = HyperBriefColors.TextPrimary,
                    maxLines = 1,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(HyperBriefColors.NestedBoxBackground)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = "穿衣推荐",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.EmeraldGreen,
            )
            Text(
                text = card.clothingAdvice.ifBlank { "出发前查看目的地天气再决定穿搭" },
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = HyperBriefColors.TextSecondary,
                modifier = Modifier.weight(1f),
            )
        }

        if (data.alert.isNotBlank()) {
            Text(
                text = if (data.alert.startsWith("气象台预警")) data.alert else "气象台预警：${data.alert}",
                fontSize = 11.sp,
                color = HyperBriefColors.RingOrange,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
