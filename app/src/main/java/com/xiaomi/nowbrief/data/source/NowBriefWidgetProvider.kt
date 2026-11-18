package com.xiaomi.nowbrief.data.source

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.xiaomi.nowbrief.R
import com.xiaomi.nowbrief.data.model.BriefingCard
import com.xiaomi.nowbrief.data.model.FlightCard
import com.xiaomi.nowbrief.data.model.MeetingCard
import com.xiaomi.nowbrief.data.model.TrainCard
import com.xiaomi.nowbrief.ui.BriefingActivity

/**
 * 桌面 / 负一屏小组件：展示简报首条摘要与排在前三的卡片标题，点击进入全屏简报。
 * 小组件本身只读预排缓存，保证点击即开、不等网络。
 */
class NowBriefWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, buildRemoteViews(context))
        }
    }

    companion object {
        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, NowBriefWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val views = buildRemoteViews(context)
                ids.forEach { manager.updateAppWidget(it, views) }
            } catch (_: Throwable) {
            }
        }

        internal fun buildRemoteViews(context: Context): RemoteViews {
            val data = PreRenderCache(context).getLatestBriefingData()
            val views = RemoteViews(context.packageName, R.layout.widget_nowbrief)

            val title = if (data.isSampleData) "今日简报 · 示例数据" else "今日简报"
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(
                R.id.widget_summary,
                data.speechText.ifBlank { "点击生成今日简报" }.take(80)
            )

            val highlights = data.cards.take(3).mapNotNull { cardTitle(it) }
            views.setTextViewText(
                R.id.widget_cards,
                highlights.joinToString("  ·  ").ifBlank { "暂无可用数据" }
            )

            val intent = Intent(context, BriefingActivity::class.java).apply {
                action = "com.xiaomi.nowbrief.action.OPEN_BRIEFING"
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pending = android.app.PendingIntent.getActivity(
                context,
                3001,
                intent,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            return views
        }

        internal fun cardTitle(card: BriefingCard): String? = when (card) {
            is MeetingCard -> "${card.title} ${formatTime(card.startTime)}".trim()
            is TrainCard -> "${card.trainNo} ${card.fromStation}→${card.toStation}".trim()
            is FlightCard -> "${card.flightNo} ${card.depAirport}→${card.arrAirport}".trim()
            is com.xiaomi.nowbrief.data.model.WeatherCard -> card.data.temp?.let { "${card.data.city} $it℃" }
            is com.xiaomi.nowbrief.data.model.SleepCard -> card.data.durationMinutes.takeIf { it > 0 }
                ?.let { "${it / 60}h ${it % 60}m 睡眠" }
            is com.xiaomi.nowbrief.data.model.MijiaCard -> card.data.actionName.ifBlank { card.data.suggestionText }
            is com.xiaomi.nowbrief.data.model.MusicCard -> card.data.songTitle
            is com.xiaomi.nowbrief.data.model.NewsCard -> card.data.title
            is com.xiaomi.nowbrief.data.model.CommuteCard -> card.data.routeName.ifBlank { null }
            is com.xiaomi.nowbrief.data.model.RainbowCard -> "步数 ${card.data.steps}"
        }

        private fun formatTime(timestamp: Long): String =
            java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
    }
}
