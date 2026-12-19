package io.github.ericfl1998.hyperbrief.data.source

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import io.github.ericfl1998.hyperbrief.R
import io.github.ericfl1998.hyperbrief.data.model.BriefingCard
import io.github.ericfl1998.hyperbrief.data.model.BriefingData
import io.github.ericfl1998.hyperbrief.data.model.CarCard
import io.github.ericfl1998.hyperbrief.data.model.CarClimateMode
import io.github.ericfl1998.hyperbrief.data.model.CommuteCard
import io.github.ericfl1998.hyperbrief.data.model.DestinationWeatherCard
import io.github.ericfl1998.hyperbrief.data.model.ExpressCard
import io.github.ericfl1998.hyperbrief.data.model.FlightCard
import io.github.ericfl1998.hyperbrief.data.model.MeetingCard
import io.github.ericfl1998.hyperbrief.data.model.MijiaAbnormalCard
import io.github.ericfl1998.hyperbrief.data.model.MijiaCard
import io.github.ericfl1998.hyperbrief.data.model.MusicCard
import io.github.ericfl1998.hyperbrief.data.model.NewsCard
import io.github.ericfl1998.hyperbrief.data.model.RainbowCard
import io.github.ericfl1998.hyperbrief.data.model.SleepCard
import io.github.ericfl1998.hyperbrief.data.model.TrainCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherAlertCard
import io.github.ericfl1998.hyperbrief.data.model.WeatherCard
import io.github.ericfl1998.hyperbrief.engine.GreetingClock
import io.github.ericfl1998.hyperbrief.ui.BriefingActivity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 三星 Now Brief 风格桌面小组件：
 * 顶部问候语与实时时钟，中部突出重点卡片，底部展示两个次级提醒，点击进入全屏简报。
 */
enum class HyperBriefWidgetSize { SMALL, MEDIUM, LARGE }

abstract class BaseHyperBriefWidgetProvider(private val widgetSize: HyperBriefWidgetSize) : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, HyperBriefWidgetProvider.buildRemoteViews(context, widgetSize))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action in setOf(
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                Intent.ACTION_LOCALE_CHANGED
            )
        ) {
            HyperBriefWidgetProvider.updateAll(context)
        }
    }
}

class HyperBriefWidgetProvider : BaseHyperBriefWidgetProvider(HyperBriefWidgetSize.MEDIUM) {
    companion object {
        internal data class WidgetHighlight(
            val kicker: String,
            val headline: String,
            val detail: String
        )

        fun updateAll(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val providers = listOf(
                    HyperBriefSmallWidgetProvider::class.java to HyperBriefWidgetSize.SMALL,
                    HyperBriefWidgetProvider::class.java to HyperBriefWidgetSize.MEDIUM,
                    HyperBriefLargeWidgetProvider::class.java to HyperBriefWidgetSize.LARGE
                )
                providers.forEach { (providerClass, size) ->
                    val ids = manager.getAppWidgetIds(ComponentName(context, providerClass))
                    if (ids.isEmpty()) return@forEach
                    val views = buildRemoteViews(context, size)
                    ids.forEach { manager.updateAppWidget(it, views) }
                }
            } catch (_: Throwable) {
            }
        }

        internal fun buildRemoteViews(context: Context): RemoteViews = buildMediumRemoteViews(context)

        internal fun buildRemoteViews(context: Context, size: HyperBriefWidgetSize): RemoteViews =
            when (size) {
                HyperBriefWidgetSize.SMALL -> buildSmallRemoteViews(context)
                HyperBriefWidgetSize.MEDIUM -> buildMediumRemoteViews(context)
                HyperBriefWidgetSize.LARGE -> buildLargeRemoteViews(context)
            }

        private fun buildSmallRemoteViews(context: Context): RemoteViews {
            val data = PreRenderCache(context).getLatestBriefingData()
            val now = System.currentTimeMillis()
            val hour = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour
            val views = RemoteViews(context.packageName, R.layout.widget_hyperbrief_small)
            views.setTextViewText(R.id.widget_small_greeting, GreetingClock.greeting(hour))
            val highlight = data.cards.firstOrNull()?.let(::highlightOf)
                ?: WidgetHighlight("今日简报", "暂无简报数据", "点击打开 HyperBrief 生成今日简报")
            views.setTextViewText(R.id.widget_small_kicker, highlight.kicker)
            views.setTextViewText(R.id.widget_small_headline, highlight.headline)
            views.setTextViewText(R.id.widget_small_detail, highlight.detail)
            val pending = clickPendingIntent(context)
            listOf(R.id.widget_small_root, R.id.widget_small_highlight)
                .forEach { views.setOnClickPendingIntent(it, pending) }
            return views
        }

        private fun buildLargeRemoteViews(context: Context): RemoteViews {
            val data = PreRenderCache(context).getLatestBriefingData()
            val now = System.currentTimeMillis()
            val hour = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour
            val views = RemoteViews(context.packageName, R.layout.widget_hyperbrief_large)
            views.setTextViewText(R.id.widget_large_greeting, GreetingClock.greeting(hour))
            views.setTextViewText(R.id.widget_large_date, formatDate(now))

            val primary = data.cards.firstOrNull()?.let(::highlightOf)
                ?: WidgetHighlight("今日简报", "暂无简报数据", "点击打开 HyperBrief 生成今日简报")
            views.setTextViewText(R.id.widget_large_primary_kicker, primary.kicker)
            views.setTextViewText(R.id.widget_large_primary_headline, primary.headline)
            views.setTextViewText(R.id.widget_large_primary_detail, primary.detail)

            val pending = clickPendingIntent(context)
            listOf(R.id.widget_large_root, R.id.widget_large_primary)
                .forEach { views.setOnClickPendingIntent(it, pending) }

            val secondary = data.cards.drop(1).mapNotNull { card ->
                highlightOf(card)?.let { card to it }
            }.take(3)
            val itemRows = listOf(
                listOf(R.id.widget_large_item_1, R.id.widget_large_item_1_kicker, R.id.widget_large_item_1_headline, R.id.widget_large_item_1_detail),
                listOf(R.id.widget_large_item_2, R.id.widget_large_item_2_kicker, R.id.widget_large_item_2_headline, R.id.widget_large_item_2_detail),
                listOf(R.id.widget_large_item_3, R.id.widget_large_item_3_kicker, R.id.widget_large_item_3_headline, R.id.widget_large_item_3_detail)
            )
            itemRows.forEachIndexed { index, ids ->
                val item = secondary.getOrNull(index)
                if (item == null) {
                    views.setViewVisibility(ids[0], View.GONE)
                } else {
                    views.setViewVisibility(ids[0], View.VISIBLE)
                    views.setTextViewText(ids[1], item.second.kicker)
                    views.setTextViewText(ids[2], item.second.headline)
                    views.setTextViewText(ids[3], item.second.detail)
                    views.setOnClickPendingIntent(ids[0], pending)
                }
            }
            return views
        }

        private fun clickPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, BriefingActivity::class.java).apply {
                action = "io.github.ericfl1998.hyperbrief.action.OPEN_BRIEFING"
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            return PendingIntent.getActivity(
                context,
                3001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildMediumRemoteViews(context: Context): RemoteViews {
            val data = PreRenderCache(context).getLatestBriefingData()
            val views = RemoteViews(context.packageName, R.layout.widget_hyperbrief)
            val now = System.currentTimeMillis()
            val hour = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).hour

            views.setTextViewText(R.id.widget_greeting, GreetingClock.greeting(hour))
            views.setTextViewText(R.id.widget_date, formatDate(now))

            val main = data.cards.firstOrNull()
            val highlight = main?.let(::highlightOf)
                ?: WidgetHighlight("今日简报", "暂无简报数据", "点击打开 HyperBrief 生成今日简报")
            views.setTextViewText(R.id.widget_kicker, highlight.kicker)
            views.setTextViewText(R.id.widget_headline, highlight.headline)
            views.setTextViewText(R.id.widget_detail, highlight.detail)

            val chips = data.cards.drop(1).mapNotNull(::chipOf).take(2)
            if (chips.isEmpty()) {
                views.setViewVisibility(R.id.widget_chips, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_chips, View.VISIBLE)
                views.setTextViewText(R.id.widget_chip_1, chips[0])
                views.setViewVisibility(R.id.widget_chip_1, View.VISIBLE)
                if (chips.size > 1) {
                    views.setTextViewText(R.id.widget_chip_2, chips[1])
                    views.setViewVisibility(R.id.widget_chip_2, View.VISIBLE)
                } else {
                    views.setViewVisibility(R.id.widget_chip_2, View.GONE)
                }
            }

            val pending = clickPendingIntent(context)
            listOf(R.id.widget_root, R.id.widget_highlight, R.id.widget_chip_1, R.id.widget_chip_2)
                .forEach { views.setOnClickPendingIntent(it, pending) }
            return views
        }

        internal fun highlightOf(card: BriefingCard): WidgetHighlight? = when (card) {
            is MeetingCard -> WidgetHighlight(
                "日程安排",
                card.title.take(36),
                listOfNotNull(
                    formatTime(card.startTime),
                    card.location.takeIf { it.isNotBlank() }?.take(20),
                    card.distanceHint()
                ).joinToString(" · ")
            )
            is TrainCard -> WidgetHighlight(
                "出行提醒",
                "${card.trainNo} ${card.fromStation} → ${card.toStation}".trim(),
                listOfNotNull(
                    "${formatTime(card.depTime)} 出发",
                    card.leaveByTime.takeIf { it > 0 }?.let { "建议 ${formatTime(it)} 从家出发" },
                    card.checkInGate.takeIf { it.isNotBlank() }?.let { "检票口 $it" }
                ).joinToString(" · ")
            )
            is FlightCard -> WidgetHighlight(
                "航班提醒",
                "${card.flightNo} ${card.depAirport} → ${card.arrAirport}".trim(),
                listOfNotNull(
                    "${formatTime(card.depTime)} 起飞",
                    card.leaveByTime.takeIf { it > 0 }?.let { "建议 ${formatTime(it)} 从家出发" },
                    card.boardingGate.takeIf { it.isNotBlank() }?.let { "登机口 $it" }
                ).joinToString(" · ")
            )
            is CommuteCard -> {
                val title = card.purpose.ifBlank { card.data.routeName }.ifBlank { "通勤路况" }
                WidgetHighlight(
                    "通勤路况",
                    title.take(30),
                    listOfNotNull(
                        card.data.durationMinutes.takeIf { it > 0 }?.let { "预计 $it 分钟" },
                        card.data.condition.takeIf { it.isNotBlank() },
                        card.leaveByTime.takeIf { it > 0 }?.let { "建议 ${formatTime(it)} 从家出发" }
                            ?: card.data.suggestion.takeIf { it.isNotBlank() }?.take(26)
                    ).joinToString(" · ")
                )
            }
            is WeatherCard -> WidgetHighlight(
                "实时天气",
                listOfNotNull(
                    card.data.city.takeIf { it.isNotBlank() },
                    card.data.condition.takeIf { it.isNotBlank() },
                    card.data.temp?.let { "$it°" }
                ).joinToString(" ").ifBlank { "天气" },
                listOfNotNull(
                    card.data.feelTemp?.let { "体感 $it°" },
                    if (card.data.tempMin != null && card.data.tempMax != null) "${card.data.tempMin}° ~ ${card.data.tempMax}°" else null,
                    card.data.aqiText.takeIf { card.data.hasAqi && it.isNotBlank() }?.let { "空气$it" }
                ).joinToString(" · ")
            )
            is WeatherAlertCard -> card.alerts.firstOrNull()?.let { alert ->
                val range = if (card.data.tempMin != null && card.data.tempMax != null) {
                    "${card.data.tempMin}° ~ ${card.data.tempMax}°"
                } else card.data.temp?.let { "$it°" }.orEmpty()
                WidgetHighlight(
                    "异常天气",
                    listOfNotNull(card.data.city.takeIf { it.isNotBlank() }?.take(8), alert.take(26))
                        .joinToString(" · "),
                    listOfNotNull(
                        card.data.condition.takeIf { it.isNotBlank() },
                        range.takeIf { it.isNotBlank() },
                        card.alerts.drop(1).firstOrNull()?.take(20)
                    ).joinToString(" · ").ifBlank { "点击查看天气详情" }
                )
            }
            is DestinationWeatherCard -> {
                val range = if (card.data.tempMin != null && card.data.tempMax != null) {
                    "${card.data.tempMin}° ~ ${card.data.tempMax}°"
                } else card.data.temp?.let { "$it°" }.orEmpty()
                WidgetHighlight(
                    "目的地天气",
                    listOfNotNull(
                        card.destination.takeIf { it.isNotBlank() },
                        card.dateLabel.takeIf { it.isNotBlank() },
                        card.data.condition.takeIf { it.isNotBlank() }
                    ).joinToString(" · "),
                    listOfNotNull(range.takeIf { it.isNotBlank() }, card.clothingAdvice.takeIf { it.isNotBlank() }?.take(28))
                        .joinToString(" · ")
                )
            }
            is SleepCard -> {
                val minutes = card.data.durationMinutes
                WidgetHighlight(
                    "昨夜睡眠",
                    buildString {
                        if (minutes > 0) append("${minutes / 60}小时${minutes % 60}分")
                        if (card.data.score > 0) {
                            if (isNotEmpty()) append(" · ")
                            append("${card.data.score} 分")
                        }
                        if (isEmpty()) append("睡眠数据")
                    },
                    listOfNotNull(
                        card.data.deepSleepMinutes.takeIf { it > 0 }?.let { "深睡 ${it}分" },
                        card.data.lightSleepMinutes.takeIf { it > 0 }?.let { "浅睡 ${it}分" },
                        card.data.remSleepMinutes.takeIf { it > 0 }?.let { "REM ${it}分" }
                    ).joinToString(" · ").ifBlank { "点击查看完整睡眠报告" }
                )
            }
            is RainbowCard -> WidgetHighlight(
                "今日活动",
                "${card.data.steps.coerceAtLeast(0)} 步",
                listOfNotNull(
                    card.data.calories.takeIf { it > 0 }?.let { "消耗 $it 千卡" },
                    card.data.activeMinutes.takeIf { it > 0 }?.let { "活动 $it 分钟" }
                ).joinToString(" · ").ifBlank { "保持活动，积攒活力" }
            )
            is ExpressCard -> card.parcels.firstOrNull()?.let { parcel ->
                val arrived = parcel.isArrivedForPickup
                WidgetHighlight(
                    "快递动态",
                    "${parcel.courier.ifBlank { "包裹" }} · ${if (arrived) "已到可取" else "在途"}",
                    listOfNotNull(
                        parcel.status.replace("，点击查看>>", "").replace("点击查看>>", "").takeIf { it.isNotBlank() }?.take(24),
                        parcel.order.takeIf { it.isNotBlank() }?.let { "运单 $it" }
                    ).joinToString(" · ")
                )
            }
            is CarCard -> card.climate?.let { climate ->
                val modeLabel = if (climate.mode == CarClimateMode.HEAT) "提前制热" else "提前制冷"
                WidgetHighlight(
                    "空调控制 · $modeLabel",
                    "建议 ${climate.targetTempC}℃".take(36),
                    listOfNotNull(
                        climate.outsideTempC?.let { "车外 ${it}°" },
                        climate.insideTempC?.let { "车内 ${it}°" },
                        "点击打开空调控制"
                    ).joinToString(" · ").take(48)
                )
            } ?: run {
                val assessment = SmartCarAdvisor.assess(card.data, card.provider)
                val basicInfo = buildList {
                    card.data.batteryPercent?.let { add("电量 $it%") }
                    card.data.fuelPercent?.let { add("油量 $it%") }
                    (card.data.remainingRangeKm ?: card.data.realRangeKm)?.let { add("续航 $it km") }
                    card.data.totalMileageKm?.let { add("里程 ${it.roundToInt()} km") }
                    if (card.data.hasTirePressure) {
                        val tireText = listOf(
                            card.data.frontLeftTireKpa,
                            card.data.frontRightTireKpa,
                            card.data.rearLeftTireKpa,
                            card.data.rearRightTireKpa
                        ).joinToString("/") { kpa -> kpa?.let { formatBar(it).removeSuffix(" bar") } ?: "--" } + " bar"
                        add("胎压 $tireText")
                    }
                }.joinToString(" · ")
                val detail = card.contextHint.ifBlank {
                    if (assessment.condition == CarCondition.NORMAL && basicInfo.isNotBlank()) basicInfo else assessment.suggestion
                }.take(48).ifBlank { "点击打开${card.provider.displayName}" }
                WidgetHighlight(
                    "我的座驾 · ${assessment.badge}",
                    assessment.headline.take(36),
                    detail
                )
            }
            is MusicCard -> card.data.takeIf { it.songTitle.isNotBlank() }?.let {
                WidgetHighlight(
                    "为你推荐",
                    it.songTitle.take(34),
                    listOfNotNull(
                        it.artist.takeIf { v -> v.isNotBlank() },
                        it.tag.takeIf { v -> v.isNotBlank() }
                    ).joinToString(" · ").ifBlank { "点击进入播放" }
                )
            }
            is NewsCard -> card.data.title.takeIf { it.isNotBlank() }?.let {
                WidgetHighlight(
                    "今日要闻",
                    it.take(48),
                    card.data.source.ifBlank { "多来源资讯" }
                )
            }
            is MijiaCard -> WidgetHighlight(
                "米家建议",
                card.data.actionName.ifBlank { card.data.deviceName }.take(34),
                card.data.suggestionText.ifBlank { "智能家居提醒" }.take(32)
            )
            is MijiaAbnormalCard -> card.alerts.firstOrNull()?.let { alert ->
                WidgetHighlight(
                    "米家设备异常",
                    "${alert.deviceName.ifBlank { "米家设备" }} ${alert.issue}".trim().take(36),
                    listOfNotNull(
                        card.contextHint.takeIf { it.isNotBlank() }?.take(28)
                            ?: alert.detail.takeIf { it.isNotBlank() }?.take(28),
                        "点击打开米家处理"
                    ).joinToString(" · ")
                )
            }
        }

        internal fun chipOf(card: BriefingCard): String? = when (card) {
            is MeetingCard -> "日程 ${formatTime(card.startTime)}"
            is TrainCard -> "${card.trainNo} ${formatTime(card.depTime)}"
            is FlightCard -> "${card.flightNo} ${formatTime(card.depTime)}"
            is CommuteCard -> "通勤 ${card.data.durationMinutes.takeIf { it > 0 }?.let { "$it 分钟" } ?: "路况"}"
            is WeatherCard -> listOfNotNull(
                card.data.city.takeIf { it.isNotBlank() }?.take(6),
                card.data.temp?.let { "$it°" }
            ).joinToString(" ").takeIf { it.isNotBlank() }
            is WeatherAlertCard -> "异常天气 ${card.alerts.firstOrNull()?.take(10).orEmpty()}".trim()
            is DestinationWeatherCard -> listOfNotNull(
                card.destination.takeIf { it.isNotBlank() }?.take(8),
                card.data.tempMax?.let { "$it°" }
            ).joinToString(" ").takeIf { it.isNotBlank() }
            is SleepCard -> card.data.durationMinutes.takeIf { it > 0 }
                ?.let { "睡眠 ${it / 60}h${it % 60}m" }
            is RainbowCard -> "步数 ${card.data.steps.coerceAtLeast(0)}"
            is ExpressCard -> "快递 ${card.parcels.size} 个"
            is MusicCard -> card.data.songTitle.takeIf { it.isNotBlank() }?.let { "音乐 ${it.take(12)}" }
            is NewsCard -> card.data.source.takeIf { it.isNotBlank() }?.let { "${it.take(8)} 要闻" } ?: "要闻"
            is MijiaCard -> "米家 ${card.data.deviceName.take(8)}"
            is MijiaAbnormalCard -> "异常 ${card.alerts.size} 台"
            is CarCard -> card.climate?.let { climate ->
                "空调 ${if (climate.mode == CarClimateMode.HEAT) "制热" else "制冷"} ${climate.targetTempC}℃"
            } ?: SmartCarAdvisor.assess(card.data, card.provider).let { assessment ->
                (card.data.batteryPercent ?: card.data.fuelPercent)?.let { "车辆 $it% · ${assessment.badge}" }
                    ?: card.data.model.takeIf { it.isNotBlank() }?.let { "车辆 ${it.take(8)}" }
                    ?: "车辆 ${assessment.badge}"
            }
        }

        internal fun cardTitle(card: BriefingCard): String? = when (card) {
            is MeetingCard -> "${card.title} ${formatTime(card.startTime)}".trim()
            is TrainCard -> "${formatTime(card.depTime)} ${card.trainNo} ${card.fromStation}→${card.toStation}".trim()
            is FlightCard -> "${formatTime(card.depTime)} ${card.flightNo} ${card.depAirport}→${card.arrAirport}".trim()
            is WeatherCard -> card.data.temp?.let { "${card.data.city} $it℃" }
            is WeatherAlertCard -> card.alerts.firstOrNull()?.let { "${card.data.city} $it".trim() }
            is DestinationWeatherCard -> listOfNotNull(
                card.destination.takeIf { it.isNotBlank() },
                card.data.tempMin?.takeIf { card.data.tempMax != null }?.let { "${it}~${card.data.tempMax}℃" },
                "穿衣"
            ).joinToString(" ")
            is SleepCard -> card.data.durationMinutes.takeIf { it > 0 }
                ?.let { "${it / 60}h ${it % 60}m 睡眠" }
            is MijiaCard -> card.data.actionName.ifBlank { card.data.suggestionText }
            is MijiaAbnormalCard -> card.alerts.firstOrNull()?.let { "${it.deviceName} ${it.issue}".trim() }
            is MusicCard -> card.data.displayTitle
            is NewsCard -> card.data.title
            is CommuteCard -> card.data.routeName.ifBlank { null }
            is RainbowCard -> "步数 ${card.data.steps}"
            is ExpressCard -> "快递 ${card.parcels.size} 个"
            is CarCard -> card.climate?.let { climate ->
                "${card.data.model.ifBlank { "车辆" }} 空调${if (climate.mode == CarClimateMode.HEAT) "制热" else "制冷"}".trim()
            } ?: SmartCarAdvisor.assess(card.data, card.provider).let { assessment ->
                "${card.data.model.ifBlank { "车辆" }} ${assessment.badge}".trim()
            }
        }

        private fun formatTime(timestamp: Long): String =
            DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
                .format(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()))

        private fun formatDate(now: Long): String =
            DateTimeFormatter.ofPattern("M月d日 E", Locale.CHINA)
                .format(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()))

        private fun MeetingCard.distanceHint(): String? {
            if (leaveByTime <= 0) return null
            return "建议 ${formatTime(leaveByTime)} 出发"
        }
    }
}


class HyperBriefSmallWidgetProvider : BaseHyperBriefWidgetProvider(HyperBriefWidgetSize.SMALL)

class HyperBriefLargeWidgetProvider : BaseHyperBriefWidgetProvider(HyperBriefWidgetSize.LARGE)
