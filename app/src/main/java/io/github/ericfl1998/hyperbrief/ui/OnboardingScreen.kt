package io.github.ericfl1998.hyperbrief.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import io.github.ericfl1998.hyperbrief.data.source.BriefingPreferences
import io.github.ericfl1998.hyperbrief.data.source.HealthConnectReader
import io.github.ericfl1998.hyperbrief.data.source.RootAccess
import io.github.ericfl1998.hyperbrief.engine.TimeSlotManager
import io.github.ericfl1998.hyperbrief.ui.components.BriefingBackground
import io.github.ericfl1998.hyperbrief.ui.components.GlassPill
import io.github.ericfl1998.hyperbrief.ui.components.HyperBriefGlassCard
import io.github.ericfl1998.hyperbrief.ui.components.SparkleGlyph
import io.github.ericfl1998.hyperbrief.ui.theme.HyperBriefColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

private const val ONBOARDING_PAGE_COUNT = 6

/**
 * 首次启动的多页欢迎引导：欢迎 → 智能编排 → 生活互联 → 权限。
 */
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val backdrop = rememberLayerBackdrop()
    val timeSlot = remember { TimeSlotManager().getCurrentTimeSlot() }
    val pagerState = rememberPagerState(pageCount = { ONBOARDING_PAGE_COUNT })
    val scope = rememberCoroutineScope()
    val prefs = remember { BriefingPreferences(context) }
    var revision by remember { mutableIntStateOf(0) }
    var rootGranted by remember { mutableStateOf(prefs.rootGranted) }
    var rootRequesting by remember { mutableStateOf(false) }
    val requestRoot: () -> Unit = {
        if (!rootRequesting) {
            scope.launch {
                rootRequesting = true
                val granted = withContext(Dispatchers.IO) { RootAccess.request(context) }
                rootRequesting = false
                rootGranted = granted
            }
        }
    }

    val owner = context as? LifecycleOwner
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) revision++ }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }

    val notificationGranted = remember(revision) {
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val calendarGranted = remember(revision) {
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED
    }
    val locationGranted = remember(revision) {
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    val healthGrantedCount = remember(revision) {
        HealthConnectReader.permissions.count { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    }
    val healthApplicable = Build.VERSION.SDK_INT >= 34
    val healthGranted = !healthApplicable || healthGrantedCount == HealthConnectReader.permissions.size
    val listenerGranted = remember(revision) {
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
    }
    val batteryManager = remember { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }
    val batteryUnrestricted = remember(revision) {
        batteryManager?.isIgnoringBatteryOptimizations(context.packageName) == true
    }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { revision++ }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { revision++ }
    val calendarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { revision++ }
    val healthLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { revision++ }

    Box(modifier = Modifier.fillMaxSize()) {
        BriefingBackground(
            backdrop = backdrop,
            timeSlot = timeSlot,
            modifier = Modifier.matchParentSize(),
        )

        Column(modifier = Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) { page ->
                when (page) {
                    0 -> WelcomePage(backdrop)
                    1 -> FeaturePage(
                        backdrop = backdrop,
                        eyebrow = "01 · AI 智能编排",
                        title = "此刻最重要的事，由 AI 排好",
                        subtitle = "决策引擎按时段、出行、居家、天气、座舱与健康信号，动态组合出今天的简报顺序。",
                        features = listOf(
                            "先看什么由场景决定" to "快出门时天气与通勤提前；到家后有待取快递时把快递顶上来；异常天气、安全告警优先展示",
                            "本地模型 / 超级小爱" to "内置 Qwen3.5 2B 本地模型，支持 MiMo 3B 与超级小爱云端自由切换，离线也能完成推理",
                            "越用越懂你的偏好" to "点赞点踩、播放和阅读反馈每晚汇总为长期画像，跨模型共享，不会因为换模型重新开始",
                        ),
                        footnote = "模型、偏好画像与简报缓存都保存在本机，不上传云端。",
                    )
                    2 -> FeaturePage(
                        backdrop = backdrop,
                        eyebrow = "02 · 出行与座舱",
                        title = "从出门到上车，都替你算好",
                        subtitle = "把日程、行程、实时路况和车辆状态串成一条完整的出行链路。",
                        features = listOf(
                            "智能通勤与出发时间" to "结合高德实时路况与日程 / 火车 / 航班，算出从家出发的合适时间；赶车时把通勤卡排第一",
                            "行程与目的地天气" to "火车、航班保留检票口 / 登机口与建议出发时间，自动补充目的地天气和穿衣建议",
                            "多品牌车辆支持" to "小米汽车、比亚迪王朝、My BMW、理想汽车、小鹏汽车：电量、续航、充电、胎压、车内温度与用车建议",
                        ),
                        footnote = "汽车数据优先通过 root 读取本地缓存，不向加固车厂 App 注入 Hook。",
                        permissions = {
                            OnboardingPermissionRow(
                                title = "位置",
                                subtitle = if (locationGranted) "已授权 · 用于获取当前位置和当地天气"
                                else "用于获取当前位置、当地天气与通勤建议",
                                granted = locationGranted,
                                backdrop = backdrop,
                                onAction = {
                                    locationLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                },
                            )
                            OnboardingPermissionRow(
                                title = "日程",
                                subtitle = if (calendarGranted) "已授权 · 读取系统日历" else "用于展示即将到来的日程与出发建议",
                                granted = calendarGranted,
                                backdrop = backdrop,
                                onAction = { calendarLauncher.launch(Manifest.permission.READ_CALENDAR) },
                            )
                            OnboardingPermissionRow(
                                title = "Root 权限",
                                subtitle = when {
                                    rootGranted -> "已授权 · 读取小米汽车 / 比亚迪 / My BMW / 理想 / 小鹏车辆数据"
                                    rootRequesting -> "等待 Root 授权…"
                                    else -> "用于读取汽车 App 的车辆、胎压数据，并支持定时唤醒刷新"
                                },
                                granted = rootGranted,
                                backdrop = backdrop,
                                onAction = requestRoot,
                            )
                        },
                    )
                    3 -> FeaturePage(
                        backdrop = backdrop,
                        eyebrow = "03 · 健康与生活",
                        title = "生活里的信息，一屏串起来",
                        subtitle = "健康、音乐、新闻、快递与智能家居，都整理成简洁的玻璃卡片。",
                        features = listOf(
                            "健康与睡眠" to "支持小米运动健康、三星健康、OPPO 健康、vivo 健康，包含步数、热量、睡眠分期与运动记录",
                            "音乐与新闻" to "QQ 音乐 / 网易云 / 酷狗 / 汽水音乐与多源新闻，结合压力与偏好推荐，点赞点踩实时反馈",
                            "定位天气与预警" to "使用定位获取当前城市天气，异常天气自动生成预警卡片",
                            "快递与米家" to "只展示未取快递；米家设备离线、低电量、故障、漏水等异常自动提醒",
                        ),
                        permissions = {
                            if (healthApplicable) {
                                OnboardingPermissionRow(
                                    title = "健康数据",
                                    subtitle = if (healthGranted) "已授权 · 步数、热量、睡眠分期与运动"
                                    else "通过 Health Connect 读取 $healthGrantedCount/${HealthConnectReader.permissions.size} 项",
                                    granted = healthGranted,
                                    backdrop = backdrop,
                                    onAction = { healthLauncher.launch(HealthConnectReader.permissions) },
                                )
                            }
                            OnboardingPermissionRow(
                                title = "通知使用权",
                                subtitle = if (listenerGranted) "已授权 · 小爱建议、快递、音乐与米家提醒"
                                else "用于读取小爱建议、快递物流、音乐和米家建议",
                                granted = listenerGranted,
                                backdrop = backdrop,
                                onAction = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                            )
                        },
                    )
                    4 -> FeaturePage(
                        backdrop = backdrop,
                        eyebrow = "04 · 通知与桌面",
                        title = "重要的事，在合适的时间出现",
                        subtitle = "从超级岛通知到桌面小组件，随时查看简报，也可以锁屏直达。",
                        features = listOf(
                            "小米超级岛通知" to "简报内容直接进入超级通知，单行摘要不截断，支持朗读与「正在朗读」状态切换",
                            "桌面小组件" to "2×2 / 4×2 / 4×4 三套玻璃组件、应用快捷方式与控制中心快捷开关",
                            "锁屏直达与定时刷新" to "锁屏无需解锁即可打开简报；后台定时刷新，并定时唤醒汽车 App 更新数据后自动关闭",
                        ),
                        permissions = {
                            OnboardingPermissionRow(
                                title = "通知",
                                subtitle = if (notificationGranted) "已授权 · 简报与出发提醒" else "用于发送简报与智能提醒",
                                granted = notificationGranted,
                                backdrop = backdrop,
                                onAction = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            )
                            OnboardingPermissionRow(
                                title = "后台保活",
                                subtitle = if (batteryUnrestricted) "已设为不限制 · 后台定时刷新"
                                else "将电池策略设为不限制，避免简报被系统清理",
                                granted = batteryUnrestricted,
                                backdrop = backdrop,
                                onAction = { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
                            )
                        },
                    )
                    5 -> ReadyPage(backdrop)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(ONBOARDING_PAGE_COUNT) { index ->
                        val selected = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (selected) 18.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) HyperBriefColors.EmeraldGreen
                                    else HyperBriefColors.TextTertiary.copy(alpha = 0.35f)
                                ),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pagerState.currentPage > 0) {
                        GlassPill(
                            backdrop = backdrop,
                            onClick = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = "上一步",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = HyperBriefColors.TextSecondary,
                            )
                        }
                    }
                    if (pagerState.currentPage < ONBOARDING_PAGE_COUNT - 1) {
                        GlassPill(
                            backdrop = backdrop,
                            onClick = onFinish,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = "跳过",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = HyperBriefColors.TextSecondary,
                            )
                        }
                        GlassPill(
                            backdrop = backdrop,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            },
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            tint = HyperBriefColors.EmeraldGreen.copy(alpha = 0.18f),
                        ) {
                            Text(
                                text = "下一步",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HyperBriefColors.TextPrimary,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        GlassPill(
                            backdrop = backdrop,
                            modifier = Modifier.weight(1f),
                            onClick = onFinish,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            tint = HyperBriefColors.EmeraldGreen.copy(alpha = 0.18f),
                        ) {
                            Text(
                                text = "开始使用",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = HyperBriefColors.TextPrimary,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingPageContainer(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 18.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}

@Composable
private fun WelcomePage(backdrop: Backdrop?) {
    OnboardingPageContainer {
        Spacer(modifier = Modifier.height(10.dp))
        SparkleGlyph(modifier = Modifier.size(60.dp))
        Text(
            text = "HyperBrief",
            fontSize = 36.sp,
            lineHeight = 40.sp,
            fontWeight = FontWeight.SemiBold,
            color = HyperBriefColors.TextPrimary,
        )
        Text(
            text = "重要的事，在合适的时间出现",
            fontSize = 21.sp,
            lineHeight = 27.sp,
            fontWeight = FontWeight.Medium,
            color = HyperBriefColors.TextPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "三星 Now Brief 式 AI 智能简报，把日程、出行、健康、座舱、快递、音乐与资讯编排成一张随时可看的玻璃卡片。",
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = HyperBriefColors.TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WelcomeTag("AI 动态排序")
            WelcomeTag("本地模型")
            WelcomeTag("超级岛通知")
        }
        Spacer(modifier = Modifier.height(2.dp))
        OnboardingPreviewCard(backdrop)
    }
}

@Composable
private fun FeaturePage(
    backdrop: Backdrop?,
    eyebrow: String,
    title: String,
    subtitle: String,
    features: List<Pair<String, String>>,
    footnote: String? = null,
    permissions: (@Composable () -> Unit)? = null,
) {
    OnboardingPageContainer {
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = eyebrow,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = HyperBriefColors.EmeraldGreen,
            letterSpacing = 1.sp,
        )
        Text(
            text = title,
            fontSize = 26.sp,
            lineHeight = 33.sp,
            fontWeight = FontWeight.SemiBold,
            color = HyperBriefColors.TextPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = subtitle,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = HyperBriefColors.TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
        HyperBriefGlassCard(
            backdrop = backdrop,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp),
        ) {
            features.forEach { (featureTitle, desc) ->
                Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(HyperBriefColors.EmeraldGreen),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(featureTitle, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = HyperBriefColors.TextPrimary)
                        Text(desc, fontSize = 12.sp, lineHeight = 18.sp, color = HyperBriefColors.TextSecondary)
                    }
                }
            }
        }
        if (!footnote.isNullOrBlank()) {
            Text(
                text = footnote,
                fontSize = 11.sp,
                lineHeight = 17.sp,
                color = HyperBriefColors.TextTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
        }
        if (permissions != null) {
            Text(
                text = "相关权限",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
            )
            HyperBriefGlassCard(
                backdrop = backdrop,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                permissions()
            }
        }
    }
}

@Composable
private fun ReadyPage(backdrop: Backdrop?) {
    OnboardingPageContainer {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "05 · 准备就绪",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = HyperBriefColors.EmeraldGreen,
            letterSpacing = 1.sp,
        )
        Text(
            text = "开始你的智能简报",
            fontSize = 26.sp,
            lineHeight = 33.sp,
            fontWeight = FontWeight.SemiBold,
            color = HyperBriefColors.TextPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "权限已经在对应的特色页按需申请，没开启的也可以稍后在设置里逐项补充。",
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = HyperBriefColors.TextSecondary,
            textAlign = TextAlign.Center,
        )

        HyperBriefGlassCard(
            backdrop = backdrop,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "LSPosed 提示",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            Text(
                text = "首次使用请在 LSPosed 中启用 HyperBrief 模块并勾选作用域，然后重启系统界面、智能助理、超级小爱等相关应用。",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = HyperBriefColors.TextSecondary,
            )
        }

        HyperBriefGlassCard(
            backdrop = backdrop,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "使用小贴士",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = HyperBriefColors.TextPrimary,
            )
            Text(
                text = "简报会在后台定时刷新，打开 App 时不会打断当前内容；下拉即可手动刷新。汽车数据可通过定时唤醒汽车 App 保持更新。",
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = HyperBriefColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun WelcomeTag(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(HyperBriefColors.NestedBoxBackground)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(text = text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = HyperBriefColors.TextSecondary)
    }
}

@Composable
private fun OnboardingPreviewCard(backdrop: Backdrop?) {
    HyperBriefGlassCard(
        backdrop = backdrop,
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SparkleGlyph(modifier = Modifier.size(18.dp))
            Text("下午好", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = HyperBriefColors.TextPrimary)
            Spacer(modifier = Modifier.weight(1f))
            Text("实时简报", fontSize = 11.sp, color = HyperBriefColors.TextTertiary)
        }
        PreviewLine("晴 8°", "宁波市 · 明天有雨")
        PreviewLine("18:50", "观看复仇者联盟5 · 建议 17:40 从家出发")
        PreviewLine("在途", "中通快递 · 留意物流更新")
        PreviewLine("为你推荐", "《有没有一首歌会让你想起我》· 周华健")
    }
}

@Composable
private fun PreviewLine(badge: String, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(HyperBriefColors.NestedBoxBackground)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = badge,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = HyperBriefColors.TextPrimary,
            modifier = Modifier.width(52.dp),
        )
        Text(
            text = text,
            fontSize = 12.sp,
            color = HyperBriefColors.TextSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun OnboardingPermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    backdrop: Backdrop?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = HyperBriefColors.TextPrimary)
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (granted) HyperBriefColors.EmeraldGreen else HyperBriefColors.RingOrange),
                )
            }
            Text(subtitle, fontSize = 11.sp, lineHeight = 15.sp, color = HyperBriefColors.TextSecondary)
        }
        if (!granted) {
            GlassPill(
                backdrop = backdrop,
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text("去授权", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = HyperBriefColors.TextPrimary)
            }
        }
    }
}
