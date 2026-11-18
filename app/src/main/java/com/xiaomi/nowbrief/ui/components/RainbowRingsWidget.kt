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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text

/**
 * 官方 1:1 活力三环小组件 (Rainbow Rings Widget)
 * - 三层同心垂直跑道圆环 (燃动橙、荧光绿、天蓝)
 * - 45° 细斜条纹暗轨背景
 * - 动态高亮进度弧段与圆头描边
 * - 右侧 24 小时虚线时间轴与 00:00 / 24:00 刻度
 * - 指标胶囊: 🔥 7/500, 👟 180/8000, ⏱ 0/40
 */
@Composable
fun RainbowRingsWidget(
    data: RainbowRingsData = RainbowRingsData(),
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 标题栏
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

            // 主体区: 左侧同心胶囊跑道环 + 右侧指标与24小时时间轴
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 三层同心胶囊跑道圆环
                RainbowRingsCanvas(
                    data = data,
                    modifier = Modifier.size(width = 104.dp, height = 132.dp)
                )

                // 右侧: 指标胶囊 + 24小时虚线时间轴
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val standTarget = if (data.standHoursTarget > 0) data.standHoursTarget else 12

                    IndicatorPill(
                        emoji = "🔥",
                        current = data.calories,
                        target = data.caloriesTarget,
                        accentColor = NowBriefColors.RingOrange
                    )

                    IndicatorPill(
                        emoji = "👟",
                        current = data.steps,
                        target = data.stepsTarget,
                        accentColor = NowBriefColors.RingLime
                    )

                    IndicatorPill(
                        emoji = "⏱",
                        current = data.standHours,
                        target = standTarget,
                        accentColor = NowBriefColors.RingSky
                    )

                    // 24小时虚线时间轴
                    Timeline24Hour(
                        activeHours = data.standHours,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun IndicatorPill(
    emoji: String,
    current: Int,
    target: Int,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = accentColor.copy(alpha = 0.08f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$emoji $current/$target",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = NowBriefColors.TextPrimary
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(accentColor, CircleShape)
            )
        }
    }
}

@Composable
private fun Timeline24Hour(
    activeHours: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "00:00",
                fontSize = 9.sp,
                fontWeight = FontWeight.Normal,
                color = NowBriefColors.TextTertiary
            )
            Text(
                text = "24:00",
                fontSize = 9.sp,
                fontWeight = FontWeight.Normal,
                color = NowBriefColors.TextTertiary
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
        ) {
            val y = size.height / 2f
            // 绘制虚线基线
            drawLine(
                color = Color(0x33888888),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
            )

            // 绘制 24 小时点刻度
            val count = 24
            for (h in 0 until count) {
                val x = (h + 0.5f) / count.toFloat() * size.width
                val isActive = h < activeHours
                val dotColor = if (isActive) NowBriefColors.RingSky else Color(0x44888888)
                val dotRadius = if (isActive) 2.2.dp.toPx() else 1.4.dp.toPx()
                drawCircle(
                    color = dotColor,
                    radius = dotRadius,
                    center = Offset(x, y)
                )
            }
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
        val standTarget = if (data.standHoursTarget > 0) data.standHoursTarget else 12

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

    // 顺时针跑道路径 (从正上方中心开始)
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

    // 1. 跑道暗轨基础底色
    drawPath(
        path = stadiumPath,
        color = color.copy(alpha = 0.14f),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )

    // 2. 45° 细斜条纹暗轨着色器
    drawPath(
        path = stadiumPath,
        brush = hatchBrush,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )

    // 3. 动态高亮进度弧段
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
