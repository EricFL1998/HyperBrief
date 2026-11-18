package com.xiaomi.nowbrief.ui.components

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaomi.nowbrief.data.model.SleepRecord
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import kotlin.math.roundToInt

/**
 * 官方 1:1 昨夜睡眠 1x2 小组件 (Sleep 1x2 Widget)
 * - 纯净标题: 🌙 昨夜睡眠
 * - 大字粗体时长: 7h 48m (或根据 durationMinutes 计算)
 * - 翡翠绿评分胶囊: 89 分 · 优
 * - 三色分期比例条: 深睡紫、浅睡蓝、快速眼动青
 * - 底部横排: 静息心率与规律作息达标评价
 */
@Composable
fun Sleep1x2Widget(
    data: SleepRecord = SleepRecord(),
    modifier: Modifier = Modifier
) {
    val totalMinutes = data.durationMinutes.coerceAtLeast(0)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    val durationText = if (totalMinutes > 0) "${hours}h ${minutes}m" else "--"

    val score = data.score
    val ratingText = when {
        score >= 85 -> "优"
        score >= 70 -> "良"
        score > 0 -> "一般"
        else -> ""
    }

    val segmentTotal = data.deepSleepMinutes + data.lightSleepMinutes + data.remSleepMinutes
    val (deepPct, lightPct, remPct) = if (segmentTotal > 0) {
        val d = (data.deepSleepMinutes.toFloat() / segmentTotal * 100f).roundToInt()
        val l = (data.lightSleepMinutes.toFloat() / segmentTotal * 100f).roundToInt()
        val r = (100 - d - l).coerceAtLeast(0)
        Triple(d, l, r)
    } else {
        Triple(0, 0, 0)
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 顶部纯净标题: 🌙 昨夜睡眠
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "🌙 昨夜睡眠",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = NowBriefColors.TextPrimary
                )
                Text(
                    text = "健康分析",
                    fontSize = 12.sp,
                    color = NowBriefColors.TextSecondary
                )
            }

            // 大字时长与翡翠绿评分胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = durationText,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = NowBriefColors.TextPrimary
                )

                if (score > 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = NowBriefColors.EmeraldGreen.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "$score 分 · $ratingText",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NowBriefColors.EmeraldGreen
                        )
                    }
                }
            }

            // 三色睡眠分期比例条
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .weight(deepPct.toFloat().coerceAtLeast(1f))
                                .fillMaxHeight()
                                .background(NowBriefColors.SleepDeepPurple)
                        )
                        Box(
                            modifier = Modifier
                                .weight(lightPct.toFloat().coerceAtLeast(1f))
                                .fillMaxHeight()
                                .background(NowBriefColors.SleepLightBlue)
                        )
                        Box(
                            modifier = Modifier
                                .weight(remPct.toFloat().coerceAtLeast(1f))
                                .fillMaxHeight()
                                .background(NowBriefColors.SleepRemCyan)
                        )
                    }
                }

                // 分期图例
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SleepStageLegend(color = NowBriefColors.SleepDeepPurple, label = "深睡", pct = deepPct)
                    SleepStageLegend(color = NowBriefColors.SleepLightBlue, label = "浅睡", pct = lightPct)
                    SleepStageLegend(color = NowBriefColors.SleepRemCyan, label = "快速眼动", pct = remPct)
                }
            }

            // 底部横排: 静息心率与规律作息评价
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = NowBriefColors.NestedBoxBackground
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (data.restingHeartRate > 0) "❤️ 静息心率 ${data.restingHeartRate} bpm" else "❤️ 静息心率 --",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = NowBriefColors.TextSecondary
                        )
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    color = NowBriefColors.NestedBoxBackground
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (segmentTotal > 0) "✨ 深睡占比 ${deepPct}%" else "✨ 分期数据缺失",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = NowBriefColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepStageLegend(
    color: androidx.compose.ui.graphics.Color,
    label: String,
    pct: Int
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(color, CircleShape)
        )
        Text(
            text = "$label $pct%",
            fontSize = 11.sp,
            color = NowBriefColors.TextSecondary
        )
    }
}
