package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.MijiaActionData
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop

private enum class ExecuteState { IDLE, RUNNING, SUCCESS, FAILED }

/**
 * 小爱 / 米家建议卡片：沿用三星 Now brief 的 22dp 卡片与内嵌信息胶囊，
 * 主按钮和次按钮改为 Miuix 玻璃胶囊控件。
 */
@Composable
fun MijiaCompactCard(
    data: MijiaActionData = MijiaActionData(),
    backdrop: Backdrop? = null,
    onExecute: (suspend () -> Boolean)? = null,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    var state by remember(data) { mutableStateOf(ExecuteState.IDLE) }
    var dismissed by remember(data) { mutableStateOf(false) }

    if (dismissed) return

    val actionText = data.actionName.ifBlank { data.suggestionText }
    if (actionText.isBlank()) return
    val deviceName = data.deviceName.ifBlank { "设备" }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SparkleGlyph(modifier = Modifier.size(18.dp))
            Text(
                text = "根据您的设备使用习惯，助手建议您",
                fontSize = 13.sp,
                color = HyperBriefColors.TextSecondary,
            )
        }

        HyperBriefGlassCard(
            backdrop = backdrop,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            onClick = onClick,
        ) {
            Text(
                text = actionText,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                color = HyperBriefColors.TextPrimary,
            )

            GlassPill(
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        XiaoAiSphereIcon(modifier = Modifier.size(18.dp))
                        Text(
                            text = deviceName,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HyperBriefColors.TextPrimary,
                        )
                    }
                    Text(
                        text = "✓",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = HyperBriefColors.EmeraldGreen,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassPill(
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    onClick = {
                        dismissed = true
                        onDismiss?.invoke()
                    },
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "忽略",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = HyperBriefColors.TextPrimary,
                        )
                    }
                }

                val canExecute = data.isExecutable && state != ExecuteState.SUCCESS && state != ExecuteState.RUNNING
                val buttonTextColor = when (state) {
                    ExecuteState.SUCCESS -> HyperBriefColors.EmeraldGreen
                    ExecuteState.FAILED -> HyperBriefColors.RingOrange
                    else -> if (data.isExecutable) HyperBriefColors.TextPrimary else HyperBriefColors.TextSecondary
                }
                val buttonTint = when (state) {
                    ExecuteState.SUCCESS -> HyperBriefColors.EmeraldGreen.copy(alpha = 0.20f)
                    ExecuteState.FAILED -> HyperBriefColors.RingOrange.copy(alpha = 0.18f)
                    else -> if (data.isExecutable) HyperBriefColors.EmeraldGreen.copy(alpha = 0.16f) else null
                }

                GlassPill(
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    enabled = canExecute,
                    tint = buttonTint,
                    onClick = {
                        state = ExecuteState.RUNNING
                        scope.launch {
                            val success = onExecute?.invoke() == true
                            state = if (success) ExecuteState.SUCCESS else ExecuteState.FAILED
                        }
                    },
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = when {
                                !data.isExecutable -> "暂不可执行"
                                state == ExecuteState.RUNNING -> "执行中…"
                                state == ExecuteState.SUCCESS -> "已执行 ✓"
                                state == ExecuteState.FAILED -> "执行失败 · 重试"
                                else -> "执行一次"
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = buttonTextColor,
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "有帮助",
                    fontSize = 12.sp,
                    color = HyperBriefColors.TextTertiary,
                )
                Text(
                    text = "没帮助",
                    fontSize = 12.sp,
                    color = HyperBriefColors.TextTertiary,
                )
            }
        }
    }
}

/**
 * 官方小爱彩色光球图标
 */
@Composable
fun XiaoAiSphereIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension / 2f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF80E5FF),
                    Color(0xFF3880FF),
                    Color(0xFF1E284A),
                ),
                center = center,
                radius = radius,
            ),
            radius = radius,
        )
        drawArc(
            brush = Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.8f), Color.Transparent)
            ),
            startAngle = -135f,
            sweepAngle = 120f,
            useCenter = false,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
