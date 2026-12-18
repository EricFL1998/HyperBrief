package io.github.ericfl1998.hyperbrief.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.data.source.BriefingPreferences
import io.github.ericfl1998.hyperbrief.ui.components.GlassPill
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.window.WindowDialog
import java.time.LocalTime

@Composable
internal fun ReminderSettings(times: List<String>, backdrop: Backdrop?, onTimesChange: (List<String>) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    var editingTime by remember { mutableStateOf<String?>(null) }
    var hour by remember { mutableStateOf(7) }
    var minute by remember { mutableStateOf(0) }

    fun openPicker(time: String?) {
        editingTime = time
        val now = LocalTime.now()
        val minutes = time?.let { BriefingPreferences.parseTimeOrDefault(it, 7 * 60) }
            ?: (now.hour * 60 + now.minute)
        hour = minutes / 60
        minute = minutes % 60
        showPicker = true
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("每日提醒", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = HyperBriefColors.TextPrimary)
            GlassIconButton(onClick = { openPicker(null) }, backdrop = backdrop,
                modifier = Modifier.semantics { contentDescription = "添加提醒" }) {
                Text("+", fontSize = 27.sp, color = HyperBriefColors.TextPrimary)
            }
        }
        if (times.isEmpty()) Text("暂无提醒", fontSize = 14.sp, color = HyperBriefColors.TextSecondary)
        times.forEach { time ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable { openPicker(time) }.padding(vertical = 8.dp)) {
                    Text(time, fontSize = 26.sp, fontWeight = FontWeight.Medium, color = HyperBriefColors.TextPrimary)
                    Text("每天", fontSize = 12.sp, color = HyperBriefColors.TextSecondary)
                }
                GlassPill(backdrop = backdrop, onClick = { onTimesChange(times - time) },
                    modifier = Modifier.semantics { contentDescription = "删除 $time 提醒" }) {
                    Text("−", fontSize = 22.sp, color = HyperBriefColors.TextSecondary)
                }
            }
        }
    }

    WindowDialog(
        show = showPicker,
        title = if (editingTime == null) "添加提醒" else "修改提醒",
        onDismissRequest = { showPicker = false }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                NumberPicker(value = hour, onValueChange = { hour = it }, range = 0..23,
                    label = { it.toString().padStart(2, '0') }, modifier = Modifier.weight(1f))
                Text(":", fontSize = 28.sp, color = HyperBriefColors.TextPrimary)
                NumberPicker(value = minute, onValueChange = { minute = it }, range = 0..59,
                    label = { it.toString().padStart(2, '0') }, modifier = Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassPill(backdrop = null, onClick = { showPicker = false }, modifier = Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                        Text("取消", color = HyperBriefColors.TextPrimary)
                    }
                }
                GlassPill(backdrop = null, onClick = {
                    val time = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
                    onTimesChange(times.filterNot { it == editingTime } + time)
                    showPicker = false
                }, modifier = Modifier.weight(1f), tint = HyperBriefColors.EmeraldGreen.copy(alpha = 0.16f)) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                        Text("保存", color = HyperBriefColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
