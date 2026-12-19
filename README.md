# HyperBrief

面向小米 HyperOS 的智能简报应用，使用 Jetpack Compose、Miuix Glass 和 LSPosed（LibXposed API 102），将设备上的日常信息汇总为分时段简报。

## 功能

- 智能引擎：内置 MNN-LLM 本地模型 `Qwen3.5 2B`（Hexagon NPU → Vulkan GPU → CPU 自动回退），可在设置中从魔搭社区 / HF-Mirror / Hugging Face 断点续传下载；也支持小米系统 `MiMo 3B` 模型。关闭本地模型时自动改用超级小爱云端 LLM 生成简报口语总结、卡片排序和推荐。
- 偏好学习：点赞、点踩、播放和新闻阅读先记为原始反馈，每晚 23:30 汇总为跨模型共享的持久化偏好画像，切换模型不会重置。
- 通知与播报：超级岛通知展示单行可完整显示的简短摘要，避免被省略号截断；「朗读」按钮点击后切换为「正在朗读」，再次点击停止，朗读结束自动恢复。优先使用系统离线语音引擎播报，不可用时回退到超级小爱。
- 智能通勤：通过高德 LSPosed Hook 在高德进程内注入起点与目的地并调用后台路线接口，计算“家 → 出发站/机场或日程地点”的实时耗时与路况；即将出发时把对应通勤卡排第一、目标出行/日程卡排第二，并在摘要中带出建议出发时间。
- 主动提醒：在推荐出发时间前 10 分钟、日程开始前 15 分钟弹出超级岛/系统通知；到点后智能调整通勤卡与行程卡的排序。
- 健康：支持小米运动健康、三星健康、OPPO 健康（`com.heytap.health` / `com.coloros.health` / `com.oplus.health`）及 vivo 健康（`com.vivo.health`）。除 Health Connect 与小组件回传外，已针对各厂商 Step / Sleep / Workout / 睡眠分期等私有数据进行真实适配与 Hook；压力偏高时自动调整音乐与新闻推荐取向。
- 汽车：支持小米汽车、比亚迪王朝、My BMW、理想汽车和小鹏汽车，通过 root 读取本地缓存或通过官方组件回传（避免注入加固进程），展示电量、续航、充电状态、胎压和车内温度，并生成「我的座驾」卡片与用车建议。
- 音乐：QQ 音乐、网易云音乐、酷狗音乐的推荐数据接入及播放联动；推荐数据缺失时自动拉起对应 App 触发采集（30 分钟冷却）。
- 天气：直接通过小米天气 v3 API 获取，不需要 `com.miui.weather2` 作用域；支持异常天气预警卡片、远途火车/航班的目的地天气与穿衣建议。
- 智能家居：米家建议卡片，以及设备离线、低电量、故障、漏水/未关门等米家异常提醒卡片。
- 多来源新闻、推荐反馈、日历、高德通勤、差旅行程及快递卡片；快递只展示尚未取件的在途包裹。
- 桌面与负一屏：2×2、4×2、4×4 三套 HyperBrief 简报小组件，支持点击跳转、应用快捷方式与控制中心快捷开关。
- 首次启动展示多页引导页，并依次请求通知、日历、健康等权限；支持在简报列表顶部下拉刷新。
- 定时简报、闹钟联动、超级岛通知及语音播报；内置版本更新检查与更新提醒。

## 安装与使用

1. 安装构建生成的 APK，应用包名为 `io.github.ericfl1998.hyperbrief`。
2. 在 LSPosed 中启用 HyperBrief 模块，按需要勾选推荐作用域，然后重启相关宿主应用（系统界面相关功能可在重启设备后生效）。
3. 打开 HyperBrief，在设置中选择智能引擎、健康/音乐/汽车数据源和卡片显示，并授予需要的日历、健康、通知等权限。
4. 使用内置 Qwen 本地模型时，在设置 → 智能引擎中直接下载模型；使用 MiMo 时需先在系统模型管理页安装。MiMo 加载异常或可用内存较低时会回退到 Qwen，并限制重复加载频率。不同 HyperOS 版本的模型与适配器兼容性可能不同。
5. 读取小米汽车 / 比亚迪车辆数据需要授予 root 权限；不授予时仅影响对应汽车卡片，其他功能可正常使用。

| 作用域 | 对应功能 |
| --- | --- |
| `com.xiaomi.aiservice` | MiMo 端侧模型 |
| `com.miui.voiceassist` | 超级小爱 LLM 与语音播报 |
| `com.android.systemui` | 超级岛通知 |
| `com.android.deskclock`、`com.xiaomi.aicr` | 闹钟、HyperMind 联动 |
| `com.mi.health`、`com.sec.android.app.shealth` 等 | 健康数据与运动记录 |
| `com.tencent.qqmusic`、`com.netease.cloudmusic`、`com.kugou.android` | 音乐推荐 |
| `com.autonavi.minimap`、`com.miui.personalassistant`、`com.xiaomi.smarthome` | 通勤、差旅与快递、智能家居 |

健康数据等优先通过系统提供的原生接口读取，缺少可用接口时由对应 LSPosed 宿主回传。云端模式通过超级小爱处理简报候选及推荐偏好，需要网络连接；内置 Qwen 模型与系统 MiMo 模型均在本机推理。

从旧 NowBrief 包迁移时，Android 会把 HyperBrief 视为新应用，需要重新启用 LSPosed 模块并完成授权和设置。

## 构建

安装 JDK 17 或更高版本（以当前 Android Gradle Plugin 支持的版本为准）和 Android SDK 37.2，使用项目自带的 Gradle Wrapper：

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

调试 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。调试构建默认支持本地 Qwen 与系统 MiMo。需要临时隔离 MiMo 加载问题时，可用以下构建参数：

```sh
./gradlew :app:assembleDebug -PhyperbriefQwenOnly=true
```

项目使用 Miuix 和 LibXposed API 102，最低 Android 版本为 API 31。各厂商私有接口的可用性取决于设备及系统、应用版本；APK、系统模型与厂商应用由使用者自行安装。
