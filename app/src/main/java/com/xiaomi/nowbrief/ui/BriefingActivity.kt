package com.xiaomi.nowbrief.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xiaomi.nowbrief.data.model.*
import com.xiaomi.nowbrief.data.source.BriefingScheduler
import com.xiaomi.nowbrief.data.source.MijiaDeviceCache
import com.xiaomi.nowbrief.data.source.MijiaServiceClient
import com.xiaomi.nowbrief.data.source.SpeechPlayer
import com.xiaomi.nowbrief.ui.components.*
import com.xiaomi.nowbrief.ui.settings.SettingsBottomSheet
import com.xiaomi.nowbrief.ui.theme.NowBriefColors
import com.xiaomi.nowbrief.ui.theme.NowBriefTheme
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Settings

/**
 * 官方 1:1 全屏沉浸式今日简报（BriefingActivity）
 * - 顶部 TopAppBar：标题 + 右上角设置齿轮（无刷新按钮）
 * - 小爱胶囊：静音键 + 点击播报（系统 TTS，LSPosed 可接管小爱音色）
 * - LazyColumn 按 ProximityRankingEngine 的排序结果渲染
 * - 示例数据会在标题下方明确标注，避免把演示值当实时事实
 */
class BriefingActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        BriefingScheduler(this).reschedule()
        setContent {
            NowBriefTheme {
                BriefingScreen()
            }
        }
    }
}

@Composable
fun BriefingScreen(
    viewModel: BriefingViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val mijiaClient = remember { MijiaServiceClient(context) }
    val deviceCache = remember { MijiaDeviceCache(context) }
    val speechPlayer = remember { SpeechPlayer(context) }
    var isSpeaking by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        mijiaClient.bindService { service ->
            runCatching { service.deviceList }.getOrNull()?.let { deviceCache.save(it) }
        }
        onDispose {
            speechPlayer.shutdown()
            mijiaClient.unbindService()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "今日简报",
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            imageVector = MiuixIcons.Settings,
                            contentDescription = "设置"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            if (uiState.isLoading) {
                item(key = "loading_badge") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = NowBriefColors.NestedBoxBackground
                    ) {
                        Text(
                            text = "正在更新今日简报…",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            fontSize = 12.sp,
                            color = NowBriefColors.TextSecondary
                        )
                    }
                }
            }

            if (uiState.isSampleData) {
                item(key = "sample_badge") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = NowBriefColors.RingOrange.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "示例数据 · 尚未读取到本机健康/天气/行程信息",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            fontSize = 12.sp,
                            color = NowBriefColors.RingOrange
                        )
                    }
                }
            }

            item(key = "xiaoai_capsule") {
                XiaoAiCapsuleBar(
                    speechText = uiState.speechText,
                    isMuted = uiState.voiceMuted,
                    isSpeaking = isSpeaking,
                    onMuteToggle = { muted ->
                        viewModel.setVoiceMuted(muted)
                        if (muted) {
                            speechPlayer.stop()
                            isSpeaking = false
                        }
                    },
                    onPlayToggle = {
                        if (isSpeaking) {
                            speechPlayer.stop()
                            isSpeaking = false
                        } else if (!uiState.voiceMuted) {
                            speechPlayer.speak(uiState.speechText, viewModel.voice())
                            isSpeaking = true
                        }
                    }
                )
            }

            items(
                items = uiState.cards,
                key = { it.id }
            ) { card ->
                when (card) {
                    is MeetingCard -> MeetingCardWidget(card)
                    is RainbowCard -> RainbowRingsWidget(data = card.data)
                    is SleepCard -> Sleep1x2Widget(data = card.data)
                    is WeatherCard -> Weather1x1Widget(data = card.data)
                    is CommuteCard -> Commute1x1Widget(data = card.data)
                    is TrainCard, is FlightCard -> TravelTicketWidget(card = card)
                    is MijiaCard -> MijiaCompactCard(
                        data = card.data,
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
                    is MusicCard -> MusicRecommendCard(data = card.data)
                    is NewsCard -> NewsDigestCard(card = card)
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }

        SettingsBottomSheet(
            visible = showSettings,
            onDismissRequest = { showSettings = false },
            onCardVisibilityChanged = { cardType, visible ->
                viewModel.toggleCardVisibility(cardType, visible)
            }
        )
    }
}
