package com.xiaomi.nowbrief.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.xiaomi.nowbrief.data.model.*
import com.xiaomi.nowbrief.data.source.MijiaServiceClient
import com.xiaomi.nowbrief.ui.components.*
import com.xiaomi.nowbrief.ui.settings.SettingsBottomSheet
import com.xiaomi.nowbrief.ui.theme.NowBriefTheme
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Settings

/**
 * 官方 1:1 全屏沉浸式今日简报主界面 (BriefingActivity)
 * - 继承 ComponentActivity，采用 Miuix Theme
 * - 顶部 TopAppBar 呈现「今日简报」与右上角设置齿轮按钮 (无多余手动刷新按钮)
 * - LazyColumn 依据 ProximityRankingEngine 动态排序渲染官方 1:1 小组件
 * - 0ms 闪电预排缓存直出 + 偏好开关实时响应
 * - 包含 SettingsBottomSheet 设置抽屉
 */
class BriefingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
    val mijiaClient = remember { MijiaServiceClient(context) }
    val uiState by viewModel.uiState.collectAsState()

    DisposableEffect(Unit) {
        mijiaClient.bindService()
        onDispose {
            mijiaClient.unbindService()
        }
    }

    var showSettings by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = "今日简报",
                actions = {
                    IconButton(
                        onClick = { showSettings = true }
                    ) {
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

            // 1. 小爱静音胶囊
            item(key = "xiaoai_capsule") {
                XiaoAiCapsuleBar(speechText = uiState.speechText)
            }

            // 2. 依据 ProximityRankingEngine 排序结果渲染全量卡片
            items(
                items = uiState.cards,
                key = { it.id }
            ) { card ->
                when (card) {
                    is RainbowCard -> RainbowRingsWidget(data = card.data)
                    is SleepCard -> Sleep1x2Widget(data = card.data)
                    is WeatherCard -> Weather1x1Widget(data = card.data)
                    is CommuteCard -> Commute1x1Widget(data = card.data)
                    is TrainCard -> TravelTicketWidget(card = card)
                    is FlightCard -> TravelTicketWidget(card = card)
                    is MijiaCard -> MijiaCompactCard(
                        data = card.data,
                        onExecute = {
                            mijiaClient.setDeviceOn(card.data.deviceId, card.data.targetState)
                        }
                    )
                    is MusicCard -> MusicRecommendCard(data = card.data)
                    is NewsCard -> NewsDigestCard(card = card)
                    else -> Unit
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }

        // 偏好设置抽屉
        SettingsBottomSheet(
            visible = showSettings,
            onDismissRequest = { showSettings = false },
            onCardVisibilityChanged = { cardType, visible ->
                viewModel.toggleCardVisibility(cardType, visible)
            }
        )
    }
}
