package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import io.github.ericfl1998.hyperbrief.data.model.MijiaAbnormalCard
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop

/**
 * 米家设备异常提醒卡片：只有检测到设备异常时才会生成并进入简报。
 */
@Composable
fun MijiaAbnormalCardWidget(
    card: MijiaAbnormalCard,
    backdrop: Backdrop? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val alerts = card.alerts.filter { it.issue.isNotBlank() || it.deviceName.isNotBlank() }
    if (alerts.isEmpty()) return

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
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
                    text = "米家设备异常",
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
                    text = "${alerts.size} 台需处理",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HyperBriefColors.RingOrange,
                    maxLines = 1,
                )
            }
        }

        alerts.forEachIndexed { index, alert ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(HyperBriefColors.TextTertiary.copy(alpha = 0.15f)),
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = alert.deviceName.ifBlank { "米家设备" },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HyperBriefColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(HyperBriefColors.RingOrange.copy(alpha = 0.12f))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "异常",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = HyperBriefColors.RingOrange,
                        )
                    }
                }
                if (alert.issue.isNotBlank()) {
                    Text(
                        text = alert.issue,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = HyperBriefColors.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (alert.detail.isNotBlank()) {
                    Text(
                        text = alert.detail,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = HyperBriefColors.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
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

        Text(
            text = "点击打开米家处理",
            fontSize = 11.sp,
            color = HyperBriefColors.EmeraldGreen,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
