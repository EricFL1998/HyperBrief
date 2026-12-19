package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.CarCard
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.ExpressCard
import io.github.ericfl1998.hyperbrief.data.model.MusicCard
import io.github.ericfl1998.hyperbrief.data.model.RainbowCard
import io.github.ericfl1998.hyperbrief.data.model.SleepCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import io.github.ericfl1998.hyperbrief.data.source.CarCondition
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import io.github.ericfl1998.hyperbrief.data.source.SmartCarAdvisor
import io.github.ericfl1998.hyperbrief.data.source.formatBar
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import kotlin.math.roundToInt

internal const val COMPACT_CARD_HEIGHT_DP = 158f

/**
 * 根据卡片当前状态自动决定是否适合 2x2 小卡片：
 * - 天气无预警时可紧凑显示；有预警时让位给异常天气卡/整行展示
 * - 睡眠有评分或时长时可紧凑显示
 * - 普通通勤路况可紧凑显示；带明确目的地/出发时间的通勤保留 4x2
 * - 活动数据可紧凑显示
 */
internal fun isCompactCard(card: BriefingCard): Boolean = when (card) {
    is WeatherCard -> card.data.alert.isBlank() && card.data.condition.isNotBlank()
    is RainbowCard -> card.data.steps >= 0 || card.data.calories >= 0 || card.data.activeMinutes >= 0
    is SleepCard -> card.data.durationMinutes > 0 || card.data.score > 0
    is CommuteCard -> card.targetId.isBlank() && card.data.durationMinutes > 0
    is CarCard -> {
        if (card.climate != null) return false
        val assessment = SmartCarAdvisor.assess(card.data, card.provider)
        assessment.condition == CarCondition.NORMAL && !assessment.isAlert && card.data.hasData
    }
    is ExpressCard -> {
        val pending = card.parcels.filter { it.isPendingPickup }
        pending.size == 1 && !pending.first().isArrivedForPickup
    }
    is MusicCard -> card.data.songTitle.isNotBlank() && card.recommendations.isEmpty()
    else -> false
}

/**
 * 把相邻的可紧凑卡片两两组成一行，其余卡片保持整行。
 */
internal fun groupCardsForLayout(cards: List<BriefingCard>): List<List<BriefingCard>> {
    val rows = mutableListOf<List<BriefingCard>>()
    var index = 0
    while (index < cards.size) {
        val current = cards[index]
        val next = cards.getOrNull(index + 1)
        if (isCompactCard(current) && next != null && isCompactCard(next)) {
            rows += listOf(current, next)
            index += 2
        } else {
            rows += listOf(current)
            index += 1
        }
    }
    return rows
}

@Composable
internal fun CompactCardWidget(
    card: BriefingCard,
    backdrop: Backdrop?,
    onClick: (() -> Unit)?,
) {
    when (card) {
        is WeatherCard -> CompactWeatherCard(card, backdrop, onClick)
        is RainbowCard -> CompactActivityCard(card, backdrop, onClick)
        is SleepCard -> CompactSleepCard(card, backdrop, onClick)
        is CommuteCard -> CompactCommuteCard(card, backdrop, onClick)
        is CarCard -> CompactCarCard(card, backdrop, onClick)
        is ExpressCard -> CompactExpressCard(card, backdrop, onClick)
        is MusicCard -> CompactMusicCard(card, backdrop, onClick)
        else -> Unit
    }
}

@Composable
private fun CompactWeatherCard(card: WeatherCard, backdrop: Backdrop?, onClick: (() -> Unit)?) {
    val data = card.data
    val conditionText = data.condition.ifBlank { "天气" }
    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = Modifier.height(COMPACT_CARD_HEIGHT_DP.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = data.city.ifBlank { "当前位置" },
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = conditionText,
                fontSize = 12.sp,
                color = HyperBriefColors.TextSecondary,
                maxLines = 1,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            WeatherGlyph(
                condition = conditionText,
                modifier = Modifier.size(54.dp),
            )
            Text(
                text = data.temp?.let { "$it°" } ?: "--°",
                fontSize = 44.sp,
                lineHeight = 46.sp,
                fontWeight = FontWeight.Light,
                color = HyperBriefColors.TextPrimary,
            )
        }
        val range = if (data.tempMin != null && data.tempMax != null) {
            "${data.tempMin}° ~ ${data.tempMax}°"
        } else data.feelTemp?.let { "体感 $it°" }.orEmpty()
        if (range.isNotBlank()) {
            Text(
                text = range,
                fontSize = 11.sp,
                color = HyperBriefColors.TextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CompactSleepCard(card: SleepCard, backdrop: Backdrop?, onClick: (() -> Unit)?) {
    val record = card.data
    val accent = when (card.provider) {
        HealthProvider.XIAOMI -> HyperBriefColors.SleepDeepPurple
        HealthProvider.OPPO -> Color(0xFF249B83)
        HealthProvider.VIVO -> Color(0xFF4479E5)
        HealthProvider.SAMSUNG -> HyperBriefColors.SleepLightBlue
    }
    val duration = if (record.durationMinutes > 0) {
        "${record.durationMinutes / 60}h ${record.durationMinutes % 60}m"
    } else ""
    val stages = listOf(
        Triple("深睡", record.deepSleepMinutes, HyperBriefColors.SleepDeepPurple),
        Triple("浅睡", record.lightSleepMinutes, HyperBriefColors.SleepLightBlue),
        Triple("REM", record.remSleepMinutes, HyperBriefColors.SleepRemCyan),
        Triple("清醒", record.awakeMinutes, HyperBriefColors.RingOrange)
    ).filter { it.second > 0 }
    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = Modifier.height(COMPACT_CARD_HEIGHT_DP.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "睡眠",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            Text(
                text = card.provider.displayName,
                fontSize = 11.sp,
                color = HyperBriefColors.TextSecondary,
            )
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (record.score > 0) record.score.toString() else "--",
                fontSize = 40.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
            )
            if (duration.isNotBlank()) {
                Text(
                    text = duration,
                    fontSize = 12.sp,
                    color = HyperBriefColors.TextSecondary,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        if (stages.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                stages.forEach { (_, minutes, color) ->
                    Box(Modifier.weight(minutes.toFloat()).fillMaxHeight().background(color))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        val summary = buildList {
            if (record.deepSleepMinutes > 0) add("深睡 ${record.deepSleepMinutes}分")
            if (record.restingHeartRate > 0) add("心率 ${record.restingHeartRate}")
            if (record.remSleepMinutes > 0) add("REM ${record.remSleepMinutes}分")
        }.joinToString(" · ")
        if (summary.isNotBlank()) {
            Text(
                text = summary,
                fontSize = 11.sp,
                color = HyperBriefColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CompactActivityCard(card: RainbowCard, backdrop: Backdrop?, onClick: (() -> Unit)?) {
    val data = card.data
    val stepsTarget = data.stepsTarget.coerceAtLeast(1)
    val stepProgress = (data.steps.toFloat() / stepsTarget).coerceIn(0f, 1f)
    val activityValue = if (data.activeMinutes >= 0) data.activeMinutes else data.standHours
    val activityTarget = if (data.activeMinutes >= 0) data.activeMinutesTarget else data.standHoursTarget
    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = Modifier.height(COMPACT_CARD_HEIGHT_DP.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "今日活动",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            Text(
                text = card.provider.displayName,
                fontSize = 11.sp,
                color = HyperBriefColors.TextSecondary,
            )
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = data.steps.coerceAtLeast(0).toString(),
                fontSize = 32.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.RingLime,
            )
            Text(
                text = "步",
                fontSize = 12.sp,
                color = HyperBriefColors.TextSecondary,
                modifier = Modifier.padding(bottom = 5.dp),
            )
        }
        Box(
            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
                .background(HyperBriefColors.RingLime.copy(alpha = 0.16f)),
        ) {
            if (stepProgress > 0f) {
                Box(
                    modifier = Modifier.fillMaxWidth(stepProgress).height(7.dp)
                        .clip(RoundedCornerShape(4.dp)).background(HyperBriefColors.RingLime),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("热量", fontSize = 10.sp, color = HyperBriefColors.TextTertiary)
                Text("${data.calories.coerceAtLeast(0)} 千卡", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = HyperBriefColors.TextPrimary)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (activityTarget > 0) "目标 $activityTarget" else "活动", fontSize = 10.sp, color = HyperBriefColors.TextTertiary)
                Text("$activityValue 分钟", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = HyperBriefColors.TextPrimary)
            }
        }
    }
}

@Composable
private fun CompactCommuteCard(card: CommuteCard, backdrop: Backdrop?, onClick: (() -> Unit)?) {
    val data = card.data
    val title = card.purpose.ifBlank { data.routeName }.ifBlank { "通勤路况" }
    val conditionColor = when {
        data.condition.contains("拥堵") || data.condition.contains("堵") -> Color(0xFFE53935)
        data.condition.contains("缓行") -> Color(0xFFFB8C00)
        else -> HyperBriefColors.EmeraldGreen
    }
    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = Modifier.height(COMPACT_CARD_HEIGHT_DP.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title.take(12),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (data.condition.isNotBlank()) {
                Text(
                    text = data.condition,
                    fontSize = 11.sp,
                    color = conditionColor,
                    maxLines = 1,
                )
            }
        }
        Text(
            text = if (data.durationMinutes > 0) "${data.durationMinutes} 分钟" else "路况",
            fontSize = 30.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.SemiBold,
            color = conditionColor,
        )
        if (data.routeName.isNotBlank()) {
            Text(
                text = data.routeName,
                fontSize = 12.sp,
                color = HyperBriefColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.weight(1f))
        if (data.suggestion.isNotBlank()) {
            Text(
                text = if (data.suggestion.startsWith("建议")) data.suggestion else "建议：${data.suggestion}",
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = HyperBriefColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CompactCarCard(card: CarCard, backdrop: Backdrop?, onClick: (() -> Unit)?) {
    val data = card.data
    val battery = data.batteryPercent ?: data.fuelPercent
    val energyLabel = if (data.batteryPercent != null) "电量" else "油量"
    val range = data.remainingRangeKm ?: data.realRangeKm
    val batteryColor = if (battery != null && battery <= 30) HyperBriefColors.RingOrange else HyperBriefColors.EmeraldGreen
    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = Modifier.height(COMPACT_CARD_HEIGHT_DP.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "我的座驾",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            Text(
                text = "正常",
                fontSize = 11.sp,
                color = HyperBriefColors.EmeraldGreen,
            )
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = battery?.let { "$it%" } ?: "--",
                fontSize = 40.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Bold,
                color = batteryColor,
            )
            if (battery != null) {
                Text(
                    text = energyLabel,
                    fontSize = 11.sp,
                    color = HyperBriefColors.TextSecondary,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            if (range != null) {
                Text(
                    text = "$range km",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = HyperBriefColors.TextSecondary,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        if (battery != null) {
            Box(
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
                    .background(batteryColor.copy(alpha = 0.16f)),
            ) {
                val progress = (battery / 100f).coerceIn(0f, 1f)
                if (progress > 0f) {
                    Box(
                        modifier = Modifier.fillMaxWidth(progress).height(7.dp)
                            .clip(RoundedCornerShape(4.dp)).background(batteryColor),
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        val footer = buildList {
            if (range != null) add("剩余续航 $range km")
            data.model.takeIf { it.isNotBlank() }?.let { add(it.take(12)) }
        }.joinToString(" · ")
        if (footer.isNotBlank()) {
            Text(
                text = footer,
                fontSize = 11.sp,
                color = HyperBriefColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CompactExpressCard(card: ExpressCard, backdrop: Backdrop?, onClick: (() -> Unit)?) {
    val parcel = card.parcels.firstOrNull { it.isPendingPickup } ?: return
    val status = parcel.status.replace("，点击查看>>", "").replace("点击查看>>", "").trim()
    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = Modifier.height(COMPACT_CARD_HEIGHT_DP.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "快递动态",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            Text(
                text = "在途",
                fontSize = 11.sp,
                color = HyperBriefColors.RingOrange,
            )
        }
        Text(
            text = parcel.courier.ifBlank { "包裹" },
            fontSize = 22.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.SemiBold,
            color = HyperBriefColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        if (status.isNotBlank()) {
            Text(
                text = status,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = HyperBriefColors.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (parcel.order.isNotBlank()) {
            Text(
                text = "运单 ${parcel.order.take(18)}",
                fontSize = 10.sp,
                color = HyperBriefColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CompactMusicCard(card: MusicCard, backdrop: Backdrop?, onClick: (() -> Unit)?) {
    val song = card.data
    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = Modifier.height(COMPACT_CARD_HEIGHT_DP.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "为你推荐",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            Text(
                text = song.provider.displayName,
                fontSize = 11.sp,
                color = HyperBriefColors.TextSecondary,
            )
        }
        Text(
            text = song.displayTitle,
            fontSize = 18.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.SemiBold,
            color = HyperBriefColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        val meta = listOf(song.artist, song.tag).filter { it.isNotBlank() }.joinToString(" · ")
        if (meta.isNotBlank()) {
            Text(
                text = meta,
                fontSize = 11.sp,
                color = HyperBriefColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "点击打开${song.provider.displayName}",
            fontSize = 11.sp,
            color = HyperBriefColors.EmeraldGreen,
        )
    }
}
