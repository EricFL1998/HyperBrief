package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.CarCard
import io.github.ericfl1998.hyperbrief.data.model.CarClimateMode
import io.github.ericfl1998.hyperbrief.data.model.CarClimateRequest
import io.github.ericfl1998.hyperbrief.data.model.CarData
import io.github.ericfl1998.hyperbrief.data.source.CarAssessment
import io.github.ericfl1998.hyperbrief.data.source.CarCondition
import io.github.ericfl1998.hyperbrief.data.source.CarFocus
import io.github.ericfl1998.hyperbrief.data.source.SmartCarAdvisor
import io.github.ericfl1998.hyperbrief.data.source.TirePressureParser
import io.github.ericfl1998.hyperbrief.data.source.formatBar
import io.github.ericfl1998.hyperbrief.data.source.toTirePressureReading
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import kotlin.math.roundToInt

/**
 * 智能座驾卡片：根据当前状态切换布局重点。
 * - 电量低：电池进度主视觉
 * - 续航低：剩余续航进度主视觉
 * - 充电中：充电进度主视觉
 * - 温度异常：车内温度主视觉
 * - 正常：电量与车辆数据概览
 */
@Composable
fun CarCardWidget(
    card: CarCard,
    backdrop: Backdrop? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val data = card.data
    if (!data.hasData) return
    if (card.climate != null) {
        CarClimateControlCard(card = card, backdrop = backdrop, onClick = onClick, modifier = modifier)
        return
    }
    val assessment = SmartCarAdvisor.assess(data, card.provider)
    val accent: Color = when (assessment.condition) {
        CarCondition.CRITICAL, CarCondition.WARNING -> HyperBriefColors.RingOrange
        CarCondition.CHARGING -> HyperBriefColors.RingSky
        CarCondition.NORMAL -> HyperBriefColors.EmeraldGreen
    }
    val contentPadding = when (assessment.focus) {
        CarFocus.BATTERY, CarFocus.RANGE, CarFocus.TEMPERATURE, CarFocus.TIRE, CarFocus.CHARGING ->
            PaddingValues(horizontal = 14.dp, vertical = 14.dp)
        CarFocus.NORMAL -> PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    }

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        onClick = onClick,
    ) {
        CarHeader(data = data, assessment = assessment, accent = accent, backdrop = backdrop)

        when (assessment.focus) {
            CarFocus.BATTERY, CarFocus.CHARGING -> BatteryHero(
                data = data,
                assessment = assessment,
                accent = accent,
            )
            CarFocus.RANGE -> RangeHero(
                data = data,
                assessment = assessment,
                accent = accent,
            )
            CarFocus.TEMPERATURE -> TemperatureHero(
                data = data,
                assessment = assessment,
                accent = accent,
            )
            CarFocus.TIRE -> TirePressureHero(
                data = data,
                assessment = assessment,
                accent = accent,
            )
            CarFocus.NORMAL -> GenericCarOverview(
                data = data,
                assessment = assessment,
                accent = accent,
            )
        }

        assessment.alerts.filter { it != assessment.headline }.forEach { alert ->
            Text(
                text = alert,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = accent,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        val suggestionText = card.contextHint.ifBlank { assessment.suggestion }
        if (suggestionText.isNotBlank()) {
            Text(
                text = suggestionText,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = HyperBriefColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Text(
            text = "点击打开${card.provider.displayName}",
            fontSize = 11.sp,
            color = HyperBriefColors.EmeraldGreen,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun CarClimateControlCard(
    card: CarCard,
    backdrop: Backdrop?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val data = card.data
    val climate = card.climate ?: return
    val isHeat = climate.mode == CarClimateMode.HEAT
    val accent = if (isHeat) HyperBriefColors.RingOrange else HyperBriefColors.RingSky
    val assessment = SmartCarAdvisor.assess(data, card.provider)
    val modeLabel = if (isHeat) "提前制热" else "提前制冷"
    val targetLabel = if (isHeat) "建议预热温度" else "建议预冷温度"

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "空调控制",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HyperBriefColors.TextPrimary,
                )
                Text(
                    text = listOfNotNull(
                        data.model.takeIf { it.isNotBlank() }?.take(20),
                        "即将用车",
                    ).joinToString(" · "),
                    fontSize = 11.sp,
                    color = HyperBriefColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            GlassPill(
                backdrop = backdrop,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                tint = accent.copy(alpha = 0.14f),
            ) {
                Text(
                    text = modeLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    maxLines = 1,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = targetLabel,
                    fontSize = 11.sp,
                    color = HyperBriefColors.TextTertiary,
                )
                Text(
                    text = "${climate.targetTempC}℃",
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    lineHeight = 42.sp,
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                climate.outsideTempC?.let { outside ->
                    TempCompareRow(
                        label = "车外",
                        value = "${outside}℃",
                        color = if (isHeat) HyperBriefColors.RingSky else HyperBriefColors.RingOrange,
                    )
                }
                climate.insideTempC?.let { inside ->
                    TempCompareRow(
                        label = "车内",
                        value = "${inside}℃",
                        color = accent,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.10f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (isHeat) "建议提前开启制热预热" else "建议提前开启空调制冷",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    maxLines = 1,
                )
                Text(
                    text = climate.reason.ifBlank {
                        if (isHeat) "车内外温度偏低，提前暖车更舒适。" else "车内外温度偏高，提前降温更舒适。"
                    },
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = HyperBriefColors.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (assessment.isAlert) {
            Text(
                text = assessment.headline,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = HyperBriefColors.RingOrange,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Text(
            text = "点击打开${card.provider.displayName}",
            fontSize = 11.sp,
            color = HyperBriefColors.EmeraldGreen,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun TempCompareRow(
    label: String,
    value: String,
    color: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = HyperBriefColors.TextTertiary,
        )
        Text(
            text = value,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
    }
}

@Composable
private fun CarHeader(
    data: CarData,
    assessment: CarAssessment,
    accent: Color,
    backdrop: Backdrop?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "我的座驾",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            data.model.takeIf { it.isNotBlank() }?.let { model ->
                Text(
                    text = model.take(20),
                    fontSize = 11.sp,
                    color = HyperBriefColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        GlassPill(
            backdrop = backdrop,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            tint = accent.copy(alpha = 0.14f),
        ) {
            Text(
                text = assessment.badge,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BatteryHero(
    data: CarData,
    assessment: CarAssessment,
    accent: Color,
) {
    val battery = data.batteryPercent ?: data.fuelPercent
    val isFuel = data.batteryPercent == null && data.fuelPercent != null
    val energyLabel = if (isFuel) "油量" else "电量"
    val range = data.remainingRangeKm ?: data.realRangeKm
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BatteryShape(
            percent = battery ?: 0,
            color = accent,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = battery?.let { "$it%" } ?: "充电中",
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    lineHeight = 38.sp,
                )
            }
            Text(
                text = when {
                    assessment.condition == CarCondition.CHARGING ->
                        listOfNotNull(range?.let { "剩余续航 $it km" }, "正在充电").joinToString(" · ")
                    isFuel && battery != null && battery <= 10 -> "油量告急，请尽快加油"
                    isFuel -> "油量偏低，建议顺路加油"
                    battery != null && battery <= 10 -> "电量告急，立即补能"
                    else -> "电量偏低，尽快充电"
                },
                fontSize = 12.sp,
                color = HyperBriefColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            ProgressBar(
                fraction = (battery ?: 0) / 100f,
                color = accent,
                height = 10.dp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
    Text(
        text = assessment.headline,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold,
        color = accent,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun RangeHero(
    data: CarData,
    assessment: CarAssessment,
    accent: Color,
) {
    val range = data.remainingRangeKm ?: data.realRangeKm ?: 0
    val capacity = data.cltcRangeKm?.takeIf { it > range } ?: maxOf(range, 400)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = "剩余续航",
                fontSize = 11.sp,
                color = HyperBriefColors.TextTertiary,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "$range",
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    lineHeight = 42.sp,
                )
                Text(
                    text = " km",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = accent,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        (data.batteryPercent ?: data.fuelPercent)?.let { battery ->
            val energyLabel = if (data.batteryPercent != null) "当前电量" else "当前油量"
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = energyLabel,
                    fontSize = 11.sp,
                    color = HyperBriefColors.TextTertiary,
                )
                Text(
                    text = "$battery%",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HyperBriefColors.TextPrimary,
                )
            }
        }
    }
    ProgressBar(
        fraction = range.toFloat() / capacity.coerceAtLeast(1),
        color = accent,
        height = 10.dp,
    )
    Text(
        text = if (data.cltcRangeKm != null && data.cltcRangeKm > 0) {
            "续航进度 · 满电约 ${data.cltcRangeKm} km"
        } else {
            assessment.headline
        },
        fontSize = 12.sp,
        color = HyperBriefColors.TextSecondary,
    )
}

@Composable
private fun TemperatureHero(
    data: CarData,
    assessment: CarAssessment,
    accent: Color,
) {
    val inside = data.insideTempC
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = "车内温度",
                fontSize = 11.sp,
                color = HyperBriefColors.TextTertiary,
            )
            Text(
                text = inside?.let { "${it.roundToInt()}℃" } ?: assessment.headline,
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                lineHeight = 42.sp,
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            data.outsideTempC?.let { outside ->
                Text(
                    text = "车外 ${outside.roundToInt()}℃",
                    fontSize = 12.sp,
                    color = HyperBriefColors.TextSecondary,
                )
            }
            (data.batteryPercent ?: data.fuelPercent)?.let { battery ->
                val energyLabel = if (data.batteryPercent != null) "电量" else "油量"
                Text(
                    text = "$energyLabel $battery%",
                    fontSize = 12.sp,
                    color = HyperBriefColors.TextSecondary,
                )
            }
            data.remainingRangeKm?.let { range ->
                Text(
                    text = "续航 $range km",
                    fontSize = 12.sp,
                    color = HyperBriefColors.TextSecondary,
                )
            }
        }
    }
    Text(
        text = assessment.headline,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        color = accent,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun TirePressureHero(
    data: CarData,
    assessment: CarAssessment,
    accent: Color,
) {
    val warnings = TirePressureParser.lowWarnings(data.toTirePressureReading())
    val lowKeys = warnings.map { it.positionKey }.toSet()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TireCell(
                label = "左前轮",
                kpa = data.frontLeftTireKpa,
                low = "front_left" in lowKeys,
                accent = accent,
                modifier = Modifier.weight(1f),
            )
            TireCell(
                label = "右前轮",
                kpa = data.frontRightTireKpa,
                low = "front_right" in lowKeys,
                accent = accent,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TireCell(
                label = "左后轮",
                kpa = data.rearLeftTireKpa,
                low = "rear_left" in lowKeys,
                accent = accent,
                modifier = Modifier.weight(1f),
            )
            TireCell(
                label = "右后轮",
                kpa = data.rearRightTireKpa,
                low = "rear_right" in lowKeys,
                accent = accent,
                modifier = Modifier.weight(1f),
            )
        }
    }
    (data.batteryPercent ?: data.fuelPercent)?.let { battery ->
        val energyLabel = if (data.batteryPercent != null) "当前电量" else "当前油量"
        Text(
            text = "$energyLabel $battery%",
            fontSize = 12.sp,
            color = HyperBriefColors.TextSecondary,
        )
    }
    Text(
        text = assessment.headline,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        color = accent,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun TireCell(
    label: String,
    kpa: Int?,
    low: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val valueColor = when {
        kpa == null -> HyperBriefColors.TextTertiary
        low -> HyperBriefColors.RingOrange
        else -> HyperBriefColors.TextPrimary
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (low) HyperBriefColors.RingOrange.copy(alpha = 0.10f) else Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = HyperBriefColors.TextTertiary,
            maxLines = 1,
        )
        Text(
            text = kpa?.let { formatBar(it) } ?: "--",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun GenericCarOverview(
    data: CarData,
    assessment: CarAssessment,
    accent: Color,
) {
    (data.batteryPercent ?: data.fuelPercent)?.let { battery ->
        val batteryColor = if (battery <= 30) HyperBriefColors.RingOrange else HyperBriefColors.EmeraldGreen
        val energyLabel = if (data.batteryPercent != null) "电池电量" else "剩余油量"
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = energyLabel,
                fontSize = 11.sp,
                color = HyperBriefColors.TextTertiary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "$battery%",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = batteryColor,
                )
                ProgressBar(
                    fraction = battery / 100f,
                    color = batteryColor,
                    height = 8.dp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    Text(
        text = if (assessment.condition == CarCondition.NORMAL && assessment.alerts.isEmpty()) {
            "车辆状态正常"
        } else {
            assessment.headline
        },
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        color = HyperBriefColors.TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    val metrics = buildList {
        data.remainingRangeKm?.let { add("剩余续航" to "$it km") }
        if (data.hasTirePressure) {
            val tireText = listOf(
                data.frontLeftTireKpa,
                data.frontRightTireKpa,
                data.rearLeftTireKpa,
                data.rearRightTireKpa
            ).joinToString("/") { kpa ->
                kpa?.let { formatBar(it).removeSuffix(" bar") } ?: "--"
            } + " bar"
            add("胎压" to tireText)
        }
        data.totalMileageKm?.let { add("累计里程" to "${it.roundToInt()} km") }
        data.insideTempC?.let { add("车内温度" to "${it.roundToInt()}℃") }
        data.outsideTempC?.let { add("车外温度" to "${it.roundToInt()}℃") }
        data.chargeState?.let { add("充电状态" to if (it > 0) "充电中" else "未充电") }
        data.cltcRangeKm?.let { add("CLTC" to "$it km") }
        data.realRangeKm?.takeIf { it != data.remainingRangeKm }?.let { add("真实续航" to "$it km") }
    }.take(6)
    if (metrics.isNotEmpty()) {
        metrics.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowItems.forEach { (label, value) ->
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            color = HyperBriefColors.TextTertiary,
                            maxLines = 1,
                        )
                        Text(
                            text = value,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HyperBriefColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (rowItems.size == 1) {
                    Column(modifier = Modifier.weight(1f)) {}
                }
            }
        }
    }
}

@Composable
private fun BatteryShape(percent: Int, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .width(58.dp)
                .height(28.dp)
                .border(2.dp, color.copy(alpha = 0.7f), RoundedCornerShape(7.dp))
                .padding(3.dp),
        ) {
            val fraction = (percent / 100f).coerceIn(0f, 1f)
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(18.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(color),
                )
            }
        }
        Box(
            modifier = Modifier
                .padding(start = 2.dp)
                .width(4.dp)
                .height(12.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color.copy(alpha = 0.7f)),
        )
    }
}

@Composable
private fun ProgressBar(
    fraction: Float,
    color: Color,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(HyperBriefColors.TextTertiary.copy(alpha = 0.15f)),
    ) {
        if (fraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(height)
                    .clip(RoundedCornerShape(height / 2))
                    .background(color),
            )
        }
    }
}
