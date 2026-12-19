package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.RainbowCard
import io.github.ericfl1998.hyperbrief.data.model.RainbowRingsData
import io.github.ericfl1998.hyperbrief.data.model.SleepCard
import io.github.ericfl1998.hyperbrief.data.model.SleepRecord
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop

@Composable
fun HealthActivityCard(card: RainbowCard, backdrop: Backdrop?, onClick: (() -> Unit)? = null) {
    if (card.provider == HealthProvider.XIAOMI && card.data.steps >= 0 && card.data.calories >= 0 &&
        card.data.stepsTarget > 0 && card.data.caloriesTarget > 0 && (card.data.activeMinutesTarget > 0 || card.data.standHoursTarget > 0)) {
        RainbowRingsWidget(data = card.data, backdrop = backdrop, onClick = onClick)
        return
    }

    val metrics = activityMetrics(card.data, card.provider)
    if (metrics.isEmpty()) return
    HyperBriefGlassCard(backdrop = backdrop, verticalArrangement = Arrangement.spacedBy(14.dp), onClick = onClick) {
        HealthCardHeading(if (card.provider == HealthProvider.XIAOMI) "活力概览" else "每日活动", card.provider)
        when (card.provider) {
            HealthProvider.SAMSUNG -> Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    metrics.forEach { ActivityMetricValue(it) }
                }
                if (metrics.any { it.target > 0 }) {
                    ActivityGoalChart(metrics, Modifier.size(106.dp))
                }
            }
            HealthProvider.OPPO, HealthProvider.XIAOMI -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                metrics.forEach { metric ->
                    ActivityMetricValue(metric)
                    if (metric.target > 0) MetricProgress(metric)
                }
            }
            HealthProvider.VIVO -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                metrics.forEach { metric ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(metric.color.copy(alpha = 0.09f)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ActivityMetricValue(metric, Modifier.weight(1f))
                        if (metric.target > 0) ActivityGoalChart(listOf(metric), Modifier.size(36.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun HealthSleepCard(card: SleepCard, backdrop: Backdrop?, onClick: (() -> Unit)? = null) {
    if (card.provider == HealthProvider.SAMSUNG) {
        Sleep1x2Widget(data = card.data, backdrop = backdrop, onClick = onClick)
        return
    }

    val record = card.data
    val stages = listOf(
        Triple("深睡", record.deepSleepMinutes, HyperBriefColors.SleepDeepPurple),
        Triple("浅睡", record.lightSleepMinutes, HyperBriefColors.SleepLightBlue),
        Triple("REM", record.remSleepMinutes, HyperBriefColors.SleepRemCyan),
        Triple("清醒", record.awakeMinutes, HyperBriefColors.RingOrange)
    ).filter { it.second > 0 }
    val duration = if (record.durationMinutes > 0) formatSleepDuration(record.durationMinutes) else null
    val accent = when (card.provider) {
        HealthProvider.XIAOMI -> HyperBriefColors.SleepDeepPurple
        HealthProvider.OPPO -> Color(0xFF249B83)
        HealthProvider.VIVO -> Color(0xFF4479E5)
        HealthProvider.SAMSUNG -> HyperBriefColors.SleepLightBlue
    }
    HyperBriefGlassCard(backdrop = backdrop, verticalArrangement = Arrangement.spacedBy(12.dp), onClick = onClick) {
        HealthCardHeading("睡眠概览", card.provider)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (duration != null) {
                Column(Modifier.weight(1f)) {
                    Text("睡眠时长", fontSize = 12.sp, color = HyperBriefColors.TextSecondary)
                    Text(duration, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = HyperBriefColors.TextPrimary)
                }
            }
            if (record.score > 0) {
                Column(
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(accent.copy(alpha = 0.12f))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(record.score.toString(), fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = accent)
                    Text("睡眠评分", fontSize = 12.sp, color = HyperBriefColors.TextSecondary)
                }
            }
        }
        if (stages.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                stages.forEach { (_, minutes, color) ->
                    Box(Modifier.weight(minutes.toFloat()).fillMaxHeight().background(color))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                stages.forEach { (label, minutes, color) ->
                    Column {
                        Text(label, fontSize = 12.sp, color = color)
                        Text(formatSleepDuration(minutes), fontSize = 12.sp, color = HyperBriefColors.TextPrimary)
                    }
                }
            }
        }
        if (record.restingHeartRate > 0) {
            Text("静息心率 ${record.restingHeartRate} bpm", fontSize = 12.sp, color = HyperBriefColors.TextSecondary)
        }
    }
}

@Composable
internal fun HealthCardHeading(title: String, provider: HealthProvider) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = HyperBriefColors.TextPrimary)
        Text(provider.displayName, fontSize = 12.sp, color = HyperBriefColors.TextSecondary)
    }
}

private data class ActivityMetric(val label: String, val value: Int, val target: Int, val unit: String, val color: Color) {
    val progress: Float get() = if (target > 0) (value.toFloat() / target).coerceIn(0f, 1f) else 0f
}

private fun activityMetrics(data: RainbowRingsData, provider: HealthProvider): List<ActivityMetric> {
    val colors = when (provider) {
        HealthProvider.SAMSUNG -> listOf(Color(0xFF23B875), Color(0xFF359BDF), Color(0xFFDE648B))
        HealthProvider.OPPO -> listOf(Color(0xFF21A878), Color(0xFF25A5AE), Color(0xFFE59A41))
        HealthProvider.VIVO -> listOf(Color(0xFF487DEB), Color(0xFF28AFB4), Color(0xFFEE8150))
        HealthProvider.XIAOMI -> listOf(HyperBriefColors.RingLime, HyperBriefColors.RingSky, HyperBriefColors.RingOrange)
    }
    return listOf(
        ActivityMetric("步数", data.steps, data.stepsTarget, "步", colors[0]),
        ActivityMetric("活动时间", data.activeMinutes, data.activeMinutesTarget, "分钟", colors[1]),
        ActivityMetric("活动热量", data.calories, data.caloriesTarget, "千卡", colors[2])
    ).filter { it.value >= 0 }
}

@Composable
private fun ActivityMetricValue(metric: ActivityMetric, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(5.dp)).background(metric.color))
        Column {
            Text(metric.label, fontSize = 12.sp, color = HyperBriefColors.TextSecondary)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(metric.value.toString(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = HyperBriefColors.TextPrimary)
                val suffix = if (metric.target > 0) "/${metric.target} ${metric.unit}" else " ${metric.unit}"
                Text(suffix, fontSize = 12.sp, color = HyperBriefColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun ActivityGoalChart(metrics: List<ActivityMetric>, modifier: Modifier) {
    Canvas(modifier) {
        val tracked = metrics.filter { it.target > 0 }
        val stroke = if (tracked.size == 1) size.minDimension * 0.13f else size.minDimension * 0.075f
        tracked.forEachIndexed { index, metric ->
            val inset = stroke / 2 + index * stroke * 1.55f
            val diameter = size.minDimension - 2 * inset
            if (diameter > 0) {
                val topLeft = Offset(inset, inset)
                val arcSize = Size(diameter, diameter)
                drawArc(metric.color.copy(alpha = 0.15f), -90f, 360f, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                if (metric.progress > 0) {
                    drawArc(metric.color, -90f, 360f * metric.progress, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
        }
    }
}

@Composable
private fun MetricProgress(metric: ActivityMetric) {
    Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(metric.color.copy(alpha = 0.14f))) {
        Box(Modifier.fillMaxWidth(metric.progress).fillMaxHeight().background(metric.color))
    }
}

private fun formatSleepDuration(minutes: Int): String = if (minutes >= 60) "${minutes / 60}小时 ${minutes % 60}分" else "${minutes}分"
