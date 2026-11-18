package com.xiaomi.nowbrief.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaomi.nowbrief.data.model.CommuteData
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text

/**
 * 通勤路况小组件。数据来自高德 hook 回传，缺什么就不显示什么：
 * 没有耗时不显示“28 分钟”，没有路线不显示路线胶囊，没有建议不显示建议条。
 */
@Composable
fun Commute1x1Widget(
    data: CommuteData = CommuteData(),
    modifier: Modifier = Modifier
) {
    val hasDuration = data.durationMinutes > 0
    val condition = data.condition
    val route = data.routeName
    if (!hasDuration && condition.isBlank() && route.isBlank() && data.suggestion.isBlank()) return

    val conditionColor = when {
        condition.contains("拥堵") || condition.contains("堵") -> androidx.compose.ui.graphics.Color(0xFFE53935)
        condition.contains("缓行") -> androidx.compose.ui.graphics.Color(0xFFFB8C00)
        else -> NowBriefColors.EmeraldGreen
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "🚗 通勤路况",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = NowBriefColors.TextPrimary
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = NowBriefColors.NestedBoxBackground
                ) {
                    Text(
                        text = "家 ➔ 公司",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = NowBriefColors.TextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = if (hasDuration) "预计 ${data.durationMinutes} 分钟" else "路况更新中",
                    fontSize = if (hasDuration) 24.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = conditionColor
                )

                val routeLine = listOf(route, condition).filter { it.isNotBlank() }.joinToString(" · ")
                if (routeLine.isNotBlank()) {
                    Text(
                        text = routeLine,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = conditionColor
                    )
                }
            }

            if (data.suggestion.isNotBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = conditionColor.copy(alpha = 0.08f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "💡 ${data.suggestion}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = NowBriefColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}
