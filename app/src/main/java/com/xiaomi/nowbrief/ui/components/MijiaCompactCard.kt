package com.xiaomi.nowbrief.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
 * 米家快捷建议卡片。
 * `onExecute` 返回执行结果：只有设备真正返回 true 才显示「已执行」，
 * 未绑定米家服务或设备不可执行时显示「执行失败 / 暂不可执行」，不再假成功。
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
                Text(
                    text = "🏠 米家建议",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = NowBriefColors.TextPrimary
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = NowBriefColors.NestedBoxBackground
                ) {
                    Text(
                        text = if (data.isExecutable) "智能联动" else "仅提示",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 12.sp,
                        color = NowBriefColors.TextSecondary
                    )
                }
            }

            Text(
                text = "✨ 根据您的设备使用习惯，助手建议您：",
                fontSize = 13.sp,
                color = NowBriefColors.TextSecondary
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = NowBriefDimensions.NestedBoxShape,
                color = NowBriefColors.NestedBoxBackground
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = NowBriefColors.EmeraldGreen.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "💻 $deviceName",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NowBriefColors.EmeraldGreen
                            )
                        }

                        Text(
                            text = actionText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = NowBriefColors.TextPrimary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .clickable {
                            dismissed = true
                            onDismiss?.invoke()
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = NowBriefColors.NestedBoxBackground
                ) {
                    Text(
                        text = "忽略",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = NowBriefColors.TextSecondary
                    )
                }

                val canExecute = data.isExecutable && state != ExecuteState.SUCCESS && state != ExecuteState.RUNNING
                val buttonColor = when (state) {
                    ExecuteState.SUCCESS -> NowBriefColors.EmeraldGreen.copy(alpha = 0.2f)
                    ExecuteState.FAILED -> NowBriefColors.RingOrange.copy(alpha = 0.18f)
                    else -> if (data.isExecutable) NowBriefColors.EmeraldGreen else NowBriefColors.NestedBoxBackground
                }
                val textColor = when (state) {
                    ExecuteState.SUCCESS -> NowBriefColors.EmeraldGreen
                    ExecuteState.FAILED -> NowBriefColors.RingOrange
                    else -> if (data.isExecutable) Color.White else NowBriefColors.TextSecondary
                }

                Surface(
                    modifier = Modifier.clickable(enabled = canExecute) {
                        state = ExecuteState.RUNNING
                        val success = onExecute?.invoke() == true
                        state = if (success) ExecuteState.SUCCESS else ExecuteState.FAILED
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = buttonColor
                ) {
                    Text(
                        text = when {
                            !data.isExecutable -> "暂不可执行"
                            state == ExecuteState.RUNNING -> "执行中…"
                            state == ExecuteState.SUCCESS -> "已执行 ✔"
                            state == ExecuteState.FAILED -> "执行失败 · 重试"
                            else -> "执行一次"
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = textColor
                    )
                }
            }
        }
    }
}
