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
 * 官方 1:1 通勤路况小组件 (Commute 1x1 Widget)
 * - 顶部标题: 🚗 通勤路况 与 家 ➔ 公司
 * - 醒目大字耗时: 预计 28 分钟 (官方翡翠绿 Color(0xFF32B567))
 * - 路线与路况: 四环主路 · 畅通
 * - 避堵出发建议: 建议 08:35 前出发，避开早高峰
 */
@Composable
fun Commute1x1Widget(
    data: CommuteData = CommuteData(),
    modifier: Modifier = Modifier
) {
    val duration = if (data.durationMinutes > 0) data.durationMinutes else 28
    val route = if (data.routeName.isNotBlank()) data.routeName else "四环主路"
    val condition = if (data.condition.isNotBlank()) data.condition else "畅通"
    val suggestion = if (data.suggestion.isNotBlank()) data.suggestion else "建议 08:35 前出发，避开早高峰"

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 顶部栏: 🚗 通勤路况 + 家 ➔ 公司 路线指示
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

            val conditionColor = when {
                condition.contains("拥堵") || condition.contains("堵") -> androidx.compose.ui.graphics.Color(0xFFE53935)
                condition.contains("缓行") -> androidx.compose.ui.graphics.Color(0xFFFB8C00)
                else -> NowBriefColors.EmeraldGreen
            }

            // 大字路况用时与路线路况（颜色依路况拥堵度动态联动）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "预计 $duration 分钟",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = conditionColor
                )

                Text(
                    text = "$route · $condition",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = conditionColor
                )
            }

            // 避堵建议提示卡槽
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
                        text = "💡 $suggestion",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = NowBriefColors.TextPrimary
                    )
                }
            }
        }
    }
}
