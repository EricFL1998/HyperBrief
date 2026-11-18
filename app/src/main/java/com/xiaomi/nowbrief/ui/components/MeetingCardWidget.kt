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
import com.xiaomi.nowbrief.data.model.MeetingCard
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 重要日程卡片：数据来自系统日历，没有真实日程时不会出现。
 */
@Composable
fun MeetingCardWidget(
    card: MeetingCard,
    nowMillis: Long = System.currentTimeMillis(),
    modifier: Modifier = Modifier
) {
    val ongoing = nowMillis in card.startTime until card.endTime
    val timeFormatter = SimpleDateFormat("HH:mm", Locale.getDefault())
    val timeRange = "${timeFormatter.format(Date(card.startTime))} - ${timeFormatter.format(Date(card.endTime))}"

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "📅 重要日程",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = NowBriefColors.TextPrimary
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (ongoing) {
                        NowBriefColors.EmeraldGreen.copy(alpha = 0.15f)
                    } else {
                        NowBriefColors.NestedBoxBackground
                    }
                ) {
                    Text(
                        text = if (ongoing) "进行中" else "待开始",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (ongoing) NowBriefColors.EmeraldGreen else NowBriefColors.TextSecondary
                    )
                }
            }

            Text(
                text = card.title,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = NowBriefColors.TextPrimary
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = NowBriefDimensions.NestedBoxShape,
                color = NowBriefColors.NestedBoxBackground
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = timeRange,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = NowBriefColors.TextPrimary
                    )
                    if (card.location.isNotBlank()) {
                        Text(
                            text = card.location,
                            fontSize = 12.sp,
                            color = NowBriefColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}
