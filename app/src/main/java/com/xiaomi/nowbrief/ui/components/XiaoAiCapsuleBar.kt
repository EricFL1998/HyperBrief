package com.xiaomi.nowbrief.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * 官方 1:1 小爱静音胶囊栏 (XiaoAiCapsuleBar)
 * - 顶部标题: 小爱同学 🎙️ · 超级小爱
 * - 右上角静音开关: 🔊 / 🔇 (点击切换 isMuted 状态，暂停声音与波形)
 * - 无 1.25x 语速按钮
 * - 声波可视化 Canvas: 14 根动态垂直音波条 (未静音时起伏跳动，静音时扁平静态)
 * - 简报摘要语段
 * - 26dp Miuix Card 封装
 */
@Composable
fun XiaoAiCapsuleBar(
    speechText: String = "早上好，昨夜睡眠 89 分，今天北京多云 18℃，为您准备了晨间简报。",
    isMuted: Boolean = false,
    onMuteToggle: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var muted by remember(isMuted) { mutableStateOf(isMuted) }

    val transition = rememberInfiniteTransition(label = "SoundwaveTransition")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "WavePhase"
    )

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 顶部栏: 小爱同学 🎙️ 与 右上角静音/取消静音按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "小爱同学 🎙️",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = NowBriefColors.TextPrimary
                    )

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = NowBriefColors.EmeraldGreen.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = if (muted) "已静音" else "播报中",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (muted) NowBriefColors.TextSecondary else NowBriefColors.EmeraldGreen
                        )
                    }
                }

                // 右上角静音切换按钮 (🔊 / 🔇)
                Surface(
                    modifier = Modifier
                        .clickable {
                            val newMuted = !muted
                            muted = newMuted
                            onMuteToggle?.invoke(newMuted)
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = if (muted) NowBriefColors.NestedBoxBackground else NowBriefColors.EmeraldGreen.copy(alpha = 0.15f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (muted) "🔇" else "🔊",
                            fontSize = 14.sp
                        )
                        Text(
                            text = if (muted) "静音" else "开声",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (muted) NowBriefColors.TextSecondary else NowBriefColors.EmeraldGreen
                        )
                    }
                }
            }

            // 语音摘要文本与动态声波区域
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = NowBriefDimensions.NestedBoxShape,
                color = NowBriefColors.NestedBoxBackground
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = speechText,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = NowBriefColors.TextPrimary
                    )

                    // 14 根动态声波柱 (Canvas 绘制)
                    SoundwaveVisualizer(
                        isMuted = muted,
                        phase = phase,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundwaveVisualizer(
    isMuted: Boolean,
    phase: Float,
    modifier: Modifier = Modifier
) {
    val barColor = if (isMuted) {
        NowBriefColors.TextTertiary.copy(alpha = 0.25f)
    } else {
        NowBriefColors.EmeraldGreen
    }

    Canvas(modifier = modifier) {
        val barCount = 14
        val totalWidth = size.width
        val canvasHeight = size.height
        val minHeight = 4.dp.toPx()
        val maxHeight = canvasHeight * 0.9f

        val barWidth = 3.5.dp.toPx()
        val spacing = (totalWidth - (barCount * barWidth)) / (barCount - 1).coerceAtLeast(1)

        for (i in 0 until barCount) {
            val x = i * (barWidth + spacing)

            val currentBarHeight = if (isMuted) {
                minHeight
            } else {
                // 动态谐波波形计算
                val harmonic1 = sin(phase + i * 0.45f)
                val harmonic2 = sin(phase * 1.5f + i * 0.9f)
                val normalized = abs(0.6f * harmonic1 + 0.4f * harmonic2).coerceIn(0f, 1f)
                minHeight + normalized * (maxHeight - minHeight)
            }

            val y = (canvasHeight - currentBarHeight) / 2f

            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, currentBarHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
