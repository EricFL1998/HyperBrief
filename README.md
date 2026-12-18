# HyperBrief

面向小米 HyperOS 的智能简报应用，使用 Jetpack Compose、Miuix Glass 和 LSPosed（LibXposed API 102），将设备上的日常信息汇总为分时段简报。

## 功能

- 智能引擎：选择 Qwen3 0.7B 或 MiMo 3B 端侧推理；关闭端侧模式时，通过超级小爱 LLM 生成简报口语总结、卡片排序和推荐。
- 偏好学习：点赞、点踩、播放和新闻阅读先记为原始反馈，每晚 23:30 汇总为跨模型共享的持久化偏好画像，切换模型不会重置。
- 通知与播报：通知展示当前最相关事项的简短摘要；优先使用系统离线语音引擎播报，不可用时回退到超级小爱。
- 智能通勤：通过高德 LSPosed Hook 在高德进程内注入起点与目的地并调用其后台路线接口，计算“家 → 出发站/机场或日程地点”的实时耗时与路况；即将出发时把对应通勤卡排第一、目标出行/日程卡排第二。
- 主动提醒：在推荐出发时间前 10 分钟、日程开始前 15 分钟弹出超级岛/系统通知，并在简报摘要中同步说明建议出发时间。
- 健康：小米运动健康、三星健康、OPPO 健康（`com.heytap.health` / `com.coloros.health` / `com.oplus.health`）及 vivo 健康（`com.vivo.health`）的数据源选择；除 Health Connect 与小组件回传外，已针对 OPPO 的 `DayStepData` / `SleepDataStat` / `SportHealthProvider` 与 vivo 的 `MainOverviewDTO` / `SleepDailyData` / 日常活动与睡眠 Cursor 做真实数据 Hook，支持步数、热量、活动时间及睡眠分期。
- 音乐：QQ 音乐、网易云音乐、酷狗音乐的推荐数据接入及播放联动。
- 多来源新闻、推荐反馈、日历、高德通勤、差旅行程及米家建议；天气直接通过小米天气 v3 API 获取，不再需要 `com.miui.weather2` 作用域。
- 远途火车/航班会自动生成目的地天气卡片，按出行当天天气给出穿衣建议。
- 快递卡片接入小爱建议的快递缓存，只展示尚未取件的在途包裹。
- 首次启动展示引导页，并依次请求通知、日历、健康数据等权限；支持在简报列表顶部下拉刷新。
- 定时简报、闹钟联动、超级岛通知及语音播报。

## 安装与使用

1. 安装构建生成的 APK，应用包名为 `io.github.ericfl1998.hyperbrief`。
2. 在 LSPosed 中启用 HyperBrief 模块，按需要勾选推荐作用域，然后重启相关宿主应用（系统界面相关功能可在重启设备后生效）。
3. 打开 HyperBrief，在设置中选择智能引擎、健康和音乐服务，并授予需要的日历、健康、通知等权限。
4. 使用端侧模式时，先在系统模型管理页下载安装所选模型。MiMo 加载异常或可用内存较低时会回退到 Qwen，并限制重复加载频率。不同 HyperOS 版本的模型与适配器兼容性可能不同。

| 作用域 | 对应功能 |
| --- | --- |
| `com.xiaomi.aiservice` | 端侧模型 |
| `com.miui.voiceassist` | 超级小爱 LLM 与语音播报 |
| `com.android.systemui` | 超级岛通知 |
| `com.android.deskclock`、`com.xiaomi.aicr` | 闹钟、HyperMind 联动 |
| `com.mi.health`、`com.sec.android.app.shealth` 等 | 健康数据 |
| `com.tencent.qqmusic`、`com.netease.cloudmusic`、`com.kugou.android` | 音乐推荐 |
| `com.autonavi.minimap`、`com.miui.personalassistant`、`com.xiaomi.smarthome` | 通勤、差旅与快递、智能家居 |

健康数据等优先通过系统提供的原生接口读取，缺少可用接口时由对应 LSPosed 宿主回传。云端模式通过超级小爱处理简报候选及推荐偏好，需要网络连接；端侧推理使用手机系统下载的模型。

从旧 NowBrief 包迁移时，Android 会把 HyperBrief 视为新应用，需要重新启用 LSPosed 模块并完成授权和设置。

## 构建

安装 JDK 17 或更高版本（以当前 Android Gradle Plugin 支持的版本为准）和 Android SDK 37.2，使用项目自带的 Gradle Wrapper：

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

调试 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。调试构建默认支持两种端侧模型。需要临时隔离 MiMo 加载问题时，可用以下构建参数：

```sh
./gradlew :app:assembleDebug -PhyperbriefQwenOnly=true
```

项目使用 Miuix 和 LibXposed API 102，最低 Android 版本为 API 31。各厂商私有接口的可用性取决于设备及系统、应用版本；APK、系统模型与厂商应用由使用者自行安装。
