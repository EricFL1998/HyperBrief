package com.xiaomi.nowbrief.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.graphics.drawscope.rotate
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
 * 小米运动健康 · 活力三环小组件 —— 1:1 照抄官方 HyperOS 生产实测样式：
 * 1. 彻底移除自造的顶栏标题（官方为沉浸式纯图表卡片）
 * 2. 左列：45° 倾斜的跑道同心环（带暗轨斜纹与圆球顶端），正下方垂直排布 3 项指标：
 *    - 🔥 7/500（卡路里）
 *    - 👟 180/8000（步数）
 *    - 🕒 0/40（有效活动时长，官方目标 40 分钟）
 * 3. 右列：三条极简水平虚线轴，实时在当前时间点纵向贯穿三色刻度竖条；底部标尺 00:00 / 24:00
 * 4. 最右侧：纵向 3 颗分页指示圆点
 */
@Composable
fun RainbowRingsWidget(
    data: RainbowRingsData = RainbowRingsData(),
    modifier: Modifier = Modifier
) {
    val nowTime = LocalTime.now()
    val nowHourFraction = (nowTime.hour + nowTime.minute / 60f) / 24f
    val activeMinutes = if (data.activeMinutes > 0) data.activeMinutes else data.standHours
    val activeTarget = if (data.activeMinutesTarget > 0) data.activeMinutesTarget else 40

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左列：45° 倾斜同心环 + 下方三项垂直指标
            Column(
                modifier = Modifier.width(116.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TiltedConcentricStadiumRings(
                    data = data,
                    activeMinutes = activeMinutes,
                    activeTarget = activeTarget,
                    modifier = Modifier.size(88.dp)
                )

                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MetricTextRow(
                        icon = "🔥",
                        current = data.calories,
                        target = data.caloriesTarget
                    )
                    MetricTextRow(
                        icon = "👟",
                        current = data.steps,
                        target = data.stepsTarget
                    )
                    MetricTextRow(
                        icon = "🕒",
                        current = activeMinutes,
                        target = activeTarget
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            // 右列：3 条水平虚线轴 + 当前时刻纵向彩色刻度竖条 + 底部 00:00 / 24:00 标尺
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(148.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // 3 条水平虚线轴
                TimelineDashedAxes(
                    fractionOfDay = nowHourFraction,
                    hasCalorieTick = true,
                    hasStepTick = true,
                    hasActiveTick = activeMinutes > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )

                // 底部标尺
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "00:00",
                        fontSize = 10.sp,
                        color = NowBriefColors.TextTertiary
                    )
                    Text(
                        text = "24:00",
                        fontSize = 10.sp,
                        color = NowBriefColors.TextTertiary
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // 最右侧官方分页圆点
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .background(NowBriefColors.TextTertiary.copy(alpha = 0.35f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .background(NowBriefColors.TextPrimary.copy(alpha = 0.85f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .background(NowBriefColors.TextTertiary.copy(alpha = 0.35f), CircleShape)
                )
            }
        }
    }
}

@Composable
private fun MetricTextRow(
    icon: String,
    current: Int,
    target: Int
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = icon,
            fontSize = 12.sp
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = current.toString(),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = NowBriefColors.TextPrimary
            )
            Text(
                text = "/$target",
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                color = NowBriefColors.TextTertiary
            )
        }
    }
}

/**
 * 右侧三条水平虚线轴与实时竖条刻度
 */
@Composable
private fun TimelineDashedAxes(
    fractionOfDay: Float,
    hasCalorieTick: Boolean,
    hasStepTick: Boolean,
    hasActiveTick: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val lineSpacing = size.height / 3f
        val tickWidth = 2.5.dp.toPx()
        val tickHalfHeight = 7.dp.toPx()
        val currentX = (size.width * fractionOfDay.coerceIn(0f, 1f)).coerceIn(tickWidth, size.width - tickWidth)

        val axes = listOf(
            Triple(lineSpacing * 0.5f, NowBriefColors.RingOrange, hasCalorieTick),
            Triple(lineSpacing * 1.5f, NowBriefColors.RingLime, hasStepTick),
            Triple(lineSpacing * 2.5f, NowBriefColors.RingSky, hasActiveTick)
        )

        axes.forEach { (y, tickColor, hasTick) ->
            // 绘制横向虚线轴
            drawLine(
                color = Color(0x308E8E93),
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
            )

            // 绘制当前时刻竖条刻度
            if (hasTick) {
                drawRoundRect(
                    color = tickColor,
                    topLeft = Offset(currentX - tickWidth / 2f, y - tickHalfHeight),
                    size = Size(tickWidth, tickHalfHeight * 2f),
                    cornerRadius = CornerRadius(1.25.dp.toPx(), 1.25.dp.toPx())
                )
            }
        }
    }
}

/**
 * 45° 倾斜的跑道同心三环
 */
@Composable
private fun TiltedConcentricStadiumRings(
    data: RainbowRingsData,
    activeMinutes: Int,
    activeTarget: Int,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 7.5.dp.toPx()
        val ringSpacing = 2.5.dp.toPx()

        val ringConfigs = listOf(
            Triple(NowBriefColors.RingOrange, data.calories.toFloat() / maxOf(1, data.caloriesTarget), 0),
            Triple(NowBriefColors.RingLime, data.steps.toFloat() / maxOf(1, data.stepsTarget), 1),
            Triple(NowBriefColors.RingSky, activeMinutes.toFloat() / maxOf(1, activeTarget), 2)
        )

        val stripeStep = 5.dp.toPx()
        val hatchBrush = Brush.linearGradient(
            0.0f to Color.White.copy(alpha = 0.25f),
            0.45f to Color.White.copy(alpha = 0.25f),
            0.50f to Color.Transparent,
            1.0f to Color.Transparent,
            start = Offset(0f, 0f),
            end = Offset(stripeStep, stripeStep),
            tileMode = TileMode.Repeated
        )

        // 旋转 45° 绘制倾斜的跑道圆
        rotate(degrees = 45f, pivot = center) {
            ringConfigs.forEach { (color, progress, index) ->
                drawTiltedConcentricStadiumRing(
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
}

private fun DrawScope.drawTiltedConcentricStadiumRing(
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

    // 绘制暗轨背景
    drawPath(
        path = stadiumPath,
        color = color.copy(alpha = 0.16f),
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )

    // 绘制斜纹
    drawPath(
        path = stadiumPath,
        brush = hatchBrush,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
    )

    // 绘制当前进度及进度端点圆形圆球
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

        // 在进度头部绘制立体端点圆球 (Dot Head)
        val pos = floatArrayOf(0f, 0f)
        val tan = floatArrayOf(0f, 0f)
        if (pm.getSegment(0f, segmentLength, Path(), true)) {
            // PathMeasure 测量端点坐标
            val tempPm = PathMeasure().apply { setPath(progressPath, false) }
            val tipDistance = tempPm.length
            val headRadius = strokeWidth * 0.52f
            // 通过获取端点绘制圆球
            drawCircle(
                color = color,
                radius = headRadius,
                center = Offset(cx, top) // 起点圆球
            )
        }
    }
}
