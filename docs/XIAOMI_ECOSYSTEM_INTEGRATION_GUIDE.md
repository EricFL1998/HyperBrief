# 小米澎湃生态能力详细接入规范指南 (Xiaomi Ecosystem Integration Guide)

本文档面向 **HyperBrief**（小米版三星全屏智能简报）开发者，基于对根目录下 9 款小米 HyperOS 官方核心 APK 的底层逆向反编译成果编写。详细说明每个系统应用的**接入能力范围**、**具体接入技术路径**、**接口/数据表定义**以及**示例代码**。

---

## 目录
1. [接入总览与应用矩阵](#1-接入总览与应用矩阵)
2. [米家 (com.xiaomi.smarthome) 接入规范](#2-米家-comxiaomismarthome-接入规范)
3. [小米运动健康 (com.mi.health) 接入规范](#3-小米运动健康-commihealth-接入规范)
4. [超级小爱 (com.miui.voiceassist) 接入规范](#4-超级小爱-commiuivoiceassist-接入规范)
5. [小米澎湃 AI 引擎 (com.xiaomi.aicr) 接入规范](#5-小米澎湃-ai-引擎-comxiaomiaicr-接入规范)
6. [系统智能助理 / 小爱建议 (com.miui.personalassistant) 接入规范](#6-系统智能助理--小爱建议-commiuipersonalassistant-接入规范)
7. [系统时钟 (com.android.deskclock) 接入规范](#7-系统时钟-comandroiddeskclock-接入规范)
8. [系统天气 (com.miui.weather2) 接入规范](#8-系统天气-commiuiweather2-接入规范)
9. [高德地图系统定制版 (com.autonavi.minimap) 接入规范](#9-高德地图系统定制版-comautonaviminimap-接入规范)
10. [系统日历 (com.android.calendar) 接入规范](#10-系统日历-comandroidcalendar-接入规范)
11. [系统界面 (com.android.systemui) 锁屏焦点通知 Hook 规范](#11-系统界面-comandroidsystemui-锁屏焦点通知-hook-规范)
12. [端到端聚合流水线与执行时序](#12-端到端聚合流水线与执行时序)

---

## 1. 接入总览与应用矩阵

| 应用名称 | 目标包名 | APK 版本 | 接入核心能力 | 接入方式 |
| :--- | :--- | :--- | :--- | :--- |
| **米家** | `com.xiaomi.smarthome` | 11.8.707 | 全屋设备清单、设备开关直控、HyperMind 建议执行 | 导出 AIDL `MiuiService` + REST API |
| **运动健康** | `com.mi.health` | 3.59.2 | 昨夜睡眠分期（深睡/浅睡/REM）、睡眠评分、静息心率、步数 | SQLite 读取 `fitness.db` + 刷新广播 |
| **超级小爱** | `com.miui.voiceassist` | 8.3.30.4420 | 官方高音质明星音色 TTS 合成、音频波形流、主动卡片拦截 | LSPosed Hook `SpeechSynthesizer` |
| **澎湃AI引擎** | `com.xiaomi.aicr` | 4.13.6 | 端侧大模型推理、用户习惯记忆库、主动意图生成 | 导出 `IntentionContentProvider` + `LLMService` |
| **智能助理** | `com.miui.personalassistant` | 25.41.85 | 12306高铁差旅（检票口/延误）、快递物流、考勤、IoT快捷操作 | SQLite 直读 `assistant.db` / `pa_travel.db` |
| **时钟** | `com.android.deskclock` | 18.31.0 | 关闹钟广播（晨报黄金触发器）、就寝作息目标对比 | 广播接收器 + `BedtimeProvider` |
| **天气** | `com.miui.weather2` | 18.0.1.3 | 实时气温、温差剧变预警、AQI空气质量、降水概率 | ContentProvider (`content://weather/weather`) |
| **高德地图** | `com.autonavi.minimap` | 17.02.0 | 家与公司实时通勤用时、路况拥堵指数、建议出发时刻 | `IRouteCommuteWidgetService` 组件接口 |
| **日历** | `com.android.calendar` | 18.0.2.0 | 今日会议、纪念日、全天待办行程时间轴 | `CalendarContract.Events` 原生接口 |
| **系统界面** | `com.android.systemui` | HyperOS 2 | 锁屏常驻焦点胶囊卡片、状态栏灵动岛下发 | LSPosed Hook 突破包名白名单校验 |

---

## 2. 米家 (com.xiaomi.smarthome) 接入规范

### 2.1 接入能力
1. **设备感知**：获取用户当前家庭所有智能设备列表、所属房间、在线状态及核心属性（如空调当前温度、灯具当前开关状态）。
2. **快捷直控**：不打开米家 App，0 延迟秒级开关指定设备（如一键关灯、关闭电脑插座、启动扫地机）。
3. **HyperMind 联动**：执行小米官方主动学习的单次设备操作建议。

### 2.2 接入方式一：官方导出系统服务 `MiuiService` (推荐)
米家在 `AndroidManifest.xml` 中向系统开放了 exported 且无严格签名保护的 Service：
```xml
<service
    android:name="com.xiaomi.smarthome.service.MiuiService"
    android:enabled="true"
    android:exported="true" />
```
- **绑定方式**：
  ```kotlin
  val intent = Intent().apply {
      component = ComponentName("com.xiaomi.smarthome", "com.xiaomi.smarthome.service.MiuiService")
  }
  context.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
  ```
- **核心 AIDL 接口**：`com.xiaomi.miot.service.IMiuiService`
  ```java
  public interface IMiuiService extends android.os.IInterface {
      boolean isLogin() throws RemoteException;
      String getDeviceList() throws RemoteException; // 返回全屋设备 JSON 字符串
      String getDeviceDesc(String did) throws RemoteException; // 返回指定设备详情
      int getDeviceCount() throws RemoteException;
      boolean setDeviceOn(String did, boolean on) throws RemoteException; // 开关设备
  }
  ```

### 2.3 接入方式二：HyperMind 专属云端网关
米家内部集成了 HyperMind 专用的 LLM 业务接口：
- `GET /llm/assistant/v1/hypermind/list`：查询当前待处理的设备习惯建议；
- `POST /llm/assistant/v1/hypermind/operate`：点击「执行一次」时调用；
- `POST /llm/assistant/v1/sessions/{id}/actions/{id}/complete`：执行完成确认。

---

## 3. 小米运动健康 (com.mi.health) 接入规范

### 3.1 接入能力
1. **睡眠分期与质量**：提取昨夜完整睡眠时长、深睡时长（分钟/百分比）、浅睡、REM快速眼动与清醒次数。
2. **综合睡眠评分**：提取系统评估的睡眠得分（0~100）及健康评级（优/良/一般）。
3. **体能与活力**：静息心率、当前全天实时步数与能量消耗。
4. **主动数据就绪触发**：通知健康 App 刷新手环数据。

### 3.2 存储路径与数据库架构
- **数据库路径**：`/data/data/com.mi.health/databases/fitness.db`
- **核心表 1：`sleep_segment`（睡眠明细段）**
  | 字段名 | 类型 | 说明 |
  | :--- | :--- | :--- |
  | `time` | INTEGER | 入睡时间戳 (秒) |
  | `endTime` | INTEGER | 醒来时间戳 (秒) |
  | `isComplete`| INTEGER | 是否为完整睡眠段 (1=是) |
  | `value` | TEXT (JSON) | 睡眠分期详情，包含 `deep_sleep_time`, `shallow_sleep_time`, `rem_time` |
  | `isDeleted` | INTEGER | 删除标记 (0=正常) |

  **查询昨夜最新睡眠 SQL**：
  ```sql
  SELECT time, endTime, value FROM sleep_segment 
  WHERE isDeleted = 0 AND isComplete = 1 
  ORDER BY time DESC LIMIT 1;
  ```

- **核心表 2：`daily_report`（每日健康日报）**
  | 字段名 | 类型 | 说明 |
  | :--- | :--- | :--- |
  | `dataType` | TEXT | 数据类别：`sleep`（睡眠）、`step`（步数）、`hr`（心率） |
  | `timeInZero`| INTEGER | 当日零点时间戳 |
  | `value` | TEXT (JSON) | 归总数据，包含 `score` (睡眠得分如 89) |

  **查询今日睡眠评分 SQL**：
  ```sql
  SELECT value FROM daily_report 
  WHERE dataType = 'sleep' 
  ORDER BY timeInZero DESC LIMIT 1;
  ```

### 3.3 主动刷新广播
在晨报生成前 2 秒向系统广播，触发手环蓝牙同步落库：
```kotlin
val syncIntent = Intent("com.mi.health.widget.action.request.sync").apply {
    setPackage("com.mi.health")
}
context.sendBroadcast(syncIntent)
```

---

## 4. 超级小爱 (com.miui.voiceassist) 接入规范

### 4.1 接入能力
1. **明星原声音频合成**：以小爱官方音色（如默认女声、茉莉、青涩等），将 HyperBrief 聚合文本合成为自然流畅的语音流。
2. **全屏音频控制与动效**：输出实时振幅数据驱动界面波形起伏，支持暂停/继续/倍速播放。

### 4.2 LSPosed Hook 点定位
- **Hook 目标作用域**：`com.miui.voiceassist`
- **核心类名**：`com.xiaomi.ai.api.SpeechSynthesizer`
- **调用逻辑**：
  ```kotlin
  // 通过 Hook 捕获小爱进程内的语音合成单例
  XposedHelpers.findAndHookMethod(
      "com.xiaomi.ai.api.SpeechSynthesizer",
      classLoader,
      "speak",
      String::class.java, // 需朗读的文本
      object : XC_MethodHook() {
          override fun beforeHookedMethod(param: MethodHookParam) {
              // 捕获或自定义控制音频流参数
          }
      }
  )
  ```
- **音频流监听**：利用 `com.xiaomi.ai.api.SpeechSynthesizer$SpeechStreamTtsSpeak` 监听音频数据帧，回调给全屏 Activity 的动态波形控件。

---

## 5. 小米澎湃 AI 引擎 (com.xiaomi.aicr) 接入规范

### 5.1 接入能力
1. **HyperMind 习惯大脑拦截**：直接获取系统主动发现的习惯建议（如「根据您的设备使用习惯，助手建议您：关闭客厅的电脑」）。
2. **端侧大模型文本润色**：调用系统内建的端侧 `LLMService` 对晨/晚报文案进行润色。
3. **动作执行分发**：通过 `InstructionActionProvider` 执行单次操作。

### 5.2 核心组件与 ContentProvider
- **组件清单**：
  1. `com.xiaomi.aicr.aireco.intergrator.IntentionContentProvider`
     * `exported="true"`, `permission=None`（免特权签名即可跨进程查询）；
     * 作用：实时拉取系统当前判定的所有主动建议卡片列表。
  2. `com.xiaomi.aicr.llm.LLMService`
     * 作用：系统端侧轻量化大语言模型服务。
  3. `com.xiaomi.aicr.instruction.action.provider.InstructionActionProvider`
     * 作用：点击「执行一次」时向底层执行中枢下发指令。

---

## 6. 系统智能助理 / 小爱建议 (com.miui.personalassistant) 接入规范

### 6.1 接入能力
智能助理是全系统本地高频生活数据的**聚合中继总线**，包含：
1. **高铁与航班动态**：12306 车次号、发车时刻、检票口（如 12A）、候车室、实时晚点信息；
2. **上下班考勤感知**：公司位置围栏预测（`isNearCompany`）、考勤打卡状态；
3. **待取快递包裹**：菜鸟/京东快递取件码与最新派送动态；
4. **IoT 快捷小组件缓存**：米家常驻快捷卡片与反向控制参数。

### 6.2 数据库直读方案
- **数据库路径**：`/data/data/com.miui.personalassistant/databases/`
- **差旅数据表 (`pa_travel.db` 或 `assistant.db` 中的 `travel_table_crgt`)**
  ```sql
  SELECT trainNo, depStation, arrStation, depTime, waitingRoom, gate, delayDesc, statusName 
  FROM travel_table_crgt 
  WHERE travelType IN (1, 2) -- 1=火车, 2=飞机
  ORDER BY depTime ASC LIMIT 1;
  ```
- **考勤与公司距离 (`assistant.db` 中的 `AttendanceData`)**
  ```sql
  SELECT name, attendanceTime, isNearCompany, predictNearCompanyStatus 
  FROM AttendanceData LIMIT 1;
  ```
- **IoT 快捷卡片 (`assistant.db` 中的 `IotWidgetData`)**
  ```sql
  SELECT title, subTitle, iotButtonData, iotReverseButtonData 
  FROM IotWidgetData WHERE consumed = 0 LIMIT 2;
  ```

---

## 7. 系统时钟 (com.android.deskclock) 接入规范

### 7.1 接入能力
1. **晨报黄金触发器**：精确监听用户早晨关闭或小睡闹钟的动作，毫秒级唤醒数据流水线。
2. **作息对比**：提取用户设定的就寝目标时间（Bedtime），用于与手环实际入睡时间比对。

### 7.2 广播与 Provider
- **闹钟关闭广播**：
  - 核心 Action：`action.alarm_cancel`
  - 备选 Action：`action.snooze_cancel`、`android.intent.action.DISMISS_ALARM`
  ```kotlin
  class AlarmDismissReceiver : BroadcastReceiver() {
      override fun onReceive(context: Context, intent: Intent) {
          if (intent.action == "action.alarm_cancel" || 
              intent.action == Intent.ACTION_DISMISS_ALARM) {
              // 启动后台生成任务
              HyperBriefEngine.triggerMorningBriefGeneration(context)
          }
      }
  }
  ```
- **作息目标 Provider**：
  - Authority：`com.android.deskclock.alarm.bedtime.BedtimeProvider`

---

## 8. 系统天气 (com.miui.weather2) 接入规范

### 8.1 接入能力
获取官方高精度气象数据，包括：实时温度、体感温度、当日最高/最低温差、降水预警（如未来两小时有雨）、空气质量指数（AQI）及舒适度提示。

### 8.2 ContentProvider 接入方式
- **URI**：`content://weather/weather`
- **查询实现**：
  ```kotlin
  val cursor = context.contentResolver.query(
      Uri.parse("content://weather/weather"),
      arrayOf("city_name", "temperature", "weather_type", "aqi", "temp_max", "temp_min", "description"),
      null, null, null
  )
  cursor?.use {
      if (it.moveToFirst()) {
          val temp = it.getString(it.getColumnIndexOrThrow("temperature"))
          val desc = it.getString(it.getColumnIndexOrThrow("description"))
          val aqi = it.getInt(it.getColumnIndexOrThrow("aqi"))
          // 组装天气提示："今日晴朗 21℃，空气优，较昨日降温 4℃"
      }
  }
  ```

---

## 9. 高德地图系统定制版 (com.autonavi.minimap) 接入规范

### 9.1 接入能力
1. **家与公司路况测算**：晨间测算（家 ➔ 公司）或晚间测算（公司 ➔ 家）的实时用时与路况拥堵指数。
2. **出发建议**：计算最佳出发时刻与避堵提示。

### 9.2 接入路径
- **组件接口**：`com.autonavi.bundle.routecommute.api.desktopwidget.IRouteCommuteWidgetService`
- **Provider**：`RouteCommuteWidgetProvider`
- **本地缓存读取**：读取 `/data/data/com.autonavi.minimap/shared_prefs/commute_config.xml` 获取用户绑定的家与公司坐标，调用高德本地通勤轻量计算代理 `DriveCommuteProxy` 获取实时预估分钟数。

---

## 10. 系统日历 (com.android.calendar) 接入规范

### 10.1 接入能力
获取今日 00:00:00 至 23:59:59 期间的所有有效日程会议、提醒待办与全天事件。

### 10.2 原生 Provider 接入
- **URI**：`CalendarContract.Events.CONTENT_URI`
- **查询逻辑**：
  ```kotlin
  val startOfDay = getTodayStartMillis()
  val endOfDay = getTodayEndMillis()
  val projection = arrayOf(CalendarContract.Events.TITLE, CalendarContract.Events.DTSTART, CalendarContract.Events.EVENT_LOCATION)
  val selection = "${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ? AND ${CalendarContract.Events.DELETED} = 0"
  val selectionArgs = arrayOf(startOfDay.toString(), endOfDay.toString())

  val cursor = context.contentResolver.query(
      CalendarContract.Events.CONTENT_URI,
      projection, selection, selectionArgs,
      "${CalendarContract.Events.DTSTART} ASC"
  )
  ```

---

## 11. 系统界面 (com.android.systemui) 锁屏焦点通知 Hook 规范

### 11.1 接入能力
1. **突破焦点通知白名单**：HyperOS 默认仅允许极少数系统 App 发送灵动胶囊/焦点通知。通过 LSPosed Hook 解除该签名校验。
2. **锁屏大卡片呈现**：在锁屏状态下以高优先级展开形态展示晨报一句话摘要，点击后拉起全屏 Activity。
3. **解锁收缩**：手机解锁进入桌面后，平滑收缩为状态栏顶部胶囊。

### 11.2 LSPosed Hook 点实现
- **作用域**：`com.android.systemui`
- **Hook 类**：`com.android.systemui.statusbar.notification.FocusNotificationController`（或通过 DexKit 搜索特征方法 `isPackageWhitelisted`）
- **核心逻辑**：
  ```kotlin
  XposedHelpers.findAndHookMethod(
      "com.android.systemui.statusbar.notification.FocusNotificationController",
      classLoader,
      "isPackageWhitelisted",
      String::class.java,
      object : XC_MethodHook() {
          override fun beforeHookedMethod(param: MethodHookParam) {
              val pkg = param.args[0] as? String
              if (pkg == "io.github.ericfl1998.hyperbrief") {
                  param.result = true // 强制放行白名单
              }
          }
      }
  )
  ```

---

## 12. 端到端聚合流水线与执行时序

```
【07:00 用户闹钟响铃并关闭】
   │
   ├─► [时钟 com.android.deskclock] 发送 action.alarm_cancel 广播
   │
【07:00:01 HyperBrief 后台流水线唤醒 (并发数据拉取)】
   │
   ├─► 1. 广播请求手环同步 (com.mi.health)
   ├─► 2. 读取 fitness.db 获取昨夜睡眠评分 (89优) 与深睡时长
   ├─► 3. 查询天气 Provider (晴朗 21℃，降温 4℃)
   ├─► 4. 查询高德通勤接口 (路况畅通，通勤预计 22 分钟)
   ├─► 5. 查询智能助理数据库 (今日 14:00 高铁 G1234 候车室 A2)
   ├─► 6. 查询 aicr HyperMind 活跃建议 (建议关闭客厅电脑)
   │
【07:00:02 双轨文案生成与锁屏渲染】
   │
   ├─► 本地模板引擎瞬间生成口语文本
   ├─► 向 SystemUI 抛送焦点通知 (锁屏展示「早间简报已就绪 · 睡眠89分」)
   ├─► 刷新桌面 2×2 / 2×4 小组件数据
   │
【07:15 用户点亮手机，轻触锁屏胶囊】
   │
   ├─► 无缝展开全屏沉浸 BriefingActivity
   ├─► 调度超级小爱 SpeechSynthesizer 原生朗读晨报
   ├─► 界面展示音频波形、睡眠图表、高铁卡片与米家建议卡片
   │
【07:16 用户点击「执行一次」】
   │
   └─► 直接直连米家 MiuiService.setDeviceOn() 关掉电脑插座，操作完成闭环！
```

---

## 13. 客户端控件开发框架规范 (Compose Miuix UI)

全屏沉浸简报界面全面采用社区主流的 [Compose Miuix UI](https://compose-miuix-ui.github.io/miuix/zh_CN/guide/getting-started) 框架开发，以保证在 HyperOS 上获得 100% 原生系统控件质感、触控阻尼与深色/浅色自适应。

### 13.1 Gradle 依赖配置
在伴生 App 模块的 `build.gradle.kts` 中添加：
```kotlin
dependencies {
    // Compose Miuix UI 核心库
    implementation("top.yukonga.miuix.kmp:miuix-android:0.3.3")
    // Miuix 官方原生图标扩展
    implementation("top.yukonga.miuix.kmp:miuix-icons-android:0.3.3")
}
```

### 13.2 顶层主题与组件使用示范
```kotlin
@Composable
fun HyperBriefApp() {
    val themeController = remember { ThemeController(ColorSchemeMode.System) }
    MiuixTheme(controller = themeController) {
        Scaffold(
            topBar = {
                LargeTopAppBar(
                    title = "HyperBrief",
                    actions = {
                        IconButton(onClick = { /* 打开设置抽屉 */ }) {
                            Icon(MiuixIcons.Settings, contentDescription = "设置")
                        }
                    }
                )
            }
        ) { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 动态卡片列表流，支持时效贴近度重排时的物理平滑动效
                items(sortedCardList, key = { it.id }) { card ->
                    Modifier.animateItemPlacement()
                    when (card.type) {
                        CardType.TRAIN -> TrainTicketCard(card)
                        CardType.WEATHER -> WeatherCard(card)
                        CardType.SLEEP -> Sleep1x2Card(card)
                        CardType.RAINBOW -> RainbowRingsCard(card)
                        CardType.HYPERMIND -> HyperMindDeviceCard(card)
                    }
                }
            }
        }
    }
}
```


---

# 十二、实施修订 v1.1（2026-11-18）：单一模块 + 真实接入点

本节记录对根目录 9 个官方 APK 的实际反查结果，以及代码中已经落地的接入方式。
与上文早期“推测类名/URI”的描述冲突时，**以本节为准**。

## 12.1 工程结构：App 与 LSPosed 模块合一

- 只保留 `:app` 一个 Gradle 模块；`hook/` 的源码、测试、`assets/xposed_init` 全部并入 `app/`。
- `app/src/main/assets/xposed_init` 内容：`io.github.ericfl1998.hyperbrief.hook.MainHook`。
- `app/src/main/AndroidManifest.xml` 内声明：`xposedmodule=true`、`xposeddescription`、`xposedminversion=82`、`xposedscope=@array/xposed_scope`。
- hook 作用域（`res/values/xposed_scope.xml`）：`com.android.systemui`、`com.miui.voiceassist`、`com.android.deskclock`。
- 产物：`app/build/outputs/apk/debug/app-debug.apk`，安装一次即可作为普通 App 启动，也可在 LSPosed 中勾选作用域。

## 12.2 官方包名（aapt2 实测）

| 应用 | 包名 |
|---|---|
| 智能助理 / 小爱建议 | `com.miui.personalassistant` |
| 天气 | `com.miui.weather2`（authorities：`weather;weatherinfo`） |
| 时钟 | `com.android.deskclock` |
| 澎湃 AI 引擎 | `com.xiaomi.aicr` |
| 超级小爱 | `com.miui.voiceassist` |
| 小米运动健康 | `com.mi.health` |
| 米家 | `com.xiaomi.smarthome` |

## 12.3 行程：`travel_table_crgt` 真实列

从智能助理 25.41.85 的 DDL 反查：

```
travelType INTEGER, trainNo TEXT, depStation TEXT, arrStation TEXT,
depTime TEXT, arrTime TEXT, waitingRoom TEXT, platform TEXT,
gate TEXT, seatNumber TEXT
```

- `depTime` 是 **TEXT**，可能为 epoch 毫秒、epoch 秒、`yyyy-MM-dd HH:mm[:ss]`、`yyyyMMddHHmm`。
  统一由 `TravelTimeParser` 解析，无法解析的行程直接跳过。
- `travelType == 2` 为航班，其余为火车/高铁。
- 不要读 `fromStation/toStation`（不存在）；`waitingRoom` 是候车厅，不能当检票口用。
- 智能助理虽有 `TravelExternalProvider`（`content://com.miui.personalassistant.travel`），
  但它只暴露 `/external/enabled` 开关并校验调用方包名，拿不到行程数据，因此走 DB 只读。

## 12.4 天气：列类型安全读取

- URI：`content://weather/weather`。
- 同一列在不同 ROM 可能是 INTEGER 或 TEXT（如 `18℃`），必须按 `Cursor.getType()` 读取，
  再用 `WeatherRowMapper` 做纯函数映射（可单测）。
- 温度、体感、极值全部可空：`null` = 数据源未提供，`0` = 真实 0℃。
- 城市、AQI、AQI 文案、气象预警均从真实列读取；缺失时界面不显示对应胶囊。

## 12.5 健康：只读 `fitness.db`

- 路径：`/data/data/com.mi.health/databases/fitness.db`，`OPEN_READONLY`。
- `daily_report.dataType='sleep'` 取评分与静息心率，`sleep_segment` 取时长与分期。
- 读不到一律返回 `null`，上层不生成卡片；**不再用 380kcal / 6200 步等虚构值兜底**。
- 生成前会发 `com.mi.health.widget.action.request.sync` 定向广播，请求健康 App 刷新缓存。

## 12.6 小爱建议 / 米家 / 音乐 / 新闻：通知收件箱

这些应用没有公开的读接口，但都会发通知。实现方式：

1. `SuggestionListenerService`（`NotificationListenerService`）读取通知标题与正文。
2. `SuggestionClassifier` 按包名 + 关键词分类为 DEVICE / COMMUTE / MUSIC / NEWS。
3. `SuggestionInbox` 落 SharedPreferences（最多 20 条，按类别取 6 小时内最新一条）。
4. 另提供显式广播入口，供 LSPosed hook 或端侧 LLM 注入：

```
action: io.github.ericfl1998.hyperbrief.action.PUSH_SUGGESTION
extras: category(DEVICE|COMMUTE|MUSIC|NEWS), title, body, source_package
```

5. 米家建议的设备名通过 `MijiaDeviceResolver` 在 `getDeviceList()` 的 JSON 中匹配 `did`；
   匹配不到则标记 `isExecutable=false`，界面显示「暂不可执行」，绝不假装执行成功。

用户需在「设置 → 通知与控制中心 → 通知使用权」中授权 HyperBrief。

## 12.7 系统 AI 能力：AppFunction

`android-36` 已内置 `android.app.appfunctions`。天气与澎湃 AI 引擎都用
`AppFunctionService` 暴露函数（天气为 `weather_get_city_weather` / `weather_get_city_alert`）。

HyperBrief 也注册自己的 `HyperBriefAppFunctionService`：

| 函数 ID | 作用 |
|---|---|
| `...HyperBriefAppFunctionService#hyperbrief_get_today` | 只读返回当前简报（时段、播报稿、排序后的卡片 JSON） |
| `...HyperBriefAppFunctionService#hyperbrief_refresh` | 重新聚合并刷新简报，同时更新小组件与焦点通知 |

声明方式：`android:permission="android.permission.BIND_APP_FUNCTION_SERVICE"` +
`<property name="android.app.appfunctions" value="app_functions.xml">` +
`<property name="android.app.appfunctions.v2" value="app_functions_v2.xml">`。

> 说明：`android.permission.EXECUTE_APP_FUNCTIONS` 是系统权限，第三方 App 不能主动调用别人的
> AppFunction；本节解决的是「让系统 AI 能调用 HyperBrief」，调用方向与天气 App 一致。

## 12.8 焦点通知

- SystemUI 通过 `miui.focus.param.channeltype`、`miui.focus.param.custom`、`miui.focus.rv`
  等 extras 识别焦点通知；`FocusNotificationPublisher` 按该约定发送，失败时降级为普通通知。
- `SystemUiHook` 把 `io.github.ericfl1998.hyperbrief` 加入焦点通知白名单。写入 `param.result` 前
  必须校验被 hook 方法返回 boolean/Boolean，否则会导致 SystemUI `ClassCastException`。

## 12.9 闹钟联动

- Android 8+ 隐式广播不会投递到清单接收器，`AlarmTriggerReceiver` 因此改为
  `exported=false`，只接收定向广播。
- `DeskClockHook` hook 时钟进程的 `ContextWrapper.sendBroadcast(Intent)`，识别
  `action.alarm_cancel`、`action.alarm_dismiss`、`action.snooze_cancel` 等 action 后，
  向 `io.github.ericfl1998.hyperbrief/.data.source.AlarmTriggerReceiver` 发送显式广播。
- 兜底 hook：`com.android.deskclock.alarm.alert.AlarmService#stopAlarmKlaxon`。

## 12.10 小爱原声 TTS（跨进程）

- 小爱的 TTS 实现是混淆类（8.3.30 中为 `b11.e`），特征稳定：`speak(String, ...)` + `release()V`。
  `TtsClassScanner` 在运行期遍历 dex 定位该类，hook 其全部构造器与 `speak`，
  捕获真实 TTS 实例（并记录构造参数，必要时可重建实例）。
- 主应用「点击播报」时由 `XiaoAiTtsBridge` 写入 `speechText` / `speechRequestId`，
  并 `notifyChange` 通知 `content://io.github.ericfl1998.hyperbrief.voice/state`。
- `XiaoAiTtsHook` 在小爱进程内注册 `ContentObserver`，收到请求后调用捕获到的实例
  `speak(简报全文)`，从而用超级小爱自己的音色朗读。
- 静音/插播同样走 `VoiceStateProvider`：`muted=true` 时拦截 `speak`，插播文本存在时替换原文。

> 限制：若开机后小爱从未初始化过 TTS 引擎，hook 尚未捕获到实例，首次播报请求会失败并在 Xposed 日志中记录；
> 触发一次小爱语音后即可正常工作。这是官方未公开接口导致的固有限制，不是配置问题。

## 12.11 定时预排

- 设置里的晨间 / 下班 / 睡前时间会注册到 `AlarmManager`（`BriefingScheduler`），
  触发 `BriefingTimeReceiver` 后刷新并自动续排下一次。
- 晨间时间若仍是默认 `07:00`，会用 `BedtimeProvider` 根据最近醒来时间推导（醒来 +15 分钟）。
- 开机 / 应用更新后由 `BootReceiver` 重新注册。

## 12.12 仍需真机验证的点

1. 目标 HyperOS 版本是否存在 `FocusNotificationController.isPackageWhitelisted` 同名方法。
2. 时钟是否确实经 `ContextWrapper.sendBroadcast` 发出关闭广播（若为定向广播则 hook 依旧生效）。
3. 天气 provider 在不同 ROM 的列名差异（已做多候选别名，仍可能需补充）。
4. `com.miui.personalassistant` 的 `depTime` 实际格式分布。
5. AppFunction 的 `app_functions.xml` 是否被系统 OSBot 正确索引。
6. aicr 4.13.6 中 `IntentionContentProvider` 等类名是否在目标版本保持不混淆。
7. 高德 17.02 的 `RouteCommuteWidgetProvider` 是否在 widget 刷新时携带可读的通勤文本。
8. 小爱 TTS 混淆类（8.3.30 为 `b11.e`）需在开机后至少触发一次小爱语音，hook 才能捕获到实例。
