package io.github.ericfl1998.hyperbrief.data.source

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import io.github.ericfl1998.hyperbrief.R
import io.github.ericfl1998.hyperbrief.ui.settings.SettingsActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.max

internal class LocalModelDownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        scope.launch {
            LocalModelDownloader.state.collectLatest { snapshot ->
                if (snapshot.isActive) {
                    notifyProgress(snapshot)
                } else {
                    stopSelf()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val snapshot = LocalModelDownloader.snapshot()
        val notification = buildNotification(snapshot)
        try {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } catch (_: Throwable) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!snapshot.isActive) stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notifyProgress(snapshot: LocalModelDownloadSnapshot) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(snapshot)) }
    }

    private fun buildNotification(snapshot: LocalModelDownloadSnapshot): Notification {
        val title: String
        val text: String
        val indeterminate: Boolean
        val percent = snapshot.progressPercent
        when (snapshot.state) {
            LocalModelDownloadSnapshot.State.FETCHING_META -> {
                title = "正在准备下载 ${LocalModelCatalog.primary.displayName}"
                text = "正在获取模型文件清单…"
                indeterminate = true
            }
            LocalModelDownloadSnapshot.State.VERIFYING -> {
                title = "正在校验 ${LocalModelCatalog.primary.displayName}"
                text = "正在检查模型文件完整性…"
                indeterminate = true
            }
            else -> {
                title = "正在下载 ${LocalModelCatalog.primary.displayName}（$percent%）"
                val speed = if (snapshot.speedBytesPerSec > 0L) {
                    "  " + String.format("%.1f MB/s", snapshot.speedBytesPerSec / (1024.0 * 1024.0))
                } else ""
                text = LocalModelCatalog.formatBytes(snapshot.downloadedBytes) + " / " +
                    LocalModelCatalog.formatBytes(snapshot.totalBytes) + speed
                indeterminate = snapshot.totalBytes <= 0L
            }
        }
        val open = Intent(this, SettingsActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_hyperbrief)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, max(0, percent), indeterminate)
            .setContentIntent(pi)
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(CHANNEL_ID, "本地模型下载", NotificationManager.IMPORTANCE_LOW).apply {
            description = "显示 Qwen 本地模型下载进度"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "hyperbrief_model_download"
        private const val NOTIFICATION_ID = 0x485742

        fun start(context: Context) {
            val intent = Intent(context, LocalModelDownloadService::class.java)
            runCatching { context.startForegroundService(intent) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, LocalModelDownloadService::class.java)) }
        }
    }
}
