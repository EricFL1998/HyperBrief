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
import com.xiaomi.nowbrief.data.model.NewsCard
import com.xiaomi.nowbrief.data.model.NewsDigestData
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text

/**
 * 早间要闻：只渲染通知收件箱里真实拿到的标题，不再内置三条假新闻。
 */
@Composable
fun NewsDigestCard(
    data: NewsDigestData = NewsDigestData(),
    card: NewsCard? = null,
    modifier: Modifier = Modifier
) {
    val items = buildList {
        if (card != null) {
            card.data.title.takeIf { it.isNotBlank() }?.let { add(it) }
            addAll(card.data.relatedHeadlines.filter { it.isNotBlank() })
        }
        addAll(data.headlines.filter { it.isNotBlank() })
    }.distinct()

    if (items.isEmpty()) return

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
                    text = "📰 早间要闻精选",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = NowBriefColors.TextPrimary
                )

                val source = card?.data?.source.orEmpty()
                if (source.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = NowBriefColors.NestedBoxBackground
                    ) {
                        Text(
                            text = source,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            fontSize = 12.sp,
                            color = NowBriefColors.TextSecondary
                        )
                    }
                }
            }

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
