package com.xiaomi.nowbrief.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
 * 小爱播报胶囊：
 * - 右上角静音键（🔊/🔇），静音后声波立刻停止且不再产生新的动画帧
 * - 无 1.25x 倍速按钮
 * - 点击播报文案开始/停止播报
 */
@Composable
fun XiaoAiCapsuleBar(
    speechText: String = "",
    isMuted: Boolean = false,
    isSpeaking: Boolean = false,
    onMuteToggle: ((Boolean) -> Unit)? = null,
    onPlayToggle: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var muted by remember(isMuted) { mutableStateOf(isMuted) }
    var phase by remember { mutableFloatStateOf(0f) }

    // 只在「未静音且正在播报」时推进动画；静音/停止时协程直接结束，不再产生帧请求
    LaunchedEffect(muted, isSpeaking) {
        if (muted || !isSpeaking) {
            phase = 0f
            return@LaunchedEffect
        }
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos == 0L) lastNanos = now
                val deltaSeconds = (now - lastNanos) / 1_000_000_000f
                lastNanos = now
                phase = (phase + deltaSeconds * 2f * PI.toFloat() / 1.4f) % (2f * PI.toFloat())
            }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                            text = when {
                                muted -> "已静音"
                                isSpeaking -> "播报中"
                                else -> "待播报"
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (muted) NowBriefColors.TextSecondary else NowBriefColors.EmeraldGreen
                        )
                    }
                }

                Surface(
                    modifier = Modifier.clickable {
                        val newMuted = !muted
                        muted = newMuted
                        if (newMuted) phase = 0f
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

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = onPlayToggle != null && !muted) { onPlayToggle?.invoke() },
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
                        text = speechText.ifBlank { "暂无简报内容" },
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = NowBriefColors.TextPrimary
                    )

                    SoundwaveVisualizer(
                        isMuted = muted || !isSpeaking,
                        phase = phase,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                    )

                    Text(
                        text = when {
                            muted -> "已静音，点击右上角开启播报"
                            isSpeaking -> "❚❚ 点击停止播报"
                            else -> "▶ 点击开始播报"
                        },
                        fontSize = 11.sp,
                        color = NowBriefColors.TextSecondary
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
