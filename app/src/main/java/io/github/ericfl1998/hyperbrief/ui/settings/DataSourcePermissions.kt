package io.github.ericfl1998.hyperbrief.ui.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import io.github.ericfl1998.hyperbrief.data.source.BriefingPreferences
import io.github.ericfl1998.hyperbrief.data.source.HealthConnectReader
import io.github.ericfl1998.hyperbrief.data.source.RootAccess
import io.github.ericfl1998.hyperbrief.ui.components.GlassPill
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DataSourcePermissions(backdrop: Backdrop?) {
    val context = LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    val calendarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { revision++ }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { revision++ }
    val healthLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { revision++ }
    val owner = context as? LifecycleOwner
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) revision++ }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    val prefs = remember { BriefingPreferences(context) }
    val scope = rememberCoroutineScope()
    var rootGranted by remember { mutableStateOf(prefs.rootGranted) }
    var rootRequesting by remember { mutableStateOf(false) }
    val calendarGranted = remember(revision) { context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED }
    val locationGranted = remember(revision) {
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    val notificationGranted = remember(revision) { context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context) }
    val healthGranted = remember(revision) { HealthConnectReader.permissions.count { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED } }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PermissionRow(
            "位置",
            "定位 · ${if (locationGranted) "已授权" else "未授权"} · 用于获取当前位置和当地天气",
            if (locationGranted) null else "授权",
            backdrop
        ) {
            locationLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
        PermissionRow("日程", "系统日历 · ${if (calendarGranted) "已授权" else "未授权"}", if (calendarGranted) null else "授权", backdrop) {
            calendarLauncher.launch(Manifest.permission.READ_CALENDAR)
        }
        if (Build.VERSION.SDK_INT >= 34) {
            PermissionRow("健康数据", "Health Connect · $healthGranted/${HealthConnectReader.permissions.size} 项已授权", if (healthGranted == HealthConnectReader.permissions.size) null else "授权", backdrop) {
                healthLauncher.launch(HealthConnectReader.permissions)
            }
        }
        PermissionRow("音乐、资讯和设备建议", "通知使用权 · ${if (notificationGranted) "已授权" else "未授权"}", "管理", backdrop) {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        PermissionRow(
            "Root 权限",
            if (rootRequesting) "等待 Root 授权…" else "读取小米汽车 / 比亚迪 App 车辆数据 · ${if (rootGranted) "已授权" else "未授权"}",
            if (rootRequesting) null else if (rootGranted) "重新授权" else "授权",
            backdrop
        ) {
            scope.launch {
                rootRequesting = true
                rootGranted = withContext(Dispatchers.IO) { RootAccess.request(context) }
                rootRequesting = false
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, status: String, action: String?, backdrop: Backdrop?, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = HyperBriefColors.TextPrimary)
            Text(status, fontSize = 12.sp, color = HyperBriefColors.TextSecondary)
        }
        if (action != null) GlassPill(backdrop = backdrop, onClick = onAction) {
            Text(action, modifier = Modifier.padding(horizontal = 6.dp), fontSize = 13.sp, color = HyperBriefColors.TextPrimary)
        }
    }
}
