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
import com.xiaomi.nowbrief.data.model.NewsDigestData
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text

/**
 * 官方 1:1 早间要闻精选卡片 (NewsDigestCard)
 * - 标题栏: 📰 早间要闻精选 · 澎湃新闻
 * - 呈现 3 条精选新闻，序列号标签与文字排版
 * - 26dp Miuix Card 封装
 */
@Composable
fun NewsDigestCard(
    data: NewsDigestData = NewsDigestData(),
    card: com.xiaomi.nowbrief.data.model.NewsCard? = null,
    modifier: Modifier = Modifier
) {
    val items = when {
        card != null && card.data.title.isNotBlank() -> listOf(
            card.data.title,
            "京沪高铁复兴号列车全面升级 5G 智能车厢",
            "早间健康贴士：晨起适量饮水唤醒新陈代谢"
        )
        data.headlines.isNotEmpty() -> data.headlines
        else -> listOf(
            "澎湃 AI 认知引擎完成新一代端侧优化",
            "京沪高铁复兴号列车全面升级 5G 智能车厢",
            "早间健康贴士：晨起适量饮水唤醒新陈代谢"
        )
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 顶部栏: 📰 早间要闻精选
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "📰 早间要闻精选",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = NowBriefColors.TextPrimary
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = NowBriefColors.NestedBoxBackground
                ) {
                    Text(
                        text = "今日热点",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 12.sp,
                        color = NowBriefColors.TextSecondary
                    )
                }
            }

            // 新闻列表项
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items.take(3).forEachIndexed { index, news ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = NowBriefDimensions.NestedBoxShape,
                        color = NowBriefColors.NestedBoxBackground
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // 序号胶囊
                            val badgeColor = when (index) {
                                0 -> NowBriefColors.RingOrange
                                1 -> NowBriefColors.RingSky
                                else -> NowBriefColors.EmeraldGreen
                            }

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = badgeColor.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor
                                )
                            }

                            // 标题文本
                            Text(
                                text = news,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Normal,
                                color = NowBriefColors.TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
