package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.CommuteData
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Car
import top.yukonga.miuix.kmp.symbol.toImageVector

/**
 * 三星 Now brief 通勤卡片 (suggestion_ui_view_commuting_to_office)：
 * 20dp 图标 + 16sp 标题，下方 13sp 描述；缺什么就不显示什么。
 */
@Composable
fun Commute1x1Widget(
    data: CommuteData = CommuteData(),
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    title: String = "通勤路况",
    onClick: (() -> Unit)? = null
) {
    val hasDuration = data.durationMinutes > 0
    val condition = data.condition
    val route = data.routeName
    if (!hasDuration && condition.isBlank() && route.isBlank() && data.suggestion.isBlank()) return

    val conditionColor = when {
        condition.contains("拥堵") || condition.contains("堵") -> Color(0xFFE53935)
        condition.contains("缓行") -> Color(0xFFFB8C00)
        else -> HyperBriefColors.EmeraldGreen
    }
    val routeLine = listOf(route.takeUnless { "→" in it }.orEmpty(), condition).filter { it.isNotBlank() }.joinToString(" · ")

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MiuixIcons.Symbol.Car.toImageVector(),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = HyperBriefColors.TextPrimary,
            )
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            GlassPill(
                backdrop = backdrop,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = route.takeIf { "→" in it } ?: "高德地图",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = HyperBriefColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 120.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = if (hasDuration) "预计 ${data.durationMinutes} 分钟" else "通勤路况",
                fontSize = if (hasDuration) 26.sp else 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = conditionColor,
            )
            if (routeLine.isNotBlank()) {
                Text(
                    text = routeLine,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = conditionColor,
                    maxLines = 1,
                )
            }
        }

        if (data.suggestion.isNotBlank()) {
            val suggestionText = if (data.suggestion.startsWith("建议")) {
                data.suggestion
            } else {
                "建议：${data.suggestion}"
            }
            Text(
                text = suggestionText,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = HyperBriefColors.TextSecondary,
            )
        }
    }
}
