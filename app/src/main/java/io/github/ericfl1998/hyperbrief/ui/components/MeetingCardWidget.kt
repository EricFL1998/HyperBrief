package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefDimensions
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 三星 Now brief 日历卡片 (suggestion_ui_view_calendar_base)：
 * 260dp 高度，底部对齐 26sp 开始时间、4dp 竖分隔线、12sp 时长，以及 22sp 日程标题。
 */
@Composable
fun MeetingCardWidget(
    card: MeetingCard,
    backdrop: Backdrop? = null,
    nowMillis: Long = System.currentTimeMillis(),
    modifier: Modifier = Modifier
) {
    val ongoing = nowMillis in card.startTime until card.endTime
    val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val isToday = dateFormatter.format(Date(card.startTime)) == dateFormatter.format(Date(nowMillis))
    val timeFormatter = SimpleDateFormat(if (isToday) "HH:mm" else "M月d日 HH:mm", Locale.getDefault())
    val startText = timeFormatter.format(Date(card.startTime))

    val durationMinutes = ((card.endTime - card.startTime) / 60_000L).coerceAtLeast(1L)
    val durationText = when {
        durationMinutes >= 60 -> {
            val hours = durationMinutes / 60
            val minutes = durationMinutes % 60
            if (minutes == 0L) "$hours 小时" else "$hours 小时 $minutes 分钟"
        }
        else -> "$durationMinutes 分钟"
    }

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier.height(HyperBriefDimensions.CalendarCardHeight),
        contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 20.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CalendarGlyph(modifier = Modifier.size(24.dp))
                    Text(
                        text = if (isToday) "今日日程" else "即将到来的日程",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HyperBriefColors.TextPrimary,
                    )
                }
                GlassPill(
                    backdrop = backdrop,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = if (ongoing) "进行中" else "待开始",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (ongoing) HyperBriefColors.EmeraldGreen else HyperBriefColors.TextSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = startText,
                    fontSize = 26.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HyperBriefColors.TextPrimary,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(HyperBriefColors.TextPrimary.copy(alpha = 0.35f)),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = durationText,
                    fontSize = 12.sp,
                    color = HyperBriefColors.TextSecondary,
                )
            }

            Text(
                text = card.title,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 12.dp),
            )

            if (card.location.isNotBlank()) {
                Text(
                    text = card.location,
                    fontSize = 13.sp,
                    color = HyperBriefColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun CalendarGlyph(modifier: Modifier = Modifier) {
    val color = HyperBriefColors.TextPrimary
    Canvas(modifier = modifier) {
        val stroke = 2.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.12f, size.height * 0.2f),
            size = Size(size.width * 0.76f, size.height * 0.68f),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = stroke),
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.12f, size.height * 0.42f),
            end = Offset(size.width * 0.88f, size.height * 0.42f),
            strokeWidth = stroke,
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.32f, size.height * 0.1f),
            end = Offset(size.width * 0.32f, size.height * 0.28f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(size.width * 0.68f, size.height * 0.1f),
            end = Offset(size.width * 0.68f, size.height * 0.28f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = HyperBriefColors.EmeraldGreen,
            radius = size.width * 0.07f,
            center = Offset(size.width * 0.5f, size.height * 0.65f),
        )
    }
}
