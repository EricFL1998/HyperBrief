# 小米版 Now Brief (澎湃生态全屏智能简报) 技术设计方案

## 1. 意图与背景 (Intent & Why)

### 1.1 业务诉求
三星在 Galaxy S25 / One UI 7 中推出了 **Now Brief**（AI 每日动态简报），在锁屏与状态栏提供常驻入口，展开后以全屏沉浸的形式深度整合健康睡眠、日程规划、智能家居主动推荐以及生成式 AI 语音摘要。

小米在 HyperOS 2.0 中虽然布局了丰富的生态组件：
- **米家**（全屋智能设备与自动化，包名 `com.xiaomi.smarthome`）
- **小米运动健康**（手环/手表睡眠分期与体能数据，包名 `com.mi.health`）
- **超级小爱**（大模型语音助手与自然语言播报，包名 `com.miui.voiceassist`）
- **小米澎湃 AI 引擎**（AI 认知中枢与 HyperMind 跨设备主动智能，包名 `com.xiaomi.aicr`）
- **时钟**（晨间闹钟关闭、就寝作息感知，包名 `com.android.deskclock`）
- **天气**（官方高精度实时气象、温差与空气质量，包名 `com.miui.weather2`）
- **日历**（日程待办与差旅行程，包名 `com.android.calendar`）
- **高德地图系统定制版**（上下班实时路况与通勤耗时测算，包名 `com.autonavi.minimap`）

但由于系统功能分散在负一屏、独立 App 及各种快捷入口中，缺乏一个类似三星 Now Brief 的**全局中心化、主动感知、端侧闭环的全屏晨/晚间简报中枢**。

### 1.2 预期成果
打造一个结合 **LSPosed 模块** 与 **独立伴生 App** 的一体化系统增强方案，深度桥接小米官方生态资产，实现：
1. **轻量入口**：锁屏时钟下方/灵动胶囊常驻简报摘要，桌面提供 2×2 / 2×4 动态组件；
2. **沉浸全屏**：点击入口一键展开全屏 Now Brief，融合时间自适应动态壁纸与高斯模糊；
3. **原生智能**：无缝拦截并展示 HyperMind 官方学习出的设备操作建议（如「根据您的设备使用习惯，助手建议您：关闭客厅的电脑」）；
4. **一键执行**：点击「执行一次」直连官方动作通道，秒级完成米家真实控制；
5. **小爱原声播报**：调度超级小爱内置的高音质 TTS 引擎朗读定制化简报。

---

## 2. 目标、非目标与反目标 (Goals, Non-goals & Anti-goals)

### 2.1 目标 (Goals)
- **G1 (入口轻量化)**：通过 Hook `com.android.systemui` 突破焦点通知白名单限制，在锁屏常驻形态优雅的简报药丸，同时提供原生标准的 Android/Miuix 桌面小组件。
- **G2 (全屏沉浸体验)**：构建全屏 Briefing Activity，承载小爱音频播报条（含波形与播放控制）、健康卡片、米家主动建议卡片与日程待办。
- **G3 (HyperMind 官方智能复用)**：接入 `com.xiaomi.aicr` / `com.xiaomi.smarthome` 的 HyperMind 接口，复用官方设备使用习惯建议与「执行一次」执行闭环。
- **G4 (健康数据提取)**：在早晚触发时机，读取 `/data/data/com.mi.health/databases/fitness.db` 的睡眠与活力指标。
- **G5 (小爱原音播报)**：Hook `com.miui.voiceassist` 的 `com.xiaomi.ai.api.SpeechSynthesizer` 接口，以小爱官方明星音色后台合成播报音频。

### 2.2 非目标 (Non-goals)
- **NG1 (不自研大模型训练)**：不尝试在模块内微调或打包独立的离线大语言模型，完全依赖系统内建的端侧 `com.xiaomi.aicr` / 小爱大模型或可插拔配置的外部云端大模型。
- **NG2 (不侵入式替换米家 App 界面)**：不篡改米家原本的 App 界面或重构其内部 UI，仅通过系统导出的 Service / ContentProvider 交互。
- **NG3 (非小米官方系统适配)**：暂不适配 AOSP 原生系统或其他非 HyperOS 厂商 ROM（如 ColorOS/OriginOS）。

### 2.3 反目标 (Anti-goals - 必须坚决避免的设计)
- **AG1 (禁止外部模型粗暴盲猜设备)**：严禁用第三方大模型直接对全屋几十个设备进行 Prompt 猜测与控制，避免产生设备控制幻觉或安全隐患；必须以 HyperMind 官方意图或用户明确设定的规则为准。
- **AG2 (禁止模拟点击)**：严禁使用无障碍 AccessibilityService 模拟用户点击屏幕来完成米家或小爱操作，所有执行必须为进程内或 IPC 原生接口调用。
- **AG3 (禁止高频轮询引起功耗发热)**：严禁常驻后台死循环轮询米家设备或蓝牙手环；采用闹钟关闭、特定时刻、锁屏亮屏等事件驱动触发。

---

## 3. 约束条件 (Constraints)

1. **Root 与框架要求**：
   - 依赖已解锁 Bootloader、Magisk / KernelSU Root 权限；
   - 依赖 LSPosed 框架（支持现代 Xposed API 93+ / 101+），适配 HyperOS 1.0 与 2.0 (Android 14 / 15 / 16)。
2. **包名与混淆隔离**：
   - 超级小爱（`com.miui.voiceassist`）与米家（`com.xiaomi.smarthome`）更新频繁，所有 Hook 点需优先依托**已导出的官方 AIDL 接口**、**ContentProvider** 或借助 **DexKit 动态特征码扫描** 定位类名，严禁硬编码混淆后的单字母类名（如 `a.b.c`）。
3. **安全与隐私**：
   - 本地读取健康数据库与米家 Token 仅在设备端内存中处理，绝不上传第三方服务器。

---

## 4. 方案选型与技术推演 (Approaches)

### 4.1 方案对比

| 评估维度 | 方案 A：全生态原生官方桥接架构 (选中) | 方案 B：混合解耦架构 (外置大模型中枢) |
| :--- | :--- | :--- |
| **智能推荐来源** | 捕获 `com.xiaomi.aicr` / HyperMind 官方意图卡片 | 本地提取设备状态喂给第三方大模型盲猜 |
| **设备控制成功率** | 100%（直接调用官方导出的 `MiuiService` 或 Action Callback） | 较低（需自行维护各设备 MIoT-Spec 协议） |
| **使用成本** | 零额外开销，无需 API Key | 用户需自费购买并配置 OpenAI 兼容 API Key |
| **语音表现力** | 原汁原味小爱官方明星音色（`SpeechSynthesizer`） | 依赖第三方 TTS 或系统通用 TTS |
| **抗混淆鲁棒性** | 中等（需通过导出的 Service 和 DexKit 保障） | 较高（核心业务逻辑外置） |

### 4.2 决策结果与原因
用户与架构均明确选择 **方案 A（全生态原生官方桥接架构）**。
**核心原因**：用户最看重的是「接入设备自带的智能和米家自己的智能」，方案 A 最大化发挥了小米澎湃 OS 自带的端侧感知能力（HyperMind），且零配置即可享有原汁原味的小爱音色与 100% 稳定的设备执行闭环。

---

## 5. 详细架构与各层实现 (Detailed Design)

### 5.1 系统架构拓扑

```
┌─────────────────────────────────────────────────────────────────┐
│                    入口展现层 (Presentation)                    │
│  [锁屏入口] Hook SystemUI 焦点通知      [桌面入口] Miuix 桌面小组件 │
└────────────────────────────────┬────────────────────────────────┘
                                 │ 点击唤起
┌────────────────────────────────▼────────────────────────────────┐
│             Now Brief 沉浸式全屏界面 (Briefing Activity)         │
│  1. 顶部小爱播报条：音频波形动效、语速倍率、播放/暂停控制        │
│  2. 小米健康模块：昨夜总睡眠时长、深睡比例、睡眠评分、静息心率   │
│  3. HyperMind 智能推荐卡片：展示「关闭客厅电脑」并挂载[执行一次]  │
│  4. 今日行程待办：日历日程时间轴与出门通勤余量                  │
└──────────────┬──────────────────┬─────────────────┬─────────────┘
               │ 语音播放         │ 设备执行        │ 数据拉取
               ▼                  ▼                 ▼
┌──────────────────────┐┌──────────────────┐┌─────────────────────┐
│ 超级小爱语音合成     ││ 米家系统服务     ││ 小米健康本地库      │
│ com.miui.voiceassist ││ com.xiaomi.      ││ com.mi.health       │
│ · SpeechSynthesizer  ││ smarthome        ││ · fitness.db        │
│ · 原生明星音色流     ││ · MiuiService    ││   (sleep_segment)   │
│                      ││ · /hypermind/    ││   (daily_report)    │
│                      ││   operate        │└─────────────────────┘
└──────────────────────┘└──────────────────┘           ▲
                                                       │ 学习特征
                                                       │
                                   ┌───────────────────┴──────────┐
                                   │ 小米澎湃 AI 引擎             │
                                   │ com.xiaomi.aicr              │
                                   │ · PerceptionManager & Memory │
                                   │ · LLMService & Aireco 意图   │
                                   │ · InstructionActionProvider  │
                                   └──────────────────────────────┘
```

---

### 5.2 核心模块逆向与接入规范

#### 模块一：锁屏入口与桌面小组件（`SystemUI` & `AppWidget`）
- **锁屏呈现**：
  - Hook 目标：`com.android.systemui.statusbar.notification.NotificationEntryManager` 或 `FocusNotificationController`；
  - 突破点：移除系统对焦点通知仅限白名单应用的签名校验，允许本伴生 App 发送定制化 `RemoteViews` 的焦点通知卡片；
  - 行为表现：锁屏时常驻时钟下方，息屏或解锁后自动退化为状态栏顶部小胶囊；点击直接通过 `PendingIntent` 拉起全屏 Activity。
- **桌面小组件**：
  - 基于伴生 App 实现 `AppWidgetProvider`，适配 HyperOS 风格的 2×2 与 2×4 布局，展示即时健康得分与当前活跃推荐，点击展开全屏。

#### 模块二：全屏沉浸简报界面（`BriefingActivity`）
- 界面风格：借鉴 Samsung One UI 7 Now Brief 与 HyperOS 2 视觉语言，采用动态高斯模糊壁纸、平滑圆角卡片（`CardView` / Miuix 控件）；
- **口语化播报词生成引擎（双轨策略）**：
  - **默认主通路（本地上下文模板引擎 + aicr 端侧大模型）**：
    - 采集昨晚睡眠得分、今日天气与 HyperMind 设备建议，通过内置的自然语言模板直接拼装出流畅得体的晨报/晚报词；
    - 若系统支持 `com.xiaomi.aicr.llm.LLMService`，则异步提交本地大模型进行润色；若端侧未就绪，模板秒级输出，确保**零配置、零网络延迟、纯离线可用**；
    - 点击【重新生成】时，重新刷新数据并调用润色或随机切换关怀模板句式。
  - **可选扩展**：设置页预留外部 OpenAI 兼容 API Key 输入项，用户如需云端深度思考对话可自行开启。
- **小爱播报交互区**：
  - 动态波形视图（随播放音频振幅起伏）；
  - 控制按钮：播放/暂停、倍速切换（1.0x / 1.25x / 1.5x）、重新生成；
  - 口语化文本卡片：展示当前朗读的段落。
- **健康卡片区**：
  - 环形进度条展示睡眠得分（如 89 优）；
  - 三栏数据项：总睡眠（7h45m）、深睡（32%）、静息心率（61 bpm）。
- **HyperMind 原生推荐卡片区**：
  - 卡片顶部标明「根据您的设备使用习惯，助手建议您」；
  - 设备图标、名称（电脑）、状态（当前运行中）；
  - 动作按钮：【忽略】与高亮绿色的【执行一次】。
- **今日日程与天气出行卡片区**：
  - **日程源**：直接读取 Android 标准 `CalendarContract.Events` 获取今日待办；
  - **天气源**：读取 MIUI/HyperOS 原生天气提供程序（`content://weather/weather`）；
  - **出行提示**：基于下一个日程的时间戳计算出门倒计时与提醒。

#### 模块三：米家 11.8 逆向通道与执行闭环
- **通道 1：官方导出系统服务 `MiuiService`**
  - 组件：`com.xiaomi.smarthome.service.MiuiService`（`exported="true"`）；
  - AIDL 接口：`com.xiaomi.miot.service.IMiuiService`；
  - 核心方法：
    - `getDeviceList()`：获取用户当前家庭绑定的所有设备清单；
    - `getDeviceDesc(did)`：获取设备即时属性与运行状态；
    - `setDeviceOn(did, boolean)`：快速开启或关闭指定设备；
    - `isLogin()`：验证当前用户登录态。
- **通道 2：HyperMind 专属云端 API**
  - 端点：`/llm/assistant/v1/hypermind/list`（查询当前待处理习惯建议）；
  - 执行端点：`/llm/assistant/v1/hypermind/operate`（点击「执行一次」时向后端提交动作）；
  - 会话闭环：`/llm/assistant/v1/sessions/{id}/actions/{id}/complete`。

#### 模块四：小米运动健康 3.59 数据提取
- **存储介质**：SQLite 数据库 `/data/data/com.mi.health/databases/fitness.db`；
- **核心数据表查询逻辑**：
  - 睡眠分期：
    ```sql
    SELECT value, time, endTime FROM sleep_segment 
    WHERE isDeleted = 0 
    ORDER BY time DESC LIMIT 1;
    ```
  - 综合体能日报：
    ```sql
    SELECT value FROM daily_report 
    WHERE dataType = 'sleep' 
    ORDER BY timeInZero DESC LIMIT 1;
    ```
- **同步刷新触发**：在晨间简报生成前，向系统广播 `com.mi.health.widget.action.request.sync`，唤醒健康进程完成手环/手表数据就绪。

#### 模块五：超级小爱 8.3 语音合成与澎湃 AI 引擎
- **语音朗读（TTS）**：
  - Hook 目标：`com.miui.voiceassist` 内部的 `com.xiaomi.ai.api.SpeechSynthesizer`；
  - 行为：将聚合生成的简报口语文本转化为音频流输出，复用小爱官方音色；
- **智能意图感知**：
  - Hook 目标：`com.xiaomi.aicr`（澎湃 AI 引擎）中的 `com.xiaomi.aicr.aireco.intergrator.IntentionContentProvider` 与 `InstructionActionProvider`；
  - 拦截用户的主动习惯推荐并向 Now Brief 界面转发。

#### 模块六：系统时钟 18.31（`com.android.deskclock` - 黄金事件触发中枢）
- **触发时机感知**：
  - 监听广播 `action.alarm_cancel`（用户点击关闭晨间闹钟）、`action.snooze_cancel` 与 `android.intent.action.DISMISS_ALARM`；
  - 一旦捕获关闭闹钟事件，模块立即在后台触发晨间简报生成流水线（拉取睡眠、抓取天气、拉取 HyperMind 建议、计算通勤），确保用户拿起手机解锁时，锁屏焦点通知与简报卡片已完全就绪。
- **作息与就寝管理**：
  - 访问 `com.android.deskclock.alarm.bedtime.BedtimeProvider`，获取用户设定的就寝目标时间，与健康实际入睡时间进行闭环对比，在晚间或晨报中提供规律作息评价。

#### 模块七：系统天气 18.0（`com.miui.weather2` - 官方权威气象源）
- **数据通道**：直接查询已导出的 `com.miui.weather2.providers.WeatherProvider`（`content://weather/weather`）；
- **核心气象指标**：
  - 实时温度与体感温度；
  - 当天最高/最低温与温差变化（如“相比昨日降温 5℃，注意添衣”）；
  - 天气现象（晴/多云/雨/雪）与恶劣天气降水预警；
  - 空气质量指数（AQI）与紫外线强度，作为小爱语音播报的开头第一句。

#### 模块八：系统日历 18.0（`com.android.calendar` - 会议与差旅待办）
- **数据通道**：标准 `CalendarContract.Events` / `com.android.calendar` 数据提供者；
- **提取逻辑**：
  - 过滤当天 `00:00:00` 至 `23:59:59` 区间内的有效日程；
  - 提取事件标题、开始结束时间戳、地点（Location）；
  - 差旅场景感知：若日程包含机票/高铁信息，在简报中置顶展示差旅时间卡片。

#### 模块九：高德地图 17.02 系统定制版（`com.autonavi.minimap` - 实时通勤测算）
- **通勤数据通道**：
  - 接入高德地图的小米桌面/负一屏通勤组件协议（`IRouteCommuteWidgetService` / `RouteCommuteWidgetProvider`）；
  - 提取高德地图本地缓存的「家」与「公司」经纬度配置；
- **通勤输出指标**：
  - 晨间（家 ➔ 公司）或晚间（公司 ➔ 家）的实时预估驾车/公交耗时；
  - 路况拥堵标签（畅通 / 缓行 / 严重拥堵）与建议出发时间（如“路况畅通，预计用时 24 分钟，建议 08:35 前出发”）。

#### 模块十：系统智能助理 25.41（`com.miui.personalassistant` - 小爱建议与本地聚合总线）
- **核心定位**：
  - 承载「小爱建议」、负一屏与超级小组件分发的总线应用；
  - 它在本地直接维护了全系统已完成聚合清洗的即时生活数据，是 Now Brief 最富集的本地数据中继站。
- **本地数据库与结构化实体**：
  - `IotWidgetData`：米家 IoT 场景建议与反向操作按钮（含设备图标、反向执行参数 `iotReverseButtonData`）；
  - `travel_table_crgt` & `travel_table_focus_notify`：实时高铁车次（如 G1234）、检票口（如 12B）、候车厅、延误分钟数以及航班动态；
  - `AttendanceData`：上下班打卡状态与公司地理围栏预测（`isNearCompany`）；
  - `car_data`：小米汽车/车辆电量与连接状态；
  - `express.db`：菜鸟/京东快递包裹最新物流轨迹。
- **Now Brief 接入收益**：
  - 无需分别对 12306、航旅纵横或各快递 App 进行繁复的 Hook，直接复用智能助理本地数据库，一站式将高铁检票口、快递取件码和上下班打卡提醒聚合进全屏简报！

---

## 6. 开发者落地决策预留 (What's Left to the Builder)

以下工程实现细节留给具体开发者在编码阶段裁量：
1. **本地混淆动态定位库选型**：建议采用 `DexKit` 进行运行时方法与类名特征搜索，以兼容超级小爱不同子版本的细微混淆差异；
2. **离线缓存策略**：伴生 App 内部可使用 Room 构建轻量级 `NowBriefCache.db`，缓存当天的历史简报数据，支持离线或无网络时快速打开浏览；
3. **无活跃推荐时的兜底排版**：当 HyperMind 当前未产生习惯建议时，米家区域默认折叠或展示常用高频设备快捷开关。
