package io.github.ericfl1998.hyperbrief.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import io.github.ericfl1998.hyperbrief.data.model.MusicSource
import io.github.ericfl1998.hyperbrief.data.source.AlarmRefreshTrigger
import io.github.ericfl1998.hyperbrief.data.source.MusicSessionSource
import io.github.ericfl1998.hyperbrief.data.source.RecommendationFeedbackStore
import io.github.ericfl1998.hyperbrief.data.source.RecommendationSignal
import io.github.ericfl1998.hyperbrief.data.source.RecommendationSubject
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Music2
import top.yukonga.miuix.kmp.symbol.toImageVector
import java.net.URL

@Composable
fun MusicRecommendCard(
    data: MusicRecommendData = MusicRecommendData(),
    backdrop: Backdrop? = null,
    modifier: Modifier = Modifier,
    recommendations: List<MusicRecommendData> = emptyList(),
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val feedbackStore = remember(context) { RecommendationFeedbackStore(context) }
    val activate: (MusicRecommendData) -> Unit = { song ->
        if (!MusicSessionSource(context).activate(song)) {
            Toast.makeText(context, "无法播放，请打开${song.provider.displayName}刷新推荐", Toast.LENGTH_SHORT).show()
        } else if (song.source != MusicSource.ENTRY && song.songTitle.isNotBlank()) {
            feedbackStore.recordUsage(RecommendationSubject.music(song), RecommendationSignal.PLAY)
            AlarmRefreshTrigger.request(context, notify = false)
        }
    }
    val songs = listOf(data) + recommendations
    HyperBriefGlassCard(backdrop = backdrop, modifier = modifier, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), onClick = onClick) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(data.provider.displayName, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = HyperBriefColors.TextPrimary)
            Icon(imageVector = MiuixIcons.Symbol.Music2.toImageVector(), contentDescription = null,
                modifier = Modifier.size(20.dp), tint = HyperBriefColors.TextPrimary)
        }
        songs.forEachIndexed { index, song ->
            key(RecommendationSubject.music(song).key) {
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(HyperBriefColors.TextTertiary.copy(alpha = 0.15f)))
                MusicRecommendationItem(song, backdrop, activate)
            }
        }
    }
}

@Composable
private fun MusicRecommendationItem(song: MusicRecommendData, backdrop: Backdrop?, activate: (MusicRecommendData) -> Unit) {
    val context = LocalContext.current
    val artwork by produceState<ImageBitmap?>(null, song.coverUrl) {
        value = null
        if (song.coverUrl.isNotBlank()) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = when {
                        song.coverUrl.startsWith("https://") -> URL(song.coverUrl).openConnection().apply {
                            connectTimeout = 4000
                            readTimeout = 4000
                        }.getInputStream()
                        song.coverUrl.startsWith("content://") -> context.contentResolver.openInputStream(Uri.parse(song.coverUrl))
                        else -> null
                    }
                    stream?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
                }.getOrNull()
            }
        }
    }
    val isEntry = song.source == MusicSource.ENTRY
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(68.dp).clip(RoundedCornerShape(11.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF252934), Color(0xFF4F475D)))),
            contentAlignment = Alignment.Center) {
            val image = artwork
            if (image != null) Image(image, contentDescription = "${song.songTitle} 封面", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Icon(imageVector = MiuixIcons.Symbol.Music2.toImageVector(), contentDescription = null,
                modifier = Modifier.size(32.dp), tint = Color.White.copy(alpha = 0.85f))
        }
        Column(modifier = Modifier.weight(1f).heightIn(min = 68.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(if (isEntry) "发现音乐" else song.displayTitle, fontSize = 14.sp, lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold, color = HyperBriefColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (isEntry) "打开应用获取推荐" else listOf(song.artist, song.tag).filter(String::isNotBlank).joinToString(" · "),
                fontSize = 11.sp, lineHeight = 14.sp, color = HyperBriefColors.TextSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassPill(backdrop = backdrop, modifier = Modifier.weight(1f).height(28.dp), contentPadding = PaddingValues(0.dp),
                    cornerRadius = 14.dp, onClick = { activate(song) }) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(when (song.source) {
                            MusicSource.RECOMMENDATION -> "播放"
                            MusicSource.MEDIA_SESSION -> "继续收听"
                            MusicSource.ENTRY -> "打开${song.provider.displayName}"
                        }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = HyperBriefColors.TextPrimary, maxLines = 1)
                    }
                }
                if (!isEntry && song.songTitle.isNotBlank()) RecommendationFeedbackButtons(RecommendationSubject.music(song), backdrop)
            }
        }
    }
}
