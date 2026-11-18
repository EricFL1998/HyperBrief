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

/**
 * 官方 1:1 米家快捷建议卡片 (MijiaCompactCard)
 * - 标题栏: 🏠 米家智能 · 设备建议
 * - 副标题: ✨ 根据您的设备使用习惯，助手建议您：
 * - 单行设备操作: 💻 电脑 ✔ 关闭客厅的电脑
 * - 操作按钮:
 *   - [ 忽略 ] (调用 onDismiss)
 *   - [ 执行一次 ] (NowBriefColors.EmeraldGreen 翡翠绿高亮，调用 onExecute，显示执行反馈)
 */
@Composable
fun MijiaCompactCard(
    data: MijiaActionData = MijiaActionData(
        deviceName = "客厅电脑",
        actionName = "关闭客厅电脑",
        suggestionText = "关闭客厅电脑"
    ),
    onExecute: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var executed by remember { mutableStateOf(false) }
    var dismissed by remember { mutableStateOf(false) }

    if (dismissed) return

    val deviceName = if (data.deviceName.isNotBlank()) data.deviceName else "客厅电脑"
    val actionText = if (data.suggestionText.isNotBlank()) {
        data.suggestionText
    } else if (data.actionName.isNotBlank()) {
        data.actionName
    } else {
        "关闭${deviceName}"
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 顶部栏: 🏠 米家智能 · 习惯建议
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "🏠 米家建议",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = NowBriefColors.TextPrimary
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = NowBriefColors.NestedBoxBackground
                ) {
                    Text(
                        text = "智能联动",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 12.sp,
                        color = NowBriefColors.TextSecondary
                    )
                }
            }

            // 副标题与设备建议描述
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "✨ 根据您的设备使用习惯，助手建议您：",
                    fontSize = 13.sp,
                    color = NowBriefColors.TextSecondary
                )
            }

            // 单行精炼展示设备与操作内容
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
                                text = "💻 电脑 ✔",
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

            // 底部操作按钮栏: [ 忽略 ] 与 [ 执行一次 ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 忽略按钮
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

                // 执行一次按钮 (翡翠绿高亮)
                Surface(
                    modifier = Modifier
                        .clickable(enabled = !executed) {
                            executed = true
                            onExecute?.invoke()
                        },
                    shape = RoundedCornerShape(10.dp),
                    color = if (executed) NowBriefColors.EmeraldGreen.copy(alpha = 0.2f) else NowBriefColors.EmeraldGreen
                ) {
                    Text(
                        text = if (executed) "已执行 ✔" else "执行一次",
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (executed) NowBriefColors.EmeraldGreen else Color.White
                    )
                }
            }
        }
    }
}
