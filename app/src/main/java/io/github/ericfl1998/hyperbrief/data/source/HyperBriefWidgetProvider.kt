package io.github.ericfl1998.hyperbrief.data.source

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.github.ericfl1998.hyperbrief.R
import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.FlightCard
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.data.model.TrainCard
import io.github.ericfl1998.hyperbrief.ui.BriefingActivity

/**
 * 桌面 / 负一屏小组件：展示简报首条摘要与排在前三的卡片标题，点击进入全屏简报。
 * 小组件本身只读预排缓存，保证点击即开、不等网络。
 */
class HyperBriefWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, buildRemoteViews(context))
        }
    }

    companion object {
        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(ComponentName(context, HyperBriefWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val views = buildRemoteViews(context)
                ids.forEach { manager.updateAppWidget(it, views) }
            } catch (_: Throwable) {
            }
        }

        internal fun buildRemoteViews(context: Context): RemoteViews {
            val data = PreRenderCache(context).getLatestBriefingData()
            val views = RemoteViews(context.packageName, R.layout.widget_hyperbrief)

            views.setTextViewText(R.id.widget_title, "今日简报")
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
                action = "io.github.ericfl1998.hyperbrief.action.OPEN_BRIEFING"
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
            is TrainCard -> "${formatTime(card.depTime)} ${card.trainNo} ${card.fromStation}→${card.toStation}".trim()
            is FlightCard -> "${formatTime(card.depTime)} ${card.flightNo} ${card.depAirport}→${card.arrAirport}".trim()
            is io.github.ericfl1998.hyperbrief.data.model.WeatherCard -> card.data.temp?.let { "${card.data.city} $it℃" }
            is io.github.ericfl1998.hyperbrief.data.model.DestinationWeatherCard -> listOfNotNull(
                card.destination.takeIf { it.isNotBlank() },
                card.data.tempMin?.takeIf { card.data.tempMax != null }?.let { "${it}~${card.data.tempMax}℃" },
                "穿衣"
            ).joinToString(" ")
            is io.github.ericfl1998.hyperbrief.data.model.SleepCard -> card.data.durationMinutes.takeIf { it > 0 }
                ?.let { "${it / 60}h ${it % 60}m 睡眠" }
            is io.github.ericfl1998.hyperbrief.data.model.MijiaCard -> card.data.actionName.ifBlank { card.data.suggestionText }
            is io.github.ericfl1998.hyperbrief.data.model.MusicCard -> card.data.displayTitle
            is io.github.ericfl1998.hyperbrief.data.model.NewsCard -> card.data.title
            is io.github.ericfl1998.hyperbrief.data.model.CommuteCard -> card.data.routeName.ifBlank { null }
            is io.github.ericfl1998.hyperbrief.data.model.RainbowCard -> "步数 ${card.data.steps}"
            is io.github.ericfl1998.hyperbrief.data.model.ExpressCard -> "快递 ${card.parcels.size} 个"
        }

        private fun formatTime(timestamp: Long): String =
            java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(timestamp))
    }
}
