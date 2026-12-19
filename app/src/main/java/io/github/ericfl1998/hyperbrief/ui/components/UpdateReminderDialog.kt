package io.github.ericfl1998.hyperbrief.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.source.UpdateInfo
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.window.WindowDialog

@androidx.compose.runtime.Composable
fun UpdateReminderDialog(
    info: UpdateInfo?,
    currentVersion: String,
    show: Boolean,
    onDismiss: () -> Unit,
    onOpenUpdate: () -> Unit,
) {
    if (info == null) return
    WindowDialog(
        show = show,
        title = "发现新版本 ${info.versionName}",
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = "当前版本 $currentVersion，新版本已发布。",
                fontSize = 14.sp,
                color = HyperBriefColors.TextPrimary,
            )
            if (info.notes.isNotBlank()) {
                Text(
                    text = info.notes,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = HyperBriefColors.TextSecondary,
                    maxLines = 8,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GlassPill(
                    backdrop = null,
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("稍后", color = HyperBriefColors.TextPrimary)
                    }
                }
                GlassPill(
                    backdrop = null,
                    onClick = {
                        onDismiss()
                        onOpenUpdate()
                    },
                    modifier = Modifier.weight(1f),
                    tint = HyperBriefColors.EmeraldGreen.copy(alpha = 0.16f),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("立即更新", color = HyperBriefColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
