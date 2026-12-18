package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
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
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefDimensions
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Pause
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.VolumeOff
import top.yukonga.miuix.kmp.icon.symbol.VolumeUp
import top.yukonga.miuix.kmp.symbol.toImageVector
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * 小爱播报卡片：按三星 Now brief 的音频卡结构组织，
 * 标题行 + 播报控制胶囊，内部按钮使用 Miuix 玻璃圆形按钮。
 */
@Composable
fun XiaoAiCapsuleBar(
    speechText: String = "",
    assistantName: String = "小爱播报",
    isMuted: Boolean = false,
    isSpeaking: Boolean = false,
    backdrop: Backdrop? = null,
    onMuteToggle: ((Boolean) -> Unit)? = null,
    onPlayToggle: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var muted by remember(isMuted) { mutableStateOf(isMuted) }
    var phase by remember { mutableFloatStateOf(0f) }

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

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SparkleGlyph(modifier = Modifier.size(20.dp))
                Text(
                    text = assistantName,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp,
                    color = HyperBriefColors.TextPrimary,
                )
                Text(
                    text = when {
                        muted -> "已静音"
                        isSpeaking -> "播报中"
                        else -> "待播报"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (muted) HyperBriefColors.TextSecondary else HyperBriefColors.TextPrimary,
                )
            }

            GlassIconButton(
                onClick = {
                    val newMuted = !muted
                    muted = newMuted
                    if (newMuted) phase = 0f
                    onMuteToggle?.invoke(newMuted)
                },
                backdrop = backdrop,
                size = 36.dp,
                shadow = null,
            ) {
                Icon(
                    imageVector = if (muted) {
                        MiuixIcons.Symbol.VolumeOff.toImageVector()
                    } else {
                        MiuixIcons.Symbol.VolumeUp.toImageVector()
                    },
                    contentDescription = if (muted) "开启声音" else "静音",
                    modifier = Modifier.size(18.dp),
                    tint = if (muted) HyperBriefColors.TextSecondary else HyperBriefColors.TextPrimary,
                )
            }
        }

        Text(
            text = speechText.ifBlank { "暂无简报内容" },
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = HyperBriefColors.TextPrimary,
        )

        GlassPill(
            backdrop = backdrop,
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (onPlayToggle != null && !muted) {
                        Modifier.clickable { onPlayToggle.invoke() }
                    } else {
                        Modifier
                    }
                ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            cornerRadius = 18.dp,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassIconButton(
                    onClick = {
                        if (!muted) onPlayToggle?.invoke()
                    },
                    backdrop = backdrop,
                    size = 36.dp,
                    shadow = null,
                ) {
                    Icon(
                        imageVector = if (isSpeaking) {
                            MiuixIcons.Symbol.Pause.toImageVector()
                        } else {
                            MiuixIcons.Symbol.Play.toImageVector()
                        },
                        contentDescription = if (isSpeaking) "停止播报" else "开始播报",
                        modifier = Modifier.size(18.dp),
                        tint = if (muted) HyperBriefColors.TextTertiary else HyperBriefColors.TextPrimary,
                    )
                }

                SoundwaveVisualizer(
                    isMuted = muted || !isSpeaking,
                    phase = phase,
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp),
                )

                Text(
                    text = when {
                        muted -> "已静音"
                        isSpeaking -> "停止"
                        else -> "播报"
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = HyperBriefColors.TextSecondary,
                )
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
        HyperBriefColors.TextTertiary.copy(alpha = 0.35f)
    } else {
        HyperBriefColors.TextPrimary
    }

    Canvas(modifier = modifier) {
        val barCount = 18
        val totalWidth = size.width
        val canvasHeight = size.height
        val minHeight = 4.dp.toPx()
        val maxHeight = canvasHeight * 0.9f

        val barWidth = 3.dp.toPx()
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
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
