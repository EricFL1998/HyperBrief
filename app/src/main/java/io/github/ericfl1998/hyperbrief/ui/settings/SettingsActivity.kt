package io.github.ericfl1998.hyperbrief.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ericfl1998.hyperbrief.BuildConfig
import io.github.ericfl1998.hyperbrief.data.source.AlarmRefreshTrigger
import io.github.ericfl1998.hyperbrief.data.source.BriefingPreferences
import io.github.ericfl1998.hyperbrief.data.source.BriefingScheduler
import io.github.ericfl1998.hyperbrief.data.source.CarProvider
import io.github.ericfl1998.hyperbrief.data.source.FocusNotificationPublisher
import io.github.ericfl1998.hyperbrief.data.source.HealthProvider
import io.github.ericfl1998.hyperbrief.data.source.LocalModelSupport
import io.github.ericfl1998.hyperbrief.data.source.LocalModelBackend
import io.github.ericfl1998.hyperbrief.data.source.LocalModelCatalog
import io.github.ericfl1998.hyperbrief.data.source.LocalModelDownloader
import io.github.ericfl1998.hyperbrief.data.source.LocalModelSupportStatus
import io.github.ericfl1998.hyperbrief.data.source.MnnLocalModel
import io.github.ericfl1998.hyperbrief.data.source.MusicProvider
import io.github.ericfl1998.hyperbrief.data.source.NewsFeedSource
import io.github.ericfl1998.hyperbrief.data.source.ServiceProviderDetector
import io.github.ericfl1998.hyperbrief.data.source.UpdateChecker
import io.github.ericfl1998.hyperbrief.data.source.UpdateInfo
import io.github.ericfl1998.hyperbrief.data.source.UpdatePreferences
import io.github.ericfl1998.hyperbrief.engine.TimeSlotManager
import io.github.ericfl1998.hyperbrief.ui.components.BriefingBackground
import io.github.ericfl1998.hyperbrief.ui.components.GlassPill
import io.github.ericfl1998.hyperbrief.ui.components.HyperBriefGlassCard
import io.github.ericfl1998.hyperbrief.ui.components.UpdateReminderDialog
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefTheme
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.symbol.toImageVector
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        setContent {
            HyperBriefTheme {
                SettingsScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { BriefingPreferences(context) }
    val backdrop = rememberLayerBackdrop()
    val timeSlot = remember { TimeSlotManager().getCurrentTimeSlot() }
    val modelStatus = remember { LocalModelSupport.detect(context) }
    val newsSource = remember { NewsFeedSource(context) }
    val newsOptions = remember { NewsFeedSource.options() }

    var localModelEnabled by remember {
        mutableStateOf(prefs.localModelEnabled && modelStatus.supported)
    }
    var selectedModel by remember { mutableStateOf(prefs.localModelBackend) }
    var healthProvider by remember { mutableStateOf(prefs.healthProvider) }
    var musicProvider by remember { mutableStateOf(prefs.musicProvider) }
    val installedCarPackages = remember {
        CarProvider.entries.associateWith { provider ->
            ServiceProviderDetector.installedPackage(context, provider.packages)
        }
    }
    val installedCarProviders = remember(installedCarPackages) {
        installedCarPackages.filterValues { it != null }.keys
    }
    var enabledCarProviders by remember {
        mutableStateOf(prefs.carProviders.filter { it in installedCarProviders }.toSet())
    }
    LaunchedEffect(Unit) {
        val saved = prefs.carProviders
        val sanitized = saved.filter { it in installedCarProviders }.toSet()
        if (sanitized != saved) {
            prefs.carProviders = sanitized
            AlarmRefreshTrigger.request(context, notify = false)
        }
    }

    var alarmLinkageEnabled by remember { mutableStateOf(prefs.alarmLinkageEnabled) }
    var homeRefreshMinutes by remember { mutableStateOf(prefs.homeRefreshIntervalMinutes) }
    val homeRefreshOptions = listOf(30, 60, 120, 180, 240, 360, 480, 720, 1440)
    fun refreshLabel(minutes: Int): String = if (minutes < 60) "${minutes} 分钟" else "${minutes / 60} 小时"
    var briefingNotificationsEnabled by remember { mutableStateOf(prefs.briefingNotificationsEnabled) }
    var reminderTimes by remember { mutableStateOf(prefs.reminderTimes) }
    var selectedVoice by remember { mutableStateOf(prefs.voice) }
    val voiceOptions = listOf("甜美女声", "茉莉", "青涩少年", "智雅知性")
    var enabledNewsSources by remember { mutableStateOf(newsSource.enabledSourceKeys()) }

    var showRings by remember { mutableStateOf(prefs.isCardVisible(BriefingPreferences.CARD_RINGS)) }
    var showSleep by remember { mutableStateOf(prefs.isCardVisible(BriefingPreferences.CARD_SLEEP)) }
    var showWeather by remember { mutableStateOf(prefs.isCardVisible(BriefingPreferences.CARD_WEATHER)) }
    var showCommute by remember { mutableStateOf(prefs.isCardVisible(BriefingPreferences.CARD_COMMUTE)) }
    var showTravel by remember { mutableStateOf(prefs.isCardVisible(BriefingPreferences.CARD_TRAVEL)) }
    var showMijia by remember { mutableStateOf(prefs.isCardVisible(BriefingPreferences.CARD_MIJIA)) }
    var showMusic by remember { mutableStateOf(prefs.isCardVisible(BriefingPreferences.CARD_MUSIC)) }
    var showNews by remember { mutableStateOf(prefs.isCardVisible(BriefingPreferences.CARD_NEWS)) }
    var showExpress by remember { mutableStateOf(prefs.isCardVisible(BriefingPreferences.CARD_EXPRESS)) }
    var showDestinationWeather by remember { mutableStateOf(prefs.isCardVisible(BriefingPreferences.CARD_DESTINATION_WEATHER)) }
    var showCar by remember { mutableStateOf(prefs.isCardVisible(BriefingPreferences.CARD_CAR)) }

    var expandedSections by remember { mutableStateOf(setOf<String>()) }
    var activeCategory by remember { mutableStateOf(SettingsCategory.ENGINE) }
    val settingsListState = rememberLazyListState()
    val swipeThreshold = with(LocalDensity.current) { 64.dp.toPx() }
    fun selectCategory(category: SettingsCategory) {
        if (category == activeCategory) return
        activeCategory = category
        expandedSections = emptySet()
    }
    fun toggleSection(key: String) {
        expandedSections = if (key in expandedSections) expandedSections - key else expandedSections + key
    }
    LaunchedEffect(activeCategory) {
        settingsListState.scrollToItem(0)
    }

    val scope = rememberCoroutineScope()
    val updatePreferences = remember { UpdatePreferences(context) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    val openReleasePage: (String) -> Unit = { url ->
        val opened = runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!opened) Toast.makeText(context, "无法打开更新页面", Toast.LENGTH_SHORT).show()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BriefingBackground(
            backdrop = backdrop,
            timeSlot = timeSlot,
            modifier = Modifier.matchParentSize(),
        )

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { innerPadding ->
            LazyColumn(
                state = settingsListState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(innerPadding)
                    .pointerInput(activeCategory, swipeThreshold) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                totalDrag += dragAmount
                                change.consume()
                            },
                            onDragEnd = {
                                if (totalDrag <= -swipeThreshold) {
                                    SettingsCategory.entries.getOrNull(activeCategory.ordinal + 1)?.let(::selectCategory)
                                } else if (totalDrag >= swipeThreshold) {
                                    SettingsCategory.entries.getOrNull(activeCategory.ordinal - 1)?.let(::selectCategory)
                                }
                            },
                            onDragCancel = { totalDrag = 0f },
                        )
                    },
                contentPadding = PaddingValues(bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            ) {
                item(key = "settings_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassIconButton(
                            onClick = onBack,
                            backdrop = backdrop,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                                contentDescription = "返回",
                                tint = HyperBriefColors.TextPrimary,
                            )
                        }
                        Text(
                            text = "设置",
                            fontSize = 28.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HyperBriefColors.TextPrimary,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }

                item(key = "settings_tabs") {
                    SettingsTabBar(
                        selected = activeCategory,
                        onSelect = ::selectCategory,
                    )
                }

                when (activeCategory) {

                        SettingsCategory.ENGINE -> {
                    item(key = "local_model") {
                        SettingsSection(
                            title = "智能引擎",
                            subtitle = if (localModelEnabled && modelStatus.supported) "${selectedModel.label} · 端侧推理" else "超级小爱 LLM · 云端推理",
                            backdrop = backdrop,
                            expanded = "local_model" in expandedSections,
                            onToggle = { toggleSection("local_model") },
                        ) {
                            LocalModelSection(
                                status = modelStatus,
                                enabled = localModelEnabled,
                                selectedModel = selectedModel,
                                onModelChange = {
                                    selectedModel = it
                                    prefs.localModelBackend = it
                                },
                                onEnabledChange = {
                                    localModelEnabled = it
                                    prefs.localModelEnabled = it
                                },
                            )
                        }
                    }
                        }
                        SettingsCategory.SOURCES -> {
                    item(key = "health_provider") {
                        SettingsSection(
                            title = "健康数据提供商",
                            subtitle = healthProvider.displayName,
                            backdrop = backdrop,
                            expanded = "health_provider" in expandedSections,
                            onToggle = { toggleSection("health_provider") },
                        ) {
                            Column {
                                HealthProvider.entries.forEach { provider ->
                                    val installedPackage = remember(provider) {
                                        ServiceProviderDetector.installedPackage(context, provider.packages)
                                    }
                                    ProviderRow(
                                        title = provider.displayName,
                                        subtitle = if (installedPackage != null) {
                                            "已安装 · $installedPackage"
                                        } else {
                                            "未安装"
                                        },
                                        selected = provider == healthProvider,
                                        onClick = {
                                            healthProvider = provider
                                            prefs.healthProvider = provider
                                        },
                                    )
                                }
                            }
                        }
                    }
                    item(key = "music_provider") {
                        SettingsSection(
                            title = "音乐服务提供商",
                            subtitle = musicProvider.displayName,
                            backdrop = backdrop,
                            expanded = "music_provider" in expandedSections,
                            onToggle = { toggleSection("music_provider") },
                        ) {
                            Column {
                                MusicProvider.entries.forEach { provider ->
                                    val installedPackage = remember(provider) {
                                        ServiceProviderDetector.installedPackage(context, provider.packages)
                                    }
                                    ProviderRow(
                                        title = provider.displayName,
                                        subtitle = if (installedPackage != null) {
                                            "已安装 · $installedPackage"
                                        } else {
                                            "未安装"
                                        },
                                        selected = provider == musicProvider,
                                        onClick = {
                                            musicProvider = provider
                                            prefs.musicProvider = provider
                                        },
                                    )
                                }
                            }
                        }
                    }
                    item(key = "car_data_apps") {
                        SettingsSection(
                            title = "汽车数据 App",
                            subtitle = if (enabledCarProviders.isEmpty()) {
                                "未选择"
                            } else {
                                enabledCarProviders.joinToString("、") { it.displayName }
                            },
                            backdrop = backdrop,
                            expanded = "car_data_apps" in expandedSections,
                            onToggle = { toggleSection("car_data_apps") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "可多选，目前支持小米汽车、比亚迪王朝/海洋、My BMW、理想汽车和小鹏汽车；开启后会读取对应 App 的车辆数据并生成智能座驾卡片。",
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = HyperBriefColors.TextSecondary,
                                )
                                CarProvider.entries.forEach { provider ->
                                    val installedPackage = installedCarPackages[provider]
                                    val installed = installedPackage != null
                                    val enabled = installed && provider in enabledCarProviders
                                    SettingSwitchRow(
                                        title = provider.displayName,
                                        subtitle = if (installed) {
                                            "已安装 · $installedPackage"
                                        } else {
                                            "未安装，安装后才能选择"
                                        },
                                        checked = enabled,
                                        enabled = installed,
                                        onCheckedChange = { checked ->
                                            if (!installed) return@SettingSwitchRow
                                            val next = if (checked) {
                                                enabledCarProviders + provider
                                            } else {
                                                enabledCarProviders - provider
                                            }
                                            enabledCarProviders = next
                                            prefs.carProviders = next
                                            AlarmRefreshTrigger.request(context, notify = false)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    item(key = "news_sources") {
                        SettingsSection(
                            title = "新闻源选择",
                            subtitle = "${enabledNewsSources.size}/${newsOptions.size} 个来源已开启",
                            backdrop = backdrop,
                            expanded = "news_sources" in expandedSections,
                            onToggle = { toggleSection("news_sources") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                newsOptions.forEach { option ->
                                    val enabled = option.key in enabledNewsSources
                                    SettingSwitchRow(
                                        title = option.name,
                                        subtitle = "${option.url.removePrefix("https://").substringBefore("/")} · ${if (enabled) "已开启" else "已关闭，不参与简报" }",
                                        checked = enabled,
                                        onCheckedChange = { checked ->
                                            newsSource.setSourceEnabled(option.key, checked)
                                            enabledNewsSources = newsSource.enabledSourceKeys()
                                            AlarmRefreshTrigger.request(context, notify = false)
                                        },
                                    )
                                }
                            }
                        }
                    }
                        }
                        SettingsCategory.CARDS -> {
                    item(key = "cards") {
                        SettingsSection(
                            title = "组件显示管理",
                            subtitle = "选择在简报中显示的卡片",
                            backdrop = backdrop,
                            expanded = "cards" in expandedSections,
                            onToggle = { toggleSection("cards") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                SettingSwitchRow(
                                    title = "活力三环",
                                    subtitle = "卡路里、步数与活动目标",
                                    checked = showRings,
                                    onCheckedChange = {
                                        showRings = it
                                        prefs.setCardVisible(BriefingPreferences.CARD_RINGS, it)
                                    },
                                )
                                SettingSwitchRow(
                                    title = "昨夜睡眠",
                                    subtitle = "睡眠评分与深睡 / 浅睡 / 快速眼动分期",
                                    checked = showSleep,
                                    onCheckedChange = {
                                        showSleep = it
                                        prefs.setCardVisible(BriefingPreferences.CARD_SLEEP, it)
                                    },
                                )
                                SettingSwitchRow(
                                    title = "实时天气",
                                    subtitle = "温度、体感风向与空气质量",
                                    checked = showWeather,
                                    onCheckedChange = {
                                        showWeather = it
                                        prefs.setCardVisible(BriefingPreferences.CARD_WEATHER, it)
                                    },
                                )
                                SettingSwitchRow(
                                    title = "目的地天气",
                                    subtitle = "远途出行目的地的天气与穿衣推荐",
                                    checked = showDestinationWeather,
                                    onCheckedChange = {
                                        showDestinationWeather = it
                                        prefs.setCardVisible(BriefingPreferences.CARD_DESTINATION_WEATHER, it)
                                    },
                                )
                                SettingSwitchRow(
                                    title = "通勤路况",
                                    subtitle = "高德地图实时路况与出发建议",
                                    checked = showCommute,
                                    onCheckedChange = {
                                        showCommute = it
                                        prefs.setCardVisible(BriefingPreferences.CARD_COMMUTE, it)
                                    },
                                )
                                SettingSwitchRow(
                                    title = "差旅出行",
                                    subtitle = "高铁检票口 / 航班登机口行程提醒",
                                    checked = showTravel,
                                    onCheckedChange = {
                                        showTravel = it
                                        prefs.setCardVisible(BriefingPreferences.CARD_TRAVEL, it)
                                    },
                                )
                                SettingSwitchRow(
                                    title = "米家建议",
                                    subtitle = "离家关机等智能家居快捷建议",
                                    checked = showMijia,
                                    onCheckedChange = {
                                        showMijia = it
                                        prefs.setCardVisible(BriefingPreferences.CARD_MIJIA, it)
                                    },
                                )
                                SettingSwitchRow(
                                    title = "晨间音乐",
                                    subtitle = "早间唤醒音乐推荐",
                                    checked = showMusic,
                                    onCheckedChange = {
                                        showMusic = it
                                        prefs.setCardVisible(BriefingPreferences.CARD_MUSIC, it)
                                    },
                                )
                                SettingSwitchRow(
                                    title = "早间要闻",
                                    subtitle = "多来源端侧热点精选",
                                    checked = showNews,
                                    onCheckedChange = {
                                        showNews = it
                                        prefs.setCardVisible(BriefingPreferences.CARD_NEWS, it)
                                    },
                                )
                                SettingSwitchRow(
                                    title = "快递动态",
                                    subtitle = "小爱建议的包裹物流状态与运单",
                                    checked = showExpress,
                                    onCheckedChange = {
                                        showExpress = it
                                        prefs.setCardVisible(BriefingPreferences.CARD_EXPRESS, it)
                                    },
                                )
                                SettingSwitchRow(
                                    title = "我的座驾",
                                    subtitle = "智能电量、续航、充电与车内温度提醒",
                                    checked = showCar,
                                    onCheckedChange = {
                                        showCar = it
                                        prefs.setCardVisible(BriefingPreferences.CARD_CAR, it)
                                    },
                                )
                            }
                        }
                    }
                        }
                        SettingsCategory.REMINDERS -> {
                    item(key = "trigger") {
                        SettingsSection(
                            title = "触发与联动",
                            subtitle = if (alarmLinkageEnabled) "闹钟联动已开启" else "闹钟联动已关闭",
                            backdrop = backdrop,
                            expanded = "trigger" in expandedSections,
                            onToggle = { toggleSection("trigger") },
                        ) {
                            SettingSwitchRow(
                                title = "闹钟联动触发",
                                subtitle = "关闭早晨闹钟后，自动在负一屏与前台开启今日晨报",
                                checked = alarmLinkageEnabled,
                                onCheckedChange = {
                                    alarmLinkageEnabled = it
                                    prefs.alarmLinkageEnabled = it
                                },
                            )
                        }
                    }
                    item(key = "home_refresh") {
                        SettingsSection(
                            title = "主页刷新间隔",
                            subtitle = "每 ${refreshLabel(homeRefreshMinutes)}",
                            backdrop = backdrop,
                            expanded = "home_refresh" in expandedSections,
                            onToggle = { toggleSection("home_refresh") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "后台按设定周期自动刷新主页简报，默认 1 小时；不影响健康、快递、行程、汽车、音乐等数据的单独抓取，也不影响提醒与通知。",
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = HyperBriefColors.TextSecondary,
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    homeRefreshOptions.forEach { minutes ->
                                        val isSelected = minutes == homeRefreshMinutes
                                        Surface(
                                            modifier = Modifier.clickable {
                                                prefs.homeRefreshIntervalMinutes = minutes
                                                homeRefreshMinutes = prefs.homeRefreshIntervalMinutes
                                                AlarmRefreshTrigger.rescheduleHomeRefresh(context)
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isSelected) {
                                                HyperBriefColors.EmeraldGreen.copy(alpha = 0.15f)
                                            } else {
                                                HyperBriefColors.NestedBoxBackground
                                            },
                                        ) {
                                            Text(
                                                text = if (isSelected) "✓ ${refreshLabel(minutes)}" else refreshLabel(minutes),
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                                fontSize = 13.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) HyperBriefColors.EmeraldGreen else HyperBriefColors.TextPrimary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item(key = "schedule") {
                        SettingsSection(
                            title = "简报提醒",
                            subtitle = reminderTimes.joinToString(" / "),
                            backdrop = backdrop,
                            expanded = "schedule" in expandedSections,
                            onToggle = { toggleSection("schedule") },
                        ) {
                            ReminderSettings(
                                times = reminderTimes,
                                backdrop = backdrop,
                                onTimesChange = { times ->
                                    prefs.reminderTimes = times
                                    reminderTimes = prefs.reminderTimes
                                    BriefingScheduler(context).reschedule()
                                },
                            )
                        }
                    }
                    item(key = "briefing_notification") {
                        SettingsSection(
                            title = "简报通知",
                            subtitle = if (briefingNotificationsEnabled) "超级岛提醒已开启" else "超级岛提醒已关闭",
                            backdrop = backdrop,
                            expanded = "briefing_notification" in expandedSections,
                            onToggle = { toggleSection("briefing_notification") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                SettingSwitchRow(
                                    title = "超级岛简报提醒",
                                    subtitle = "简报更新后在超级岛显示，打开简报后清除",
                                    checked = briefingNotificationsEnabled,
                                    onCheckedChange = {
                                        briefingNotificationsEnabled = it
                                        prefs.briefingNotificationsEnabled = it
                                        if (!it) FocusNotificationPublisher(context).cancel()
                                    },
                                )
                                GlassPill(
                                    backdrop = backdrop,
                                    onClick = {
                                        val sent = FocusNotificationPublisher(context).preview()
                                        if (!sent) Toast.makeText(context, "请在系统设置中开启简报通知", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    enabled = briefingNotificationsEnabled,
                                ) {
                                    Text("预览通知", modifier = Modifier.padding(vertical = 4.dp), color = HyperBriefColors.TextPrimary)
                                }
                            }
                        }
                    }
                    item(key = "voice") {
                        SettingsSection(
                            title = "小爱播报音色",
                            subtitle = selectedVoice,
                            backdrop = backdrop,
                            expanded = "voice" in expandedSections,
                            onToggle = { toggleSection("voice") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "优先使用系统离线语音引擎朗读，不可用时回退到超级小爱播报",
                                    fontSize = 13.sp,
                                    color = HyperBriefColors.TextSecondary,
                                )
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    voiceOptions.forEach { voice ->
                                        val isSelected = voice == selectedVoice
                                        Surface(
                                            modifier = Modifier.clickable {
                                                selectedVoice = voice
                                                prefs.voice = voice
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isSelected) {
                                                HyperBriefColors.EmeraldGreen.copy(alpha = 0.15f)
                                            } else {
                                                HyperBriefColors.NestedBoxBackground
                                            },
                                        ) {
                                            Text(
                                                text = if (isSelected) "✓ $voice" else voice,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                                fontSize = 13.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) HyperBriefColors.EmeraldGreen else HyperBriefColors.TextPrimary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                        }
                        SettingsCategory.SYSTEM -> {
                    item(key = "data_permissions") {
                        SettingsSection(
                            title = "数据读取权限",
                            subtitle = "日历 · 健康数据 · 通知使用权",
                            backdrop = backdrop,
                            expanded = "data_permissions" in expandedSections,
                            onToggle = { toggleSection("data_permissions") },
                        ) {
                            DataSourcePermissions(backdrop)
                        }
                    }
                    item(key = "update") {
                        SettingsSection(
                            title = "检查更新",
                            subtitle = "当前版本 ${BuildConfig.VERSION_NAME}",
                            backdrop = backdrop,
                            expanded = "update" in expandedSections,
                            onToggle = { toggleSection("update") },
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    text = "当前版本 ${BuildConfig.VERSION_NAME}，点击检查是否有新版本。发现新版本时会弹窗提醒并打开发布页。",
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = HyperBriefColors.TextSecondary,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    GlassPill(
                                        backdrop = backdrop,
                                        modifier = Modifier.weight(1f),
                                        enabled = !checkingUpdate,
                                        onClick = {
                                            if (!checkingUpdate) {
                                                checkingUpdate = true
                                                scope.launch {
                                                    val result = UpdateChecker.checkLatest(BuildConfig.VERSION_NAME)
                                                    checkingUpdate = false
                                                    updatePreferences.lastCheckedAt = System.currentTimeMillis()
                                                    result.onSuccess { info ->
                                                        if (info != null) {
                                                            updateInfo = info
                                                            showUpdateDialog = true
                                                            updatePreferences.markPrompted(info.versionName)
                                                        } else {
                                                            Toast.makeText(context, "已是最新版本", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }.onFailure {
                                                        Toast.makeText(context, "检查更新失败，请检查网络连接", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }
                                        },
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = if (checkingUpdate) "检查中…" else "检查更新",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = HyperBriefColors.TextPrimary,
                                            )
                                        }
                                    }
                                    GlassPill(
                                        backdrop = backdrop,
                                        modifier = Modifier.weight(1f),
                                        onClick = { openReleasePage(UpdateChecker.RELEASES_PAGE) },
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "打开发布页",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = HyperBriefColors.TextPrimary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                        }
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    UpdateReminderDialog(
        info = updateInfo,
        currentVersion = BuildConfig.VERSION_NAME,
        show = showUpdateDialog,
        onDismiss = { showUpdateDialog = false },
        onOpenUpdate = { openReleasePage(updateInfo?.releaseUrl ?: UpdateChecker.RELEASES_PAGE) },
    )
}

private enum class SettingsCategory(val title: String) {
    ENGINE("智能引擎"),
    SOURCES("数据源"),
    CARDS("卡片显示"),
    REMINDERS("提醒与播报"),
    SYSTEM("权限与更新"),
}

@Composable
private fun SettingsTabBar(
    selected: SettingsCategory,
    onSelect: (SettingsCategory) -> Unit,
) {
    val tabState = rememberLazyListState()
    LaunchedEffect(selected) {
        tabState.animateScrollToItem(selected.ordinal)
    }
    LazyRow(
        state = tabState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(SettingsCategory.entries.size) { index ->
            val category = SettingsCategory.entries[index]
            val active = category == selected
            GlassPill(
                backdrop = null,
                onClick = { onSelect(category) },
                tint = if (active) HyperBriefColors.EmeraldGreen.copy(alpha = 0.18f) else null,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                cornerRadius = 16.dp,
            ) {
                Text(
                    text = category.title,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) HyperBriefColors.EmeraldGreen else HyperBriefColors.TextPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SettingsSection(
    title: String,
    subtitle: String,
    backdrop: top.yukonga.miuix.kmp.blur.Backdrop?,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
        HyperBriefGlassCard(
            backdrop = backdrop,
            contentPadding = PaddingValues(0.dp),
            verticalArrangement = Arrangement.Top,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HyperBriefColors.TextPrimary,
                    )
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = HyperBriefColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = if (expanded) "收起" else "展开",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = HyperBriefColors.EmeraldGreen,
                )
            }
            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    backdrop: top.yukonga.miuix.kmp.blur.Backdrop?,
    content: @Composable () -> Unit,
) {
    Box(modifier = Modifier.padding(horizontal = 8.dp)) {
        HyperBriefGlassCard(
            backdrop = backdrop,
            contentPadding = PaddingValues(16.dp),
        ) {
            content()
        }
    }
}

@Composable
private fun LocalModelSection(
    status: LocalModelSupportStatus,
    enabled: Boolean,
    selectedModel: LocalModelBackend,
    onModelChange: (LocalModelBackend) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val downloadState by LocalModelDownloader.state.collectAsState()
    val runtimeStatus by MnnLocalModel.status.collectAsState()
    val modelInstalled = remember(downloadState.updatedAt) { LocalModelCatalog.isInstalled(context) }
    LaunchedEffect(Unit) {
        MnnLocalModel.bind(context)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "接入本地模型",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = HyperBriefColors.TextPrimary,
                )
                Text(
                    text = if (enabled && status.supported) "${selectedModel.label} · 端侧推理" else "超级小爱 LLM · 云端推理",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (status.supported) HyperBriefColors.EmeraldGreen else HyperBriefColors.TextSecondary,
                )
            }
            Switch(
                checked = enabled && status.supported,
                onCheckedChange = { if (status.supported) onEnabledChange(it) },
                enabled = status.supported,
            )
        }

        Text(
            text = if (status.supported) {
                if (enabled) "在设备上完成简报推荐和排序。关闭后由超级小爱 LLM 联网生成。" else
                    "使用超级小爱联网处理简报候选和推荐偏好，开启后切换到端侧推理。"
            } else {
                "当前设备没有可用的端侧引擎，使用超级小爱联网生成简报。"
            },
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = HyperBriefColors.TextSecondary,
        )

        if (enabled && status.supported) {
            val modelSize = LocalModelCatalog.formatBytes(LocalModelCatalog.primary.estimatedSizeBytes)
            val qwenSubtitle = when {
                downloadState.isActive -> "MNN 本地模型 · 下载中 ${downloadState.progressPercent}%"
                modelInstalled -> "MNN 本地模型 · 已下载 · ${LocalModelCatalog.primary.displayName}"
                else -> "MNN 本地模型 · 未下载（约 $modelSize）"
            }
            ProviderRow(
                title = LocalModelBackend.QWEN.label,
                subtitle = qwenSubtitle,
                selected = selectedModel == LocalModelBackend.QWEN,
                onClick = { onModelChange(LocalModelBackend.QWEN) },
            )
            if (selectedModel == LocalModelBackend.QWEN) {
                if (modelInstalled) {
                    val backendText = when {
                        runtimeStatus.loading -> "正在加载模型…"
                        runtimeStatus.loaded -> runtimeStatus.activeBackendLabel.ifBlank { "已加载" }
                        runtimeStatus.activeBackendLabel.isNotBlank() -> "${runtimeStatus.activeBackendLabel}（上次使用）"
                        else -> "首次分析时自动选择 Hexagon NPU → Vulkan GPU → CPU"
                    }
                    Text(
                        text = "运行位置：$backendText",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (runtimeStatus.loaded) HyperBriefColors.EmeraldGreen else HyperBriefColors.TextSecondary,
                    )
                    runtimeStatus.error?.takeIf { it.isNotBlank() }?.let { error ->
                        Text(
                            text = "模型状态：$error",
                            fontSize = 12.sp,
                            color = HyperBriefColors.RingOrange,
                        )
                    }
                } else if (downloadState.isActive) {
                    Text(
                        text = "正在下载 ${LocalModelCatalog.primary.displayName} · ${downloadState.progressPercent}% · " +
                            "${LocalModelCatalog.formatBytes(downloadState.downloadedBytes)} / " +
                            LocalModelCatalog.formatBytes(downloadState.totalBytes),
                        fontSize = 12.sp,
                        color = HyperBriefColors.TextSecondary,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(HyperBriefColors.TextTertiary.copy(alpha = 0.15f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((downloadState.progressPercent / 100f).coerceIn(0f, 1f))
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(HyperBriefColors.EmeraldGreen),
                        )
                    }
                } else {
                    downloadState.errorMessage?.takeIf { it.isNotBlank() }?.let { error ->
                        Text(
                            text = "下载失败：$error",
                            fontSize = 12.sp,
                            color = HyperBriefColors.RingOrange,
                        )
                    }
                    GlassPill(
                        backdrop = null,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { LocalModelDownloader.start(context) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                        cornerRadius = 14.dp,
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (downloadState.state == io.github.ericfl1998.hyperbrief.data.source.LocalModelDownloadSnapshot.State.FAILED) {
                                    "重新下载模型"
                                } else {
                                    "下载模型（约 $modelSize）"
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HyperBriefColors.TextPrimary,
                            )
                        }
                    }
                }
            }
            if (!io.github.ericfl1998.hyperbrief.BuildConfig.QWEN_ONLY) {
                ProviderRow(
                    title = LocalModelBackend.MIMO.label,
                    subtitle = "小米系统模型，单独使用，不影响本地 Qwen 下载",
                    selected = selectedModel == LocalModelBackend.MIMO,
                    onClick = { onModelChange(LocalModelBackend.MIMO) },
                )
            }
        }
        if (status.managerAction != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = status.packageName.orEmpty(),
                    fontSize = 11.sp,
                    color = HyperBriefColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                GlassPill(
                    backdrop = null,
                    onClick = {
                        if (!LocalModelSupport.openModelManager(context, status)) {
                            Toast.makeText(context, "无法打开本地模型管理页", Toast.LENGTH_SHORT).show()
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                    cornerRadius = 14.dp,
                ) {
                    Text(
                        text = "管理本地模型",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = HyperBriefColors.TextPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = HyperBriefColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .border(
                    width = 2.dp,
                    color = if (selected) HyperBriefColors.EmeraldGreen else HyperBriefColors.TextTertiary.copy(alpha = 0.5f),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(HyperBriefColors.EmeraldGreen, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) HyperBriefColors.TextPrimary else HyperBriefColors.TextTertiary,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = HyperBriefColors.TextSecondary.copy(alpha = if (enabled) 1f else 0.6f),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}
