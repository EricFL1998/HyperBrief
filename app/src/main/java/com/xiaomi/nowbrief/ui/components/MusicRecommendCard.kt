package com.xiaomi.nowbrief.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaomi.nowbrief.data.model.MusicRecommendData
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefDimensions
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text

/**
 * 官方 1:1 晨间心境音乐卡片 (MusicRecommendCard)
 * - 标题栏: 🎵 晨间心境音乐 · 推荐
 * - 歌曲信息: Morning Sunlight - 轻快木吉他
 * - 氛围胶囊标签: 晨间唤醒 · 元气开启
 * - 黑胶唱片 / 播放动效呼吸指示器
 * - 26dp Miuix Card 封装
 */
@Composable
fun MusicRecommendCard(
    data: MusicRecommendData = MusicRecommendData(
        songTitle = "Morning Sunlight",
        artist = "轻快木吉他",
        tag = "晨间唤醒 · 元气开启"
    ),
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(false) }

    val infiniteTransition = rememberInfiniteTransition(label = "MusicPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "DiscPulse"
    )

    val songTitle = if (data.songTitle.isNotBlank()) data.songTitle else "Morning Sunlight"
    val artist = if (data.artist.isNotBlank()) data.artist else "轻快木吉他"
    val tag = if (data.tag.isNotBlank()) data.tag else "晨间唤醒 · 元气开启"

    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = NowBriefDimensions.CardCornerRadius
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 顶部栏: 🎵 晨间心境音乐
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "🎵 晨间心境音乐",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = NowBriefColors.TextPrimary
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = NowBriefColors.RingSky.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "网易云音乐 联动",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = NowBriefColors.RingSky
                    )
                }
            }

            // 歌曲内容主体
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = NowBriefDimensions.NestedBoxShape,
                color = NowBriefColors.NestedBoxBackground
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 左侧黑胶唱片唱针示意图标 (带播放呼吸动画)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .scale(if (isPlaying) pulseScale else 1.0f)
                            .background(Color(0xFF232528), CircleShape)
                            .clickable { isPlaying = !isPlaying },
                        contentAlignment = Alignment.Center
                    ) {
                        // 内部圆心
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .background(NowBriefColors.RingOrange, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isPlaying) "❚❚" else "▶",
                                fontSize = 9.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // 中间歌曲信息与歌手
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = songTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = NowBriefColors.TextPrimary
                        )

                        Text(
                            text = artist,
                            fontSize = 13.sp,
                            color = NowBriefColors.TextSecondary
                        )

                        // 胶囊标签
                        Surface(
                            shape = NowBriefDimensions.BadgeShape,
                            color = NowBriefColors.RingOrange.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = tag,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = NowBriefColors.RingOrange
                            )
                        }
                    }
                }
            }
        }
    }
}
