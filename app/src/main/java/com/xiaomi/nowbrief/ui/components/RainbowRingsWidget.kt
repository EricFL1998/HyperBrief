package com.xiaomi.nowbrief.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaomi.nowbrief.data.model.RainbowRingsData
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import java.time.LocalTime

/**
 * 活力三环：跑道式同心环 + 45° 斜纹暗轨 + 三条 24 小时虚线轴（每条指标一条，
 * 当前时刻用对应颜色的竖条标出）+ 右侧分页点。
 */
@Composable
fun RainbowRingsWidget(
    data: RainbowRingsData = RainbowRingsData(),
    modifier: Modifier = Modifier
) {
    val nowHour = LocalTime.now().hour + LocalTime.now().minute / 60f
    val standTarget = data.standHoursTarget.takeIf { it > 0 } ?: 12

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
                    text = "⚡ 活力三环",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = NowBriefColors.TextPrimary
                )
                Text(
                    text = "今日健康",
                    fontSize = 12.sp,
                    color = NowBriefColors.TextSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RainbowRingsCanvas(
                    data = data,
                    modifier = Modifier.size(width = 104.dp, height = 132.dp)
                )

                Column(modifier = Modifier.weight(1f)) {
                    MetricAxisRow(
                        current = data.calories,
                        target = data.caloriesTarget,
                        accentColor = NowBriefColors.RingOrange,
                        fractionOfDay = nowHour / 24f
                    )
                    MetricAxisRow(
                        current = data.steps,
                        target = data.stepsTarget,
                        accentColor = NowBriefColors.RingLime,
                        fractionOfDay = nowHour / 24f
                    )
                    MetricAxisRow(
                        current = data.standHours,
                        target = standTarget,
                        accentColor = NowBriefColors.RingSky,
                        fractionOfDay = nowHour / 24f
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = LABEL_WIDTH + 8.dp, top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "00:00",
                            fontSize = 9.sp,
                            color = NowBriefColors.TextTertiary
                        )
                        Text(
                            text = "24:00",
                            fontSize = 9.sp,
                            color = NowBriefColors.TextTertiary
                        )
                    }
                }

                // 官方右侧分页点：当前页高亮
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    repeat(3) { index ->
                        Box(
                            modifier = Modifier
                                .size(if (index == 0) 6.dp else 4.dp)
                                .background(
                                    if (index == 0) NowBriefColors.TextSecondary
                                    else NowBriefColors.TextTertiary.copy(alpha = 0.4f),
                                    CircleShape
                                )
                        )
                    }
                }
            }
        }
    }
}

private val LABEL_WIDTH = 72.dp

@Composable
private fun MetricAxisRow(
    current: Int,
    target: Int,
    accentColor: Color,
    fractionOfDay: Float
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$current/${if (target > 0) target else 0}",
            modifier = Modifier.width(LABEL_WIDTH),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = NowBriefColors.TextPrimary
        )

        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(16.dp)
        ) {
            val y = size.height / 2f
            drawLine(
                color = Color(0x33888888),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
            )

            val x = size.width * fractionOfDay.coerceIn(0f, 1f)
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(x - 1.5.dp.toPx(), 0f),
                size = Size(3.dp.toPx(), size.height),
                cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
            )
        }
    }
}

@Composable
private fun RainbowRingsCanvas(
    data: RainbowRingsData,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 9.dp.toPx()
        val ringSpacing = 3.dp.toPx()
        val standTarget = data.standHoursTarget.takeIf { it > 0 } ?: 12

        val ringConfigs = listOf(
            Triple(NowBriefColors.RingOrange, data.calories.toFloat() / maxOf(1, data.caloriesTarget), 0),
            Triple(NowBriefColors.RingLime, data.steps.toFloat() / maxOf(1, data.stepsTarget), 1),
            Triple(NowBriefColors.RingSky, data.standHours.toFloat() / maxOf(1, standTarget), 2)
        )

        val stripeStep = 6.dp.toPx()
        val hatchBrush = Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.22f),
            0.45f to Color.White.copy(alpha = 0.22f),
            0.50f to Color.Transparent,
            1.0f to Color.Transparent,
            start = Offset(0f, 0f),
            end = Offset(stripeStep, stripeStep),
            tileMode = TileMode.Repeated
        )

        ringConfigs.forEach { (color, progress, index) ->
            drawConcentricStadiumRing(
                color = color,
                progress = progress,
                ringIndex = index,
                strokeWidth = strokeWidth,
                ringSpacing = ringSpacing,
                hatchBrush = hatchBrush
            )
        }
    }
}

private fun DrawScope.drawConcentricStadiumRing(
    color: Color,
    progress: Float,
    ringIndex: Int,
    strokeWidth: Float,
    ringSpacing: Float,
    hatchBrush: Brush
) {
    val inset = strokeWidth / 2f + ringIndex * (strokeWidth + ringSpacing)
    val left = inset
    val top = inset
    val right = size.width - inset
    val bottom = size.height - inset
    val w = right - left
    val h = bottom - top
    if (w <= 0 || h <= 0) return

    val r = w / 2f
    val straightL = maxOf(0f, h - 2f * r)
    val cx = (left + right) / 2f

    val stadiumPath = Path().apply {
        moveTo(cx, top)
        arcTo(
            rect = Rect(right - 2 * r, top, right, top + 2 * r),
            startAngleDegrees = -90f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        lineTo(right, top + r + straightL)
        arcTo(
            rect = Rect(left, top + straightL, right, bottom),
            startAngleDegrees = 0f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false
        )
        lineTo(left, top + r)
        arcTo(
            rect = Rect(left, top, left + 2 * r, top + 2 * r),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false
        )
        close()
    }

    drawPath(
        path = stadiumPath,
        color = color.copy(alpha = 0.14f),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )

    drawPath(
        path = stadiumPath,
        brush = hatchBrush,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )

    val progressFraction = progress.coerceIn(0f, 1f)
    if (progressFraction > 0f) {
        val pm = PathMeasure()
        pm.setPath(stadiumPath, forceClosed = true)
        val totalLength = pm.length
        val segmentLength = maxOf(totalLength * progressFraction, strokeWidth * 0.5f)
        val progressPath = Path()
        pm.getSegment(0f, segmentLength, progressPath, startWithMoveTo = true)

        drawPath(
            path = progressPath,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
    }
}
