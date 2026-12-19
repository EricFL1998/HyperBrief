package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.RainbowRingsData
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop

/**
 * 小米运动健康活力三环，沿用简报的指标与图表编排。
 */
@Composable
fun RainbowRingsWidget(
    data: RainbowRingsData = RainbowRingsData(),
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val useStandHours = data.activeMinutes < 0
    val activityValue = if (useStandHours) data.standHours else data.activeMinutes
    val activityTarget = if (useStandHours) data.standHoursTarget else data.activeMinutesTarget

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        onClick = onClick,
    ) {
        HealthCardHeading("活力三环", HealthProvider.XIAOMI)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricRow(
                    color = HyperBriefColors.RingOrange,
                    label = "卡路里",
                    current = data.calories,
                    target = data.caloriesTarget,
                )
                MetricRow(
                    color = HyperBriefColors.RingLime,
                    label = "步数",
                    current = data.steps,
                    target = data.stepsTarget,
                )
                MetricRow(
                    color = HyperBriefColors.RingSky,
                    label = if (useStandHours) "站立 · 小时" else "活动 · 分钟",
                    current = activityValue,
                    target = activityTarget,
                )
            }

            TiltedConcentricStadiumRings(
                data = data,
                activeMinutes = activityValue,
                activeTarget = activityTarget,
                modifier = Modifier.size(112.dp),
            )
        }
    }
}

@Composable
private fun MetricRow(
    color: Color,
    label: String,
    current: Int,
    target: Int,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Canvas(modifier = Modifier.size(26.dp)) {
            val stroke = 3.dp.toPx()
            drawCircle(
                color = color.copy(alpha = 0.22f),
                radius = size.minDimension / 2f - stroke / 2f,
                style = Stroke(width = stroke),
            )
            drawCircle(
                color = color,
                radius = size.minDimension * 0.16f,
            )
        }
        Column {
            Text(
                text = label,
                fontSize = 11.sp,
                color = HyperBriefColors.TextSecondary,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = current.toString(),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HyperBriefColors.TextPrimary,
                )
                Text(
                    text = "/$target",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = HyperBriefColors.TextSecondary,
                    modifier = Modifier.padding(start = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun TiltedConcentricStadiumRings(
    data: RainbowRingsData,
    activeMinutes: Int,
    activeTarget: Int,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 7.dp.toPx()
        val ringSpacing = 2.5.dp.toPx()

        val ringConfigs = listOf(
            Triple(HyperBriefColors.RingOrange, data.calories.toFloat() / maxOf(1, data.caloriesTarget), 0),
            Triple(HyperBriefColors.RingLime, data.steps.toFloat() / maxOf(1, data.stepsTarget), 1),
            Triple(HyperBriefColors.RingSky, activeMinutes.toFloat() / maxOf(1, activeTarget), 2),
        )

        val stripeStep = 5.dp.toPx()
        val hatchBrush = Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.25f),
            0.45f to Color.White.copy(alpha = 0.25f),
            0.50f to Color.Transparent,
            1.0f to Color.Transparent,
            start = Offset(0f, 0f),
            end = Offset(stripeStep, stripeStep),
            tileMode = TileMode.Repeated,
        )

        rotate(degrees = 45f, pivot = center) {
            ringConfigs.forEach { (color, progress, index) ->
                drawTiltedConcentricStadiumRing(
                    color = color,
                    progress = progress,
                    ringIndex = index,
                    strokeWidth = strokeWidth,
                    ringSpacing = ringSpacing,
                    hatchBrush = hatchBrush,
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTiltedConcentricStadiumRing(
    color: Color,
    progress: Float,
    ringIndex: Int,
    strokeWidth: Float,
    ringSpacing: Float,
    hatchBrush: Brush,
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
            forceMoveTo = false,
        )
        lineTo(right, top + r + straightL)
        arcTo(
            rect = Rect(left, top + straightL, right, bottom),
            startAngleDegrees = 0f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false,
        )
        lineTo(left, top + r)
        arcTo(
            rect = Rect(left, top, left + 2 * r, top + 2 * r),
            startAngleDegrees = 180f,
            sweepAngleDegrees = 90f,
            forceMoveTo = false,
        )
        close()
    }

    drawPath(
        path = stadiumPath,
        color = color.copy(alpha = 0.16f),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
    )
    drawPath(
        path = stadiumPath,
        brush = hatchBrush,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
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
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
        drawCircle(
            color = color,
            radius = strokeWidth * 0.52f,
            center = Offset(cx, top),
        )
    }
}
