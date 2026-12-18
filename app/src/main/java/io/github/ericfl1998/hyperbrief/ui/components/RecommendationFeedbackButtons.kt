package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.ericfl1998.hyperbrief.data.source.AlarmRefreshTrigger
import io.github.ericfl1998.hyperbrief.data.source.RecommendationFeedbackStore
import io.github.ericfl1998.hyperbrief.data.source.RecommendationSubject
import io.github.ericfl1998.hyperbrief.data.source.RecommendationVote
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.DislikeSelected
import top.yukonga.miuix.kmp.icon.symbol.LikeSelected
import top.yukonga.miuix.kmp.symbol.toImageVector

@Composable
internal fun RecommendationFeedbackButtons(subject: RecommendationSubject, backdrop: Backdrop?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember(context) { RecommendationFeedbackStore(context) }
    var vote by remember(subject.key) { mutableStateOf(store.vote(subject)) }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        RecommendationVote.entries.forEach { option ->
            val isLike = option == RecommendationVote.LIKE
            val isSelected = vote == option
            val accent = if (isLike) HyperBriefColors.EmeraldGreen else HyperBriefColors.RingOrange
            GlassPill(
                backdrop = backdrop,
                modifier = Modifier.size(27.dp).semantics {
                    role = Role.Button
                    selected = isSelected
                    contentDescription = "${if (isLike) "点赞" else "点踩"} ${subject.title}"
                },
                cornerRadius = 14.dp,
                contentPadding = PaddingValues(0.dp),
                tint = if (isSelected) accent.copy(alpha = 0.20f) else null,
                onClick = {
                    vote = store.toggle(subject, option)
                    AlarmRefreshTrigger.request(context, notify = false)
                }
            ) {
                Box(Modifier.align(Alignment.Center)) {
                    Icon(
                        imageVector = if (isLike) MiuixIcons.Symbol.LikeSelected.toImageVector() else MiuixIcons.Symbol.DislikeSelected.toImageVector(),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = if (isSelected) accent else HyperBriefColors.TextSecondary
                    )
                }
            }
        }
    }
}
