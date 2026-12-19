package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.NewsArticle
import io.github.ericfl1998.hyperbrief.data.model.NewsCard
import io.github.ericfl1998.hyperbrief.data.model.NewsDigestData
import io.github.ericfl1998.hyperbrief.data.source.AlarmRefreshTrigger
import io.github.ericfl1998.hyperbrief.data.source.RecommendationFeedbackStore
import io.github.ericfl1998.hyperbrief.data.source.RecommendationSignal
import io.github.ericfl1998.hyperbrief.data.source.RecommendationSubject
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop

/**
 * 早间要闻卡片：参照三星 Now brief 的新闻列表结构，只渲染真实通知内容。
 */
@Composable
fun NewsDigestCard(
    data: NewsDigestData = NewsDigestData(),
    card: NewsCard? = null,
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val feedbackStore = remember(context) { RecommendationFeedbackStore(context) }
    val items = (card?.data?.items.orEmpty() + data.headlines.map { NewsArticle(it, "") })
        .filter { it.title.isNotBlank() }.distinctBy { it.title }.take(6)

    if (items.isEmpty()) return

    HyperBriefGlassCard(
        backdrop = backdrop,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "今日要闻",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )

            val sourceCount = items.map { it.source }.filter { it.isNotBlank() }.distinct().size
            val source = if (sourceCount > 1) "$sourceCount 家媒体" else items.firstOrNull()?.source.orEmpty()
            if (source.isNotBlank()) {
                GlassPill(
                    backdrop = backdrop,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = source,
                        fontSize = 11.sp,
                        color = HyperBriefColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        items.forEachIndexed { index, news ->
            val badgeColor = when (index) {
                0 -> HyperBriefColors.RingOrange
                1, 3 -> HyperBriefColors.RingSky
                else -> HyperBriefColors.EmeraldGreen
            }
            val url = news.url.takeIf { it.startsWith("https://") }
            Row(
                modifier = Modifier.fillMaxWidth().then(if (url != null) Modifier.clickable {
                    if (runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.isSuccess) {
                        feedbackStore.recordUsage(RecommendationSubject.news(news), RecommendationSignal.READ)
                        AlarmRefreshTrigger.request(context, notify = false)
                    }
                } else Modifier).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(if (index == 0) 20.dp else 16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(badgeColor),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = news.title,
                        fontSize = if (index == 0) 15.sp else 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Normal,
                        color = HyperBriefColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (news.source.isNotBlank()) Text(news.source, fontSize = 11.sp, lineHeight = 13.sp, color = HyperBriefColors.TextSecondary)
                }
                RecommendationFeedbackButtons(RecommendationSubject.news(news), backdrop)
            }
            if (index < items.lastIndex) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(HyperBriefColors.TextTertiary.copy(alpha = 0.15f)),
                )
            }
        }
    }
}
