package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.CarCard
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import kotlin.math.roundToInt

/**
 * 小米汽车状态卡片：展示从小米汽车 App 同步到的电量、续航、里程与温度。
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
    val battery = data.batteryPercent
    val batteryColor = when {
        battery == null -> HyperBriefColors.EmeraldGreen
        battery <= 20 -> HyperBriefColors.RingOrange
        else -> HyperBriefColors.EmeraldGreen
    }
    val metrics = buildList {
        data.remainingRangeKm?.let { add("剩余续航" to "$it km") }
        data.cltcRangeKm?.let { add("CLTC" to "$it km") }
        data.realRangeKm?.let { add("真实续航" to "$it km") }
        data.totalMileageKm?.let { add("累计里程" to "${it.roundToInt()} km") }
        data.insideTempC?.let { add("车内温度" to "${it.roundToInt()}℃") }
        data.outsideTempC?.let { add("车外温度" to "${it.roundToInt()}℃") }
    }

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "我的座驾",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            val badge = data.model.takeIf { it.isNotBlank() }?.take(14)
                ?: data.chargeState?.takeIf { it != 0 }?.let { "充电中" }
            if (badge != null) {
                GlassPill(
                    backdrop = backdrop,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    tint = HyperBriefColors.EmeraldGreen.copy(alpha = 0.12f),
                ) {
                    Text(
                        text = badge,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HyperBriefColors.EmeraldGreen,
                        maxLines = 1,
                    )
                }
            }
        }

        if (battery != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = "$battery%",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = batteryColor,
                )
                val state = data.chargeState?.takeIf { it != 0 }?.let { " · 充电中" }.orEmpty()
                Text(
                    text = "电量$state",
                    fontSize = 11.sp,
                    color = HyperBriefColors.TextTertiary,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(HyperBriefColors.TextTertiary.copy(alpha = 0.15f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth((battery / 100f).coerceIn(0f, 1f))
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(batteryColor),
                )
            }
        }

        metrics.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                rowItems.forEach { (label, value) ->
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            color = HyperBriefColors.TextTertiary,
                            maxLines = 1,
                        )
                        Text(
                            text = value,
                            fontSize = 14.sp,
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

        Text(
            text = "点击打开小米汽车",
            fontSize = 11.sp,
            color = HyperBriefColors.EmeraldGreen,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
