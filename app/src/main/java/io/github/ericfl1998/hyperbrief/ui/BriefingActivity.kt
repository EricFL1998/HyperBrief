package io.github.ericfl1998.hyperbrief.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import kotlinx.coroutines.launch
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import io.github.ericfl1998.hyperbrief.data.model.*
import io.github.ericfl1998.hyperbrief.BuildConfig
import io.github.ericfl1998.hyperbrief.data.source.AlarmRefreshTrigger
import io.github.ericfl1998.hyperbrief.data.source.BriefingForegroundState
import io.github.ericfl1998.hyperbrief.data.source.BriefingScheduler
import io.github.ericfl1998.hyperbrief.data.source.FocusNotificationPublisher
import io.github.ericfl1998.hyperbrief.data.source.LocalTtsBridge
import io.github.ericfl1998.hyperbrief.data.source.MijiaDeviceCache
import io.github.ericfl1998.hyperbrief.data.source.MijiaServiceClient
import io.github.ericfl1998.hyperbrief.data.source.UpdateChecker
import io.github.ericfl1998.hyperbrief.data.source.UpdateInfo
import io.github.ericfl1998.hyperbrief.data.source.UpdatePreferences
import io.github.ericfl1998.hyperbrief.data.source.XiaoAiTtsBridge
import io.github.ericfl1998.hyperbrief.ui.components.*
import io.github.ericfl1998.hyperbrief.ui.settings.SettingsActivity
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefDimensions
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefTheme
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.symbol.toImageVector

/**
 * 三星 Now brief 全屏布局：
 * - 滚动内容顶部是 32dp 四角星 + 34sp 问候语 + 18sp 副标题
 * - 右上角悬浮玻璃设置按钮（对应 APK 的 FloatingToolbarLayout）
 * - 卡片列表水平留白 8dp、卡片间距 8dp
 * - 所有卡片、胶囊与抽屉均使用 Miuix glass 材质
 */
class BriefingActivity : ComponentActivity() {
    companion object {
        private val lockScreenOpEnsured = java.util.concurrent.atomic.AtomicBoolean(false)
    }

    private var lockScreenSession = false
    private var userUnlockedDuringSession = false
    private var sessionReceiverRegistered = false
    private val sessionHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val finishOverlayTask = Runnable {
        if (lockScreenSession && !userUnlockedDuringSession && !isFinishing && !isDestroyed) {
            setKeyguardOverlayState(false)
            finishAndRemoveTask()
        }
    }
    private val sessionReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_USER_PRESENT -> {
                    if (lockScreenSession) {
                        userUnlockedDuringSession = true
                        lockScreenSession = false
                        setShowWhenLocked(false)
                        setTurnScreenOn(false)
                    }
                    setKeyguardOverlayState(false)
                    sessionHandler.removeCallbacks(finishOverlayTask)
                }
                Intent.ACTION_SCREEN_OFF -> {
                    if (lockScreenSession && !userUnlockedDuringSession) {
                        sessionHandler.removeCallbacks(finishOverlayTask)
                        sessionHandler.postDelayed(finishOverlayTask, 600L)
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        FocusNotificationPublisher(this).onBriefingOpened()
    }

    override fun onStop() {
        FocusNotificationPublisher(this).onBriefingClosed()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyLockScreenMode(intent)
        FocusNotificationPublisher(this).cancel()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyLockScreenMode(intent)
        registerSessionReceiver()
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (lockScreenSession && !userUnlockedDuringSession) {
                    setKeyguardOverlayState(false)
                    finishAndRemoveTask()
                } else {
                    finish()
                }
            }
        })
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        BriefingScheduler(this).reschedule()
        val preferences = io.github.ericfl1998.hyperbrief.data.source.BriefingPreferences(this)
        if (preferences.rootGranted && lockScreenOpEnsured.compareAndSet(false, true)) {
            Thread({
                io.github.ericfl1998.hyperbrief.data.source.RootAccess.ensureLockScreenDisplay(applicationContext)
            }, "HyperBrief-LockScreenOp").apply { isDaemon = true }.start()
        }
        setContent {
            val navigationOwner = rememberNavigationEventDispatcherOwner(parent = null)
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides navigationOwner) {
                HyperBriefTheme {
                    var showOnboarding by remember { mutableStateOf(!preferences.onboardingCompleted) }
                    if (showOnboarding) {
                        OnboardingScreen(onFinish = {
                            preferences.onboardingCompleted = true
                            showOnboarding = false
                        })
                    } else {
                        BriefingScreen()
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        sessionHandler.removeCallbacks(finishOverlayTask)
        setKeyguardOverlayState(false)
        if (sessionReceiverRegistered) {
            runCatching { unregisterReceiver(sessionReceiver) }
            sessionReceiverRegistered = false
        }
        super.onDestroy()
    }

    private fun applyLockScreenMode(source: Intent?) {
        val fromKeyguardShortcut = source?.getBooleanExtra("from_keyguard_shortcut", false) == true
        val keyguardLocked = runCatching {
            getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true
        }.getOrDefault(false)
        val overLockScreen = fromKeyguardShortcut || keyguardLocked
        lockScreenSession = overLockScreen
        userUnlockedDuringSession = false
        setShowWhenLocked(overLockScreen)
        setTurnScreenOn(overLockScreen)
        setKeyguardOverlayState(overLockScreen)
    }

    private fun setKeyguardOverlayState(active: Boolean) {
        runCatching {
            sendBroadcast(
                Intent(io.github.ericfl1998.hyperbrief.data.source.KeyguardOverlayContract.ACTION_STATE_CHANGED)
                    .setPackage(io.github.ericfl1998.hyperbrief.data.source.KeyguardOverlayContract.SYSTEMUI_PACKAGE)
                    .putExtra(io.github.ericfl1998.hyperbrief.data.source.KeyguardOverlayContract.EXTRA_ACTIVE, active)
            )
        }
    }

    private fun registerSessionReceiver() {
        if (sessionReceiverRegistered) return
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            sessionReceiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        sessionReceiverRegistered = true
    }

}

@Composable
fun BriefingScreen(
    viewModel: BriefingViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val backdrop = rememberLayerBackdrop()
    val mijiaClient = remember { MijiaServiceClient(context) }
    val deviceCache = remember { MijiaDeviceCache(context) }
    val ttsBridge = remember { XiaoAiTtsBridge(context) }
    val localTtsBridge = remember { LocalTtsBridge(context) }
    var isSpeaking by remember { mutableStateOf(false) }
    val lifecycleOwner = context as? LifecycleOwner
    val listState = rememberLazyListState()
    var pullOffset by remember { mutableFloatStateOf(0f) }
    var pullRefreshing by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val refreshThreshold = with(density) { 64.dp.toPx() }
    val maxPull = with(density) { 112.dp.toPx() }

    val updatePreferences = remember { UpdatePreferences(context) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        if (!updatePreferences.shouldAutoCheck(now)) return@LaunchedEffect
        updatePreferences.lastCheckedAt = now
        UpdateChecker.checkLatest().onSuccess { info ->
            if (info != null && updatePreferences.shouldShowReminder(info, now)) {
                updateInfo = info
                showUpdateDialog = true
                updatePreferences.markPrompted(info.versionName, now)
            }
        }
    }

    LaunchedEffect(uiState.isLoading) {
        if (!uiState.isLoading) {
            pullRefreshing = false
            pullOffset = 0f
        }
    }

    val pullConnection = remember(viewModel, listState, refreshThreshold, maxPull) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
                if (source == NestedScrollSource.UserInput && atTop && available.y > 0f && !pullRefreshing) {
                    pullOffset = (pullOffset + available.y * 0.5f).coerceAtMost(maxPull)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f && pullOffset > 0f) {
                    val consumed = available.y.coerceIn(-pullOffset, 0f)
                    pullOffset += consumed
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pullOffset >= refreshThreshold && !pullRefreshing) {
                    pullRefreshing = true
                    pullOffset = refreshThreshold
                    viewModel.forceRefresh()
                    return Velocity(0f, available.y)
                }
                pullOffset = 0f
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(listState.isScrollInProgress, pullRefreshing) {
        if (!listState.isScrollInProgress && !pullRefreshing && pullOffset > 0f) {
            if (pullOffset >= refreshThreshold) {
                pullRefreshing = true
                viewModel.forceRefresh()
            } else {
                pullOffset = 0f
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val owner = lifecycleOwner ?: return@DisposableEffect onDispose {}
        viewModel.setScreenForeground(true)
        BriefingForegroundState.isForeground = true
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.setScreenForeground(true)
                    BriefingForegroundState.isForeground = true
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    viewModel.setScreenForeground(false)
                    BriefingForegroundState.isForeground = false
                    // 离开前台后再在后台刷新，前台期间保持内容不变。
                    AlarmRefreshTrigger.request(context, notify = false)
                }
                else -> {}
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            viewModel.setScreenForeground(false)
            BriefingForegroundState.isForeground = false
            localTtsBridge.shutdown()
        }
    }

    LaunchedEffect(isSpeaking) {
        if (isSpeaking) {
            kotlinx.coroutines.delay(20_000)
            isSpeaking = false
        }
    }

    val onCardClick: (BriefingCard) -> Unit = { card ->
        val opened = when (card) {
            is MeetingCard -> AppNavigator.openCalendar(
                context,
                card.startTime,
                AppNavigator.parseMeetingEventId(card.id)
            )
            is RainbowCard -> AppNavigator.openHealth(context, card.provider, HealthPage.ACTIVITY)
            is SleepCard -> AppNavigator.openHealth(context, card.provider, HealthPage.SLEEP)
            is WeatherCard -> AppNavigator.openWeather(context, card.data.city)
            is WeatherAlertCard -> AppNavigator.openWeather(context, card.data.city)
            is DestinationWeatherCard -> AppNavigator.openWeather(context, card.destination)
            is CommuteCard -> {
                val destination = card.data.routeName.substringAfter("→", "").trim()
                    .ifBlank { card.purpose.removePrefix("前往") }
                AppNavigator.openAmap(context, destination)
            }
            is TrainCard, is FlightCard -> AppNavigator.openTravel(context)
            is MijiaCard, is MijiaAbnormalCard -> AppNavigator.openMijia(context)
            is MusicCard -> AppNavigator.openMusic(context, card.data.provider)
            is NewsCard -> card.data.items.firstOrNull()?.url
                ?.takeIf { it.startsWith("https://") }
                ?.let { AppNavigator.openWeb(context, it) } == true
            is ExpressCard -> AppNavigator.openExpress(context)
            is CarCard -> if (card.climate != null) {
                AppNavigator.openCarClimate(context, card.provider)
            } else {
                AppNavigator.openCar(context, card.provider)
            }
        }
        if (!opened) Toast.makeText(context, "未安装对应的应用", Toast.LENGTH_SHORT).show()
    }

    val mijiaScope = androidx.compose.runtime.rememberCoroutineScope()
    DisposableEffect(Unit) {
        mijiaClient.bindService {
            mijiaScope.launch {
                mijiaClient.getDeviceList()?.let {
                    if (deviceCache.read() != it || !deviceCache.canExecute()) {
                        deviceCache.save(it)
                        io.github.ericfl1998.hyperbrief.data.source.AlarmRefreshTrigger.request(context, notify = false)
                    }
                }
            }
        }
        onDispose {
            mijiaClient.unbindService()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BriefingBackground(
            backdrop = backdrop,
            timeSlot = uiState.timeSlot,
            modifier = Modifier.matchParentSize(),
        )

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val cardRows = remember(uiState.cards) { groupCardsForLayout(uiState.cards) }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .nestedScroll(pullConnection),
                    contentPadding = PaddingValues(bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                ) {
                    item(key = "greeting") {
                        GreetingHeader()
                    }

                    item(key = "xiaoai_capsule") {
                        Box(
                            modifier = Modifier.padding(
                                horizontal = HyperBriefDimensions.CardHorizontalMargin,
                                vertical = HyperBriefDimensions.CardVerticalGap,
                            )
                        ) {
                            XiaoAiCapsuleBar(
                                speechText = uiState.speechText,
                                assistantName = "简报播报",
                                isMuted = uiState.voiceMuted,
                                isSpeaking = isSpeaking,
                                backdrop = backdrop,
                                onMuteToggle = { muted ->
                                    viewModel.setVoiceMuted(muted)
                                    if (muted) {
                                        ttsBridge.stop()
                                        localTtsBridge.stop()
                                        isSpeaking = false
                                    }
                                },
                                onPlayToggle = {
                                    if (isSpeaking) {
                                        ttsBridge.stop()
                                        localTtsBridge.stop()
                                        isSpeaking = false
                                    } else if (!uiState.voiceMuted) {
                                        val text = uiState.speechText
                                        val voice = viewModel.voice()
                                        val started = localTtsBridge.speak(text) {
                                            isSpeaking = ttsBridge.speak(text, voice)
                                        }
                                        if (started) isSpeaking = true
                                    }
                                }
                            )
                        }
                    }

                    if (!uiState.isLoading && uiState.cards.isEmpty()) {
                        item(key = "empty_state") {
                            Box(
                                modifier = Modifier.padding(
                                    horizontal = HyperBriefDimensions.CardHorizontalMargin,
                                    vertical = HyperBriefDimensions.CardVerticalGap,
                                )
                            ) {
                                EmptyBriefingCard(backdrop = backdrop)
                            }
                        }
                    }

                    items(
                        items = cardRows,
                        key = { row -> row.joinToString("|") { it.id } }
                    ) { row ->
                        Box(
                            modifier = Modifier.padding(
                                start = HyperBriefDimensions.CardHorizontalMargin,
                                end = HyperBriefDimensions.CardHorizontalMargin,
                                top = HyperBriefDimensions.CardVerticalGap,
                            )
                        ) {
                            if (row.size == 2) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(HyperBriefDimensions.CardVerticalGap),
                                ) {
                                    row.forEach { compactCard ->
                                        Box(modifier = Modifier.weight(1f)) {
                                            CompactCardWidget(
                                                card = compactCard,
                                                backdrop = backdrop,
                                                onClick = { onCardClick(compactCard) },
                                            )
                                        }
                                    }
                                }
                            } else {
                                val card = row.first()
                                val click = { onCardClick(card) }
                                when (card) {
                                    is MeetingCard -> MeetingCardWidget(card = card, backdrop = backdrop, onClick = click)
                                    is RainbowCard -> HealthActivityCard(card = card, backdrop = backdrop, onClick = click)
                                    is SleepCard -> HealthSleepCard(card = card, backdrop = backdrop, onClick = click)
                                    is WeatherCard -> Weather1x1Widget(data = card.data, backdrop = backdrop, onClick = click)
                                    is WeatherAlertCard -> WeatherAlertCardWidget(card = card, backdrop = backdrop, onClick = click)
                                    is DestinationWeatherCard -> DestinationWeatherCardWidget(card = card, backdrop = backdrop, onClick = click)
                                    is CommuteCard -> Commute1x1Widget(
                                        data = card.data,
                                        backdrop = backdrop,
                                        title = card.purpose.ifBlank { "通勤路况" },
                                        onClick = click,
                                    )
                                    is TrainCard, is FlightCard -> TravelTicketWidget(card = card, backdrop = backdrop, onClick = click)
                                    is MijiaCard -> MijiaCompactCard(
                                        data = card.data,
                                        backdrop = backdrop,
                                        onClick = click,
                                        onExecute = {
                                            if (!card.data.isExecutable) {
                                                false
                                            } else {
                                                if (!mijiaClient.isServiceConnected()) {
                                                    mijiaClient.bindService()
                                                }
                                                mijiaClient.setDeviceOn(card.data.deviceId, card.data.targetState)
                                            }
                                        }
                                    )
                                    is MijiaAbnormalCard -> MijiaAbnormalCardWidget(
                                        card = card,
                                        backdrop = backdrop,
                                        onClick = click,
                                    )
                                    is MusicCard -> MusicRecommendCard(data = card.data, backdrop = backdrop, recommendations = card.recommendations, onClick = click)
                                    is NewsCard -> NewsDigestCard(card = card, backdrop = backdrop, onClick = click)
                                    is ExpressCard -> ExpressCardWidget(card = card, backdrop = backdrop, onClick = click)
                                    is CarCard -> CarCardWidget(card = card, backdrop = backdrop, onClick = click)
                                }
                            }
                        }
                    }
                }

                if (pullOffset > 1f || pullRefreshing) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(top = 6.dp)
                            .graphicsLayer {
                                translationY = pullOffset * 0.5f
                                alpha = if (pullRefreshing) 1f else (pullOffset / refreshThreshold).coerceIn(0f, 1f)
                            }
                    ) {
                        GlassPill(
                            backdrop = backdrop,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = if (pullRefreshing) {
                                    "正在刷新…"
                                } else if (pullOffset >= refreshThreshold) {
                                    "松开刷新"
                                } else {
                                    "下拉刷新"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = HyperBriefColors.TextPrimary,
                            )
                        }
                    }
                }

                // 对应三星 APK 右上角悬浮工具按钮
                GlassIconButton(
                    onClick = {
                        context.startActivity(Intent(context, SettingsActivity::class.java))
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 12.dp, end = 12.dp),
                    backdrop = backdrop,
                ) {
                    Icon(
                        imageVector = MiuixIcons.Symbol.Settings.toImageVector(),
                        contentDescription = "设置",
                        tint = HyperBriefColors.TextPrimary,
                    )
                }

            }
        }
    }

    UpdateReminderDialog(
        info = updateInfo,
        currentVersion = BuildConfig.VERSION_NAME,
        show = showUpdateDialog,
        onDismiss = { showUpdateDialog = false },
        onOpenUpdate = {
            val url = updateInfo?.releaseUrl ?: UpdateChecker.RELEASES_PAGE
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        },
    )
}

@Composable
private fun GreetingHeader() {
    val hour = remember { java.time.LocalTime.now().hour }
    val title = io.github.ericfl1998.hyperbrief.engine.GreetingClock.greeting(hour)
    val subtitle = io.github.ericfl1998.hyperbrief.engine.GreetingClock.subtitle(hour)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = HyperBriefDimensions.HeaderHorizontalPadding,
                end = HyperBriefDimensions.HeaderHorizontalPadding + 40.dp,
                top = HyperBriefDimensions.HeaderTopPadding,
                bottom = 4.dp,
            )
    ) {
        SparkleGlyph(modifier = Modifier.size(32.dp))
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            fontWeight = FontWeight.SemiBold,
            color = HyperBriefColors.TextPrimary,
        )
        Text(
            text = subtitle,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Normal,
            color = HyperBriefColors.TextSecondary,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun EmptyBriefingCard(backdrop: top.yukonga.miuix.kmp.blur.Backdrop?) {
    HyperBriefGlassCard(
        backdrop = backdrop,
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "暂无可展示的数据",
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = HyperBriefColors.TextPrimary,
        )
        Text(
            text = "开启通知使用权可读取小爱建议与米家提醒；授予日历权限可显示日程；" +
                "健康与行程需要读取本机官方数据。",
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = HyperBriefColors.TextSecondary,
        )
    }
}
