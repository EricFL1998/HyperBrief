package io.github.ericfl1998.hyperbrief.ui

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.ericfl1998.hyperbrief.R

/**
 * 快捷设置磁贴：从锁屏下拉快捷面板或桌面快捷设置中一键进入 HyperBrief 主页。
 */
class HyperBriefTileService : TileService() {
    override fun onClick() {
        super.onClick()
        val intent = Intent(this, BriefingActivity::class.java).apply {
            action = "io.github.ericfl1998.hyperbrief.action.OPEN_BRIEFING"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val pending = PendingIntent.getActivity(
                this,
                REQUEST_OPEN,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = getString(R.string.widget_title)
            state = Tile.STATE_ACTIVE
            updateTile()
        }
    }

    private companion object {
        const val REQUEST_OPEN = 4001
    }
}
