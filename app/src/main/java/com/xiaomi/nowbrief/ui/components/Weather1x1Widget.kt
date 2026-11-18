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
import com.xiaomi.nowbrief.data.model.WeatherData
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text

/**
 * 官方 1:1 天气小组件 (Weather 1x1 / Compact Widget)
 * - 顶部位置标签: 海淀区 📍 与 空气质量 28 · 优
 * - 极细大字温度: 18°
 * - 中间空白区横排居中: 体感 17° · 东北风
 * - 右侧天气现象: 晴转多云 ⛅ 与 最高/最低温 12° / 20°
 * - 卡片垂直高度压缩 30%，紧凑轻薄
 */
@Composable
fun Weather1x1Widget(
    data: WeatherData = WeatherData(
        temp = 18,
        condition = "晴转多云 ⛅",
        feelTemp = 17,
        wind = "东北风 2级",
        tempMin = 12,
        tempMax = 20
    ),
    modifier: Modifier = Modifier
) {
    val hasExplicitData = data.condition.isNotBlank() || data.wind.isNotBlank() || data.tempMin != 0 || data.tempMax != 0
    val displayTemp = if (hasExplicitData) data.temp else 18
    val displayFeel = if (hasExplicitData) data.feelTemp else 17
    val displayWind = if (data.wind.isNotBlank()) data.wind else "东北风 2级"
    val displayCondition = if (data.condition.isNotBlank()) data.condition else "晴转多云 ⛅"
    val displayMin = if (hasExplicitData) data.tempMin else 12
    val displayMax = if (hasExplicitData) data.tempMax else 20

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        // 高度压缩 30% (内边距从常规 16dp 压缩为水平 14dp、垂直 10dp)
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // 顶部栏: 定位标签 + AQI 胶囊
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${data.city.ifBlank { "海淀区" }} 📍",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = NowBriefColors.TextPrimary
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = NowBriefColors.EmeraldGreen.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "空气 ${if (data.aqi > 0) data.aqi else 28} · ${data.aqiText.ifBlank { "优" }}",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NowBriefColors.EmeraldGreen
                    )
                }
            }

            // 中间横排三列布局: 大字极细温度 + 中间居中空白区「体感·风向」 + 右侧天气与极值
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左侧: 极细大字温度
                Text(
                    text = "${displayTemp}°",
                    fontSize = 42.sp,
                    fontWeight = FontWeight.Light,
                    color = NowBriefColors.TextPrimary
                )

                // 中间空白区域: 水平横向放置体感与风向
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = NowBriefColors.NestedBoxBackground
                    ) {
                        Text(
                            text = "体感 ${displayFeel}° · $displayWind",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = NowBriefColors.TextSecondary
                        )
                    }
                }

                // 右侧: 天气现象标签与温差范围
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = displayCondition,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NowBriefColors.TextPrimary
                    )
                    Text(
                        text = "${displayMin}° / ${displayMax}°",
                        fontSize = 12.sp,
                        color = NowBriefColors.TextSecondary
                    )
                }
            }
        }
    }
}
