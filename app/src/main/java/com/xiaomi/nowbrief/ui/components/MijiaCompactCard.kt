package com.xiaomi.nowbrief.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaomi.nowbrief.data.model.MijiaActionData
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text

private enum class ExecuteState { IDLE, RUNNING, SUCCESS, FAILED }

/**
 * 小爱 / 米家习惯建议卡片 —— 1:1 照抄官方 HyperOS 实测样式：
 * 1. 顶栏：小爱彩色光球图标 +「根据您的设备使用习惯，助手建议您」
 * 2. 卡片主标题：意图大字（如「关闭客厅的电脑」）
 * 3. 内部设备胶囊：左侧硬件图标 + 设备名，右侧官方绿色对勾「✓」
 * 4. 底部通栏双按钮：等宽平分，左侧浅灰圆角「忽略」，右侧翡翠绿圆角「执行一次」
 * 5. 卡片底部附带反馈点赞/点踩图表
 */
@Composable
fun MijiaCompactCard(
    data: MijiaActionData = MijiaActionData(),
    onExecute: (() -> Boolean)? = null,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var state by remember(data) { mutableStateOf(ExecuteState.IDLE) }
    var dismissed by remember(data) { mutableStateOf(false) }

    if (dismissed) return

    val actionText = data.actionName.ifBlank { data.suggestionText }
    if (actionText.isBlank()) return
    val deviceName = data.deviceName.ifBlank { "设备" }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 官方顶栏：小爱彩色光球 + 提示文案
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            XiaoAiSphereIcon(modifier = Modifier.size(18.dp))
            Text(
                text = "根据您的设备使用习惯，助手建议您",
                fontSize = 13.sp,
                color = NowBriefColors.TextSecondary
            )
        }

        // 主卡片容器
        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = NowBriefDimensions.CardCornerRadius
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 官方主标题：意图行为大字
                Text(
                    text = actionText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = NowBriefColors.TextPrimary
                )

                // 官方内层设备胶囊：硬件图标 + 设备名 + 右侧绿色对勾
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = NowBriefColors.NestedBoxBackground
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "💻",
                                fontSize = 18.sp
                            )
                            Text(
                                text = deviceName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NowBriefColors.TextPrimary
                            )
                        }

                        Text(
                            text = "✓",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = NowBriefColors.EmeraldGreen
                        )
                    }
                }

                // 官方底部操作栏：双等宽通栏按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 左按钮：忽略
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                dismissed = true
                                onDismiss?.invoke()
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = NowBriefColors.NestedBoxBackground
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "忽略",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = NowBriefColors.TextPrimary
                            )
                        }
                    }

                    // 右按钮：执行一次
                    val canExecute = data.isExecutable && state != ExecuteState.SUCCESS && state != ExecuteState.RUNNING
                    val buttonColor = when (state) {
                        ExecuteState.SUCCESS -> NowBriefColors.EmeraldGreen.copy(alpha = 0.25f)
                        ExecuteState.FAILED -> NowBriefColors.RingOrange.copy(alpha = 0.2f)
                        else -> if (data.isExecutable) NowBriefColors.EmeraldGreen else NowBriefColors.NestedBoxBackground
                    }
                    val textColor = when (state) {
                        ExecuteState.SUCCESS -> NowBriefColors.EmeraldGreen
                        ExecuteState.FAILED -> NowBriefColors.RingOrange
                        else -> if (data.isExecutable) Color.White else NowBriefColors.TextSecondary
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = canExecute) {
                                state = ExecuteState.RUNNING
                                val success = onExecute?.invoke() == true
                                state = if (success) ExecuteState.SUCCESS else ExecuteState.FAILED
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = buttonColor
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = when {
                                    !data.isExecutable -> "暂不可执行"
                                    state == ExecuteState.RUNNING -> "执行中…"
                                    state == ExecuteState.SUCCESS -> "已执行 ✔"
                                    state == ExecuteState.FAILED -> "执行失败 · 重试"
                                    else -> "执行一次"
                                },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = textColor
                            )
                        }
                    }
                }

                // 官方卡片底部反馈微小图标（点赞 / 点踩）
                Row(
                    modifier = Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "👍",
                        fontSize = 13.sp,
                        color = NowBriefColors.TextTertiary
                    )
                    Text(
                        text = "👎",
                        fontSize = 13.sp,
                        color = NowBriefColors.TextTertiary
                    )
                }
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
                    Color(0xFF1E284A)
                ),
                center = center,
                radius = radius
            ),
            radius = radius
        )
        drawArc(
            brush = Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.8f), Color.Transparent)
            ),
            startAngle = -135f,
            sweepAngle = 120f,
            useCenter = false,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
