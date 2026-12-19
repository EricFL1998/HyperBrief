package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.SleepRecord
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefDimensions
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import kotlin.math.roundToInt

/**
 * 三星 Now brief 睡眠评分卡片 (suggestion_ui_view_sleep_score)：
 * - 顶部 17sp 标题 + 静息心率
 * - 左侧 44sp 评分与 14sp 评级 / 时长
 * - 右侧睡眠分期图表，内容区最小高度 97dp
 */
@Composable
fun Sleep1x2Widget(
    data: SleepRecord = SleepRecord(),
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val totalMinutes = data.durationMinutes.coerceAtLeast(0)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    val durationText = if (totalMinutes > 0) "${hours}h ${minutes}m" else ""

    val score = data.score
    val ratingText = if (score > 0) "睡眠评分" else "暂无评分"

    val segmentTotal = data.deepSleepMinutes + data.lightSleepMinutes + data.remSleepMinutes + data.awakeMinutes

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        onClick = onClick,
    ) {
        HealthCardHeading("睡眠评分", HealthProvider.SAMSUNG)
        if (data.restingHeartRate > 0) {
            Text(
                text = "静息心率 ${data.restingHeartRate} bpm",
                fontSize = 12.sp,
                color = HyperBriefColors.TextSecondary,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = HyperBriefDimensions.SleepContentMinHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.width(86.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (score > 0) score.toString() else "--",
                    fontSize = 44.sp,
                    lineHeight = 46.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HyperBriefColors.TextPrimary,
                )
                Text(
                    text = ratingText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HyperBriefColors.TextPrimary,
                    maxLines = 1,
                )
                if (durationText.isNotBlank()) {
                    Text(
                        text = durationText,
                        fontSize = 12.sp,
                        color = HyperBriefColors.TextSecondary,
                        maxLines = 1,
                    )
                }
            }

            SleepStageChart(
                record = data,
                segmentTotal = segmentTotal,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 18.dp),
            )
        }
    }
}

@Composable
private fun SleepStageChart(
    record: SleepRecord,
    segmentTotal: Int,
    modifier: Modifier = Modifier,
) {
    val deepFraction = if (segmentTotal > 0) record.deepSleepMinutes.toFloat() / segmentTotal else 0f
    val lightFraction = if (segmentTotal > 0) record.lightSleepMinutes.toFloat() / segmentTotal else 0f
    val remFraction = if (segmentTotal > 0) record.remSleepMinutes.toFloat() / segmentTotal else 0f

    if (segmentTotal <= 0) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(HyperBriefDimensions.SleepContentMinHeight),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "暂无睡眠分期数据",
                fontSize = 12.sp,
                color = HyperBriefColors.TextSecondary,
            )
        }
        return
    }

    Column(
        modifier = modifier.fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterVertically),
    ) {
        SleepStageRow("深睡", deepFraction, HyperBriefColors.SleepDeepPurple)
        SleepStageRow("浅睡", lightFraction, HyperBriefColors.SleepLightBlue)
        SleepStageRow("REM", remFraction, HyperBriefColors.SleepRemCyan)
        if (record.awakeMinutes > 0) SleepStageRow("清醒", record.awakeMinutes.toFloat() / segmentTotal, HyperBriefColors.RingOrange)
    }
}

@Composable
private fun SleepStageRow(
    label: String,
    fraction: Float,
    color: androidx.compose.ui.graphics.Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = HyperBriefColors.TextSecondary,
            modifier = Modifier.width(26.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(HyperBriefColors.TextTertiary.copy(alpha = 0.18f)),
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(color),
                )
            }
        }
        Text(
            text = "${(fraction * 100f).roundToInt()}%",
            fontSize = 10.sp,
            color = HyperBriefColors.TextSecondary,
            modifier = Modifier
                .width(34.dp)
                .padding(start = 6.dp),
            maxLines = 1,
        )
    }
}
