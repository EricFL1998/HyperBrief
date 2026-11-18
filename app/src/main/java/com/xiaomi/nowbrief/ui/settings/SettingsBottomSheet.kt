package com.xiaomi.nowbrief.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.extra.SuperBottomSheet

/**
 * 官方 1:1 今日简报偏好设置抽屉 (SettingsBottomSheet)
 * - 闹钟联动触发开关 (Switch)
 * - 分时段推送时间选择 (晨间 07:00 / 下班 17:30 / 睡前 22:00)
 * - 小爱原声音色选择 (甜美女声 / 茉莉 / 青涩少年 / 智雅知性)
 * - 各卡片显示开关 (活力三环、昨夜睡眠、天气、通勤、差旅、米家、音乐、早报)
 * - 基于 Miuix SuperBottomSheet 与柔光玻璃卡片规范
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsBottomSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 闹钟联动状态
    var alarmLinkageEnabled by remember { mutableStateOf(true) }

    // 分时段推送时间选择
    var selectedMorningTime by remember { mutableStateOf("07:00") }
    var selectedEveningTime by remember { mutableStateOf("17:30") }
    var selectedNightTime by remember { mutableStateOf("22:00") }

    // 小爱音色选择
    var selectedVoice by remember { mutableStateOf("茉莉") }
    val voiceOptions = listOf("甜美女声", "茉莉", "青涩少年", "智雅知性")

    // 各卡片开关
    var showRings by remember { mutableStateOf(true) }
    var showSleep by remember { mutableStateOf(true) }
    var showWeather by remember { mutableStateOf(true) }
    var showCommute by remember { mutableStateOf(true) }
    var showTravel by remember { mutableStateOf(true) }
    var showMijia by remember { mutableStateOf(true) }
    var showMusic by remember { mutableStateOf(true) }
    var showNews by remember { mutableStateOf(true) }

    SuperBottomSheet(
        show = visible,
        onDismissRequest = onDismissRequest,
        title = "简报设置",
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 触发与联动设置组
            SectionTitle(title = "触发与联动")
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = NowBriefDimensions.CardCornerRadius
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingSwitchRow(
                        title = "闹钟联动触发",
                        subtitle = "关闭早晨闹钟后，自动在负一屏与前台开启今日晨报",
                        checked = alarmLinkageEnabled,
                        onCheckedChange = { alarmLinkageEnabled = it }
                    )
                }
            }

            // 2. 分时段推送时间
            SectionTitle(title = "分时段推送时间")
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = NowBriefDimensions.CardCornerRadius
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TimeSlotRow(
                        label = "晨间简报",
                        selectedTime = selectedMorningTime,
                        timeOptions = listOf("06:30", "07:00", "07:30"),
                        onSelectTime = { selectedMorningTime = it }
                    )

                    TimeSlotRow(
                        label = "下班路况",
                        selectedTime = selectedEveningTime,
                        timeOptions = listOf("17:00", "17:30", "18:00"),
                        onSelectTime = { selectedEveningTime = it }
                    )

                    TimeSlotRow(
                        label = "睡前小结",
                        selectedTime = selectedNightTime,
                        timeOptions = listOf("21:30", "22:00", "22:30"),
                        onSelectTime = { selectedNightTime = it }
                    )
                }
            }

            // 3. 小爱同学播报音色
            SectionTitle(title = "小爱播报音色")
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = NowBriefDimensions.CardCornerRadius
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "选择您喜欢的超级小爱端侧原声音色",
                        fontSize = 13.sp,
                        color = NowBriefColors.TextSecondary
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        voiceOptions.forEach { voice ->
                            val isSelected = voice == selectedVoice
                            Surface(
                                modifier = Modifier.clickable { selectedVoice = voice },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    NowBriefColors.EmeraldGreen.copy(alpha = 0.15f)
                                } else {
                                    NowBriefColors.NestedBoxBackground
                                }
                            ) {
                                Text(
                                    text = if (isSelected) "✓ $voice" else voice,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) NowBriefColors.EmeraldGreen else NowBriefColors.TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // 4. 卡片显示管理
            SectionTitle(title = "组件显示管理")
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = NowBriefDimensions.CardCornerRadius
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingSwitchRow(
                        title = "活力三环",
                        subtitle = "卡路里、步数与站立跑道式进度条",
                        checked = showRings,
                        onCheckedChange = { showRings = it }
                    )

                    SettingSwitchRow(
                        title = "昨夜睡眠",
                        subtitle = "睡眠评分与深睡/浅睡/快速眼动分期",
                        checked = showSleep,
                        onCheckedChange = { showSleep = it }
                    )

                    SettingSwitchRow(
                        title = "实时天气",
                        subtitle = "温度、体感风向与空气质量",
                        checked = showWeather,
                        onCheckedChange = { showWeather = it }
                    )

                    SettingSwitchRow(
                        title = "通勤路况",
                        subtitle = "高德地图实时路况与出发建议",
                        checked = showCommute,
                        onCheckedChange = { showCommute = it }
                    )

                    SettingSwitchRow(
                        title = "差旅出行",
                        subtitle = "高铁 14B 检票口 / 航班 B26 登机口行程提醒",
                        checked = showTravel,
                        onCheckedChange = { showTravel = it }
                    )

                    SettingSwitchRow(
                        title = "米家建议",
                        subtitle = "离家关机等智能家居快捷建议",
                        checked = showMijia,
                        onCheckedChange = { showMijia = it }
                    )

                    SettingSwitchRow(
                        title = "心境音乐",
                        subtitle = "早间唤醒音乐推荐与黑胶唱片",
                        checked = showMusic,
                        onCheckedChange = { showMusic = it }
                    )

                    SettingSwitchRow(
                        title = "早间要闻",
                        subtitle = "澎湃新闻端侧热点精选",
                        checked = showNews,
                        onCheckedChange = { showNews = it }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        color = NowBriefColors.TextSecondary,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp)
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = NowBriefColors.TextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = NowBriefColors.TextSecondary
            )
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun TimeSlotRow(
    label: String,
    selectedTime: String,
    timeOptions: List<String>,
    onSelectTime: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = NowBriefColors.TextPrimary
        )

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            timeOptions.forEach { time ->
                val isSelected = time == selectedTime
                Surface(
                    modifier = Modifier.clickable { onSelectTime(time) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSelected) {
                        NowBriefColors.EmeraldGreen.copy(alpha = 0.15f)
                    } else {
                        NowBriefColors.NestedBoxBackground
                    }
                ) {
                    Text(
                        text = time,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) NowBriefColors.EmeraldGreen else NowBriefColors.TextSecondary
                    )
                }
            }
        }
    }
}
