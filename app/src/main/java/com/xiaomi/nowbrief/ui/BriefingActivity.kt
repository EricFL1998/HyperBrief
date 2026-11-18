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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.xiaomi.nowbrief.data.source.MijiaServiceClient
import com.xiaomi.nowbrief.ui.components.Commute1x1Widget
import com.xiaomi.nowbrief.ui.components.MijiaCompactCard
import com.xiaomi.nowbrief.ui.components.MusicRecommendCard
import com.xiaomi.nowbrief.ui.components.NewsDigestCard
import com.xiaomi.nowbrief.ui.components.RainbowRingsWidget
import com.xiaomi.nowbrief.ui.components.Sleep1x2Widget
import com.xiaomi.nowbrief.ui.components.TravelTicketWidget
import com.xiaomi.nowbrief.ui.components.Weather1x1Widget
import com.xiaomi.nowbrief.ui.components.XiaoAiCapsuleBar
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
 * - LazyColumn 集合全量官方 1:1 小组件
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
fun BriefingScreen() {
    val context = LocalContext.current
    val mijiaClient = remember { MijiaServiceClient(context) }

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
            item {
                XiaoAiCapsuleBar()
            }

            // 2. 活力三环
            item {
                RainbowRingsWidget()
            }

            // 3. 昨夜睡眠
            item {
                Sleep1x2Widget()
            }

            // 4. 早间天气
            item {
                Weather1x1Widget()
            }

            // 5. 通勤路况
            item {
                Commute1x1Widget()
            }

            // 6. 差旅出行 (高铁 14B / 航班 B26)
            item {
                TravelTicketWidget()
            }

            // 7. 米家快捷建议卡片
            item {
                MijiaCompactCard(
                    onExecute = {
                        mijiaClient.setDeviceOn("living_room_pc", false)
                    }
                )
            }

            // 8. 晨间心境音乐
            item {
                MusicRecommendCard()
            }

            // 9. 早间要闻精选
            item {
                NewsDigestCard()
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }

        // 偏好设置抽屉
        SettingsBottomSheet(
            visible = showSettings,
            onDismissRequest = { showSettings = false }
        )
    }
}
