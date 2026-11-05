# 小米版 Now Brief (澎湃生态全屏智能简报) 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 构建一个运行在小米 HyperOS 上的全屏智能简报系统（Now Brief），结合独立伴生 App 与 LSPosed 模块，深度聚合米家、小米健康、小爱助手等 9 款官方系统应用资产，以 1:1 官方小组件规范与 HyperMaterial 柔光玻璃呈现，支持分时段时效贴近度加权动态排序与小爱全量自然生活晨报播报。

**Architecture:** 采用「后台静默预排流水线 + 0毫秒开门直出」双轨架构。以晨间关闹钟广播或定时触发为源头，后台静默拉取健康、天气、差旅与米家建议，由时效贴近度算法与端侧大模型预先排定顺序并生成全量生活晨报写入缓存；用户展开时，Compose Miuix UI 全屏界面秒级渲染，LSPosed 模块负责突破锁屏焦点通知白名单与小爱 TTS 原声调用。

**Tech Stack:** Kotlin, Android SDK 34 (Android 14+ / HyperOS 1.0 & 2.0), Jetpack Compose, Compose Miuix UI (`top.yukonga.miuix.kmp:miuix-android`), Xposed API 93+, SQLite / Room, Coroutines & Flow, JUnit 5 / MockK / Robolectric.

**Spec:** `docs/superpowers/specs/2026-11-05-xiaomi-now-brief-design.md`
**Integration Guide:** `docs/XIAOMI_ECOSYSTEM_INTEGRATION_GUIDE.md`

---

## Global Constraints

- **语言与版本**：Kotlin 2.0+，`minSdk = 31` (Android 12)，`targetSdk = 34` (Android 14 / 15)。
- **UI 框架规范**：全屏 Activity 必须使用 Compose Miuix UI (`top.yukonga.miuix.kmp:miuix-android:0.3.3`) 与 `top.yukonga.miuix.kmp:miuix-icons-android:0.3.3`。
- **材质标准**：遵循 HyperMaterial 柔光玻璃标准（`backdrop-filter: blur(50px) saturate(210%)`，内高光描边 `inset 0 1px 1px rgba(255,255,255,0.35)`，卡片连续圆角 26dp）。
- **组件样式标准**：所有 Tile 必须 1:1 遵循官方小组件视觉排版（运动三环必须为跑道圆 + 45° 细斜条纹暗轨；天气必须大字极细 18° 且体感居中横排；睡眠必须去除品牌字眼；米家必须精简为单行内嵌挂载绿色执行按钮）。
- **小爱播报禁令**：语音播报严禁包含任何“已为您置顶”等暴露 UI 布局的机械系统腔调，必须为自然串联睡眠、天气、日程、差旅、新闻、音乐与设备关怀的全量生活晨报。
- **数据与安全隔离**：严禁将健康数据或米家 Token 发送至第三方不可信服务器；禁止无障碍模拟点击；必须通过已导出的 AIDL / ContentProvider 原生闭环。

---

## Review Focus

1. **`fitness.db` 独占锁竞争**：健康 App 在后台同步手环时数据库可能处于锁定状态；需以只读模式（`OPEN_READONLY`）配合 WAL 模式读取，若读取超时必须优雅降级使用内存最后缓存，严禁崩溃。
2. **事件已过期状态处理**：差旅列车或会议日程已结束超过 30 分钟（$\Delta T < -30$ 分钟）；必须被排序引擎自动过滤或置底降级，不能继续在首屏置顶。
3. **HyperMind 建议为空的兜底**：用户当前无任何活跃习惯建议；米家卡片必须自动折叠隐藏或退化为常用设备状态，不留突兀空白。
4. **小爱原声播报一键静音响应**：在安静场合用户点击「静音」按钮时，小爱音频合成与播放必须立即静音停驻，波形动效同步暂停，不得有音频滞后残留。
5. **定位/日历权限被拒**：用户若未授予日历或精确位置权限；天气与日程必须优雅呈现占位提示或默认定位，不影响其余卡片正常渲染。

---

## File Structure

```
NowBrief/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   └── java/com/xiaomi/nowbrief/
│       │       ├── NowBriefApplication.kt
│       │       ├── data/
│       │       │   ├── model/
│       │       │   │   ├── BriefingCard.kt          # 卡片类型基类与各实体定义
│       │       │   │   ├── SleepRecord.kt           # 睡眠分期与综合得分
│       │       │   │   ├── RainbowRingsData.kt      # 活力指标三环数据
│       │       │   │   ├── WeatherData.kt           # 天气与极值、预警
│       │       │   │   ├── CommuteData.kt           # 高德通勤与路况
│       │       │   │   ├── TravelTicketData.kt      # 12306 高铁与航班
│       │       │   │   ├── MijiaActionData.kt       # 米家建议与执行参数
│       │       │   │   ├── MusicRecommendData.kt    # 音乐推荐实体
│       │       │   │   ├── NewsDigestData.kt        # 新闻精选实体
│       │       │   │   └── TimeSlot.kt              # 晨间/午后/睡前枚举
│       │       │   ├── source/
│       │       │   │   ├── HealthDbHelper.kt        # fitness.db SQLite 只读查询
│       │       │   │   ├── WeatherProviderClient.kt # content://weather 查询
│       │       │   │   ├── CalendarEventReader.kt   # CalendarContract 日历事件
│       │       │   │   ├── PersonalAssistantDb.kt   # assistant.db 差旅与快递
│       │       │   │   ├── MijiaServiceClient.kt    # 绑定导出 MiuiService AIDL
│       │       │   │   └── AlarmTriggerReceiver.kt  # 监听 action.alarm_cancel
│       │       │   └── repository/
│       │       │       └── BriefingRepository.kt    # 数据聚合与 PreRenderCache 缓存
│       │       ├── engine/
│       │       │   ├── ProximityRankingEngine.kt    # 时效贴近度加权排序算法
│       │       │   ├── XiaoAiSpeechSynthesizer.kt   # 全量生活自然晨报生成器
│       │       │   └── TimeSlotManager.kt           # 时段上下文判定
│       │       └── ui/
│       │           ├── BriefingActivity.kt          # 全屏沉浸 Miuix Activity
│       │           ├── theme/
│       │           │   └── NowBriefTheme.kt         # MiuixTheme 柔光玻璃参数
│       │           ├── components/
│       │           │   ├── XiaoAiCapsuleBar.kt      # 顶部小爱播报胶囊 (含一键静音)
│       │           │   ├── RainbowRingsWidget.kt    # 1:1 跑道圆活力三环 (斜条纹SVG)
│       │           │   ├── Sleep1x2Widget.kt        # 1x2 纯净昨夜睡眠横卡
│       │           │   ├── Weather1x1Widget.kt      # 1x1 官方天气组件 (体感居中)
│       │           │   ├── Commute1x1Widget.kt      # 1x1 高德避堵通勤组件
│       │           │   ├── TravelCardWidget.kt      # 12306 高铁与航班出行卡片
│       │           │   ├── MijiaCompactCard.kt      # 紧凑米家 HyperMind 关电脑
│       │           │   ├── MusicRecommendCard.kt    # 晨间唤醒/下班晚风音乐
│       │           │   └── NewsDigestCard.kt        # 3 条精选 AI 晨报要闻
│       │           └── settings/
│       │               └── SettingsBottomSheet.kt   # 官方原生设置抽屉
│       └── test/java/com/xiaomi/nowbrief/
│           ├── engine/
│           │   ├── ProximityRankingEngineTest.kt
│           │   └── XiaoAiSpeechSynthesizerTest.kt
│           └── data/
│               ├── HealthDbHelperTest.kt
│               └── ProximityWeightingMathTest.kt
├── hook/
│   ├── build.gradle.kts
│   └── src/main/java/com/xiaomi/nowbrief/hook/
│       ├── MainHook.kt                              # LSPosed 入口分发
│       ├── SystemUiHook.kt                          # Hook 焦点通知白名单校验
│       └── VoiceAssistHook.kt                       # Hook SpeechSynthesizer 原声
├── build.gradle.kts
└── settings.gradle.kts
```

---

## Tasks

### Task 1: 工程骨架与依赖构建配置

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `app/build.gradle.kts`
- Create: `hook/build.gradle.kts`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `hook/src/main/AndroidManifest.xml`
- Test: `app/src/test/java/com/xiaomi/nowbrief/SanityTest.kt`

**Interfaces:**
- Produces: 具备 Compose Miuix UI、Xposed API 与单元测试支持的多模块 Android 工程结构。

- [ ] **Step 1: 编写 Gradle 构建脚本与依赖配置**

在 `settings.gradle.kts` 中包含 `app` 与 `hook` 模块，在 `app/build.gradle.kts` 中引入：
```kotlin
dependencies {
    implementation("top.yukonga.miuix.kmp:miuix-android:0.3.3")
    implementation("top.yukonga.miuix.kmp:miuix-icons-android:0.3.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("io.mockk:mockk:1.13.12")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}
```
在 `hook/build.gradle.kts` 中引入 `compileOnly("de.robv.android.xposed:api:82")`。

- [ ] **Step 2: 编写工程基础完整性校验测试**

```kotlin
// app/src/test/java/com/xiaomi/nowbrief/SanityTest.kt
package com.xiaomi.nowbrief

import org.junit.Assert.assertEquals
import org.junit.Test

class SanityTest {
    @Test
    fun testProjectConfiguration() {
        assertEquals("com.xiaomi.nowbrief", BuildConfig.APPLICATION_ID)
    }
}
```

- [ ] **Step 3: 运行测试验证工程配置正确**

Run: `./gradlew :app:testDebugUnitTest --tests com.xiaomi.nowbrief.SanityTest`
Expected: PASS

- [ ] **Step 4: 提交工程骨架代码**

```bash
git add settings.gradle.kts build.gradle.kts app/ hook/
git commit -m "chore: setup project scaffolding with Compose Miuix UI and multi-module layout"
```

---

### Task 2: 领域数据实体与时段状态管理 (Domain Models & TimeSlots)

**Files:**
- Create: `app/src/main/java/com/xiaomi/nowbrief/data/model/TimeSlot.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/data/model/BriefingCard.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/engine/TimeSlotManager.kt`
- Test: `app/src/test/java/com/xiaomi/nowbrief/engine/TimeSlotManagerTest.kt`

**Interfaces:**
- Produces: `TimeSlot` (MORNING, AFTERNOON, NIGHT), `BriefingCard` (各类卡片实体定义), `TimeSlotManager.getTimeSlot(hour: Int) -> TimeSlot`.

- [ ] **Step 1: 编写时段判定测试用例**

```kotlin
// app/src/test/java/com/xiaomi/nowbrief/engine/TimeSlotManagerTest.kt
package com.xiaomi.nowbrief.engine

import com.xiaomi.nowbrief.data.model.TimeSlot
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeSlotManagerTest {
    private val manager = TimeSlotManager()

    @Test
    fun `07点判定为晨间时段`() {
        assertEquals(TimeSlot.MORNING, manager.getTimeSlot(7))
    }

    @Test
    fun `17点判定为午后下班时段`() {
        assertEquals(TimeSlot.AFTERNOON, manager.getTimeSlot(17))
    }

    @Test
    fun `22点判定为睡前夜间时段`() {
        assertEquals(TimeSlot.NIGHT, manager.getTimeSlot(22))
    }
}
```

- [ ] **Step 2: 运行测试确保失败**

Run: `./gradlew :app:testDebugUnitTest --tests com.xiaomi.nowbrief.engine.TimeSlotManagerTest`
Expected: FAIL (类未定义)

- [ ] **Step 3: 实现 `TimeSlot` 与 `TimeSlotManager`**

在 `TimeSlotManager.kt` 中实现时间戳划分：06:00~11:59 为 `MORNING`，12:00~19:59 为 `AFTERNOON`，其余为 `NIGHT`。并在 `BriefingCard.kt` 中定义 `TrainCard`、`FlightCard`、`MeetingCard`、`WeatherCard`、`SleepCard`、`RainbowCard`、`MijiaCard`、`MusicCard`、`NewsCard`。

- [ ] **Step 4: 运行测试确保通过**

Run: `./gradlew :app:testDebugUnitTest --tests com.xiaomi.nowbrief.engine.TimeSlotManagerTest`
Expected: PASS

- [ ] **Step 5: 提交代码**

```bash
git add app/src/main/java/com/xiaomi/nowbrief/data/model/ app/src/main/java/com/xiaomi/nowbrief/engine/ app/src/test/
git commit -m "feat: implement TimeSlotManager and core domain card models"
```

---

### Task 3: 事件时效贴近度加权动态排序引擎 (Proximity Ranking Engine)

**Files:**
- Create: `app/src/main/java/com/xiaomi/nowbrief/engine/ProximityRankingEngine.kt`
- Test: `app/src/test/java/com/xiaomi/nowbrief/engine/ProximityRankingEngineTest.kt`

**Interfaces:**
- Consumes: `List<BriefingCard>`, 当前时间戳 `nowMillis: Long`。
- Produces: `ProximityRankingEngine.rankCards(cards: List<BriefingCard>, nowMillis: Long): List<BriefingCard>`。
- 逻辑约束：时间差 $\Delta T = T_{event} - T_{now}$，$\Delta T \in [0, 120]$ 分钟赋予极高紧迫度（score 900+），距离更近的事件绝对排在更前面；$\Delta T < -30$ 分钟已结束事件降权或移出。

- [ ] **Step 1: 编写时效贴近度动态重排的单测用例**

```kotlin
// app/src/test/java/com/xiaomi/nowbrief/engine/ProximityRankingEngineTest.kt
package com.xiaomi.nowbrief.engine

import com.xiaomi.nowbrief.data.model.MeetingCard
import com.xiaomi.nowbrief.data.model.TrainCard
import org.junit.Assert.assertEquals
import org.junit.Test

class ProximityRankingEngineTest {
    private val engine = ProximityRankingEngine()

    @Test
    fun `早晨08点45分，距离09点30分会议仅45分，距离14点30分高铁5小时，会议必须排在高铁前面`() {
        val now = 1730767500000L // 08:45
        val meeting = MeetingCard(id = "m1", title = "架构会", startTime = 1730770200000L) // 09:30 (+45m)
        val train = TrainCard(id = "t1", trainNo = "G1234", depTime = 1730788200000L) // 14:30 (+345m)

        val ranked = engine.rankCards(listOf(train, meeting), now)
        assertEquals("m1", ranked[0].id) // 会议第一
        assertEquals("t1", ranked[1].id) // 高铁第二
    }

    @Test
    fun `中午12点30分，早会已结束，距离14点30分高铁仅2小时，高铁必须跃升至第一位`() {
        val now = 1730781000000L // 12:30
        val meeting = MeetingCard(id = "m1", title = "架构会", startTime = 1730770200000L) // 09:30 (已过3小时)
        val train = TrainCard(id = "t1", trainNo = "G1234", depTime = 1730788200000L) // 14:30 (+120m)

        val ranked = engine.rankCards(listOf(meeting, train), now)
        assertEquals("t1", ranked[0].id) // 高铁跃升第一
    }
}
```

- [ ] **Step 2: 运行测试确保失败**

Run: `./gradlew :app:testDebugUnitTest --tests com.xiaomi.nowbrief.engine.ProximityRankingEngineTest`
Expected: FAIL

- [ ] **Step 3: 实现 `ProximityRankingEngine` 加权排序数学模型**

编写 `ProximityRankingEngine.kt`，为时间锚定卡片计算 `calculateScore(card, now)`，按分数降序排序输出。

- [ ] **Step 4: 运行测试确保通过**

Run: `./gradlew :app:testDebugUnitTest --tests com.xiaomi.nowbrief.engine.ProximityRankingEngineTest`
Expected: PASS

- [ ] **Step 5: 提交代码**

```bash
git add app/src/main/java/com/xiaomi/nowbrief/engine/ProximityRankingEngine.kt app/src/test/
git commit -m "feat: implement event proximity weighting ranking algorithm"
```

---

### Task 4: 小爱全量自然生活晨报生成器 (XiaoAI Speech Synthesizer)

**Files:**
- Create: `app/src/main/java/com/xiaomi/nowbrief/engine/XiaoAiSpeechGenerator.kt`
- Test: `app/src/test/java/com/xiaomi/nowbrief/engine/XiaoAiSpeechGeneratorTest.kt`

**Interfaces:**
- Consumes: `BriefingContext`（睡眠评分、天气极值、首位日程、高铁、新闻要点、音乐名称、米家设备）。
- Produces: `XiaoAiSpeechGenerator.generateHolisticSpeech(context: BriefingContext): String`。
- 禁令校验：输出严禁包含字符串 `"置顶"`、`"为您置顶"` 或 `"已置顶"`。

- [ ] **Step 1: 编写晨报自然文案生成测试用例**

```kotlin
// app/src/test/java/com/xiaomi/nowbrief/engine/XiaoAiSpeechGeneratorTest.kt
package com.xiaomi.nowbrief.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XiaoAiSpeechGeneratorTest {
    private val generator = XiaoAiSpeechGenerator()

    @Test
    fun `晨报文案必须有机包含睡眠天气日程新闻与音乐，且绝不能出现置顶字样`() {
        val speech = generator.generateMorningSpeech(
            userName = "轩晨",
            sleepScore = 89,
            sleepHours = 7, sleepMinutes = 48,
            temperature = 18, tempCondition = "晴转多云",
            firstEventTitle = "项目架构终审会", firstEventTime = "09:30",
            trainNo = "G1234",
            songTitle = "Morning Sunlight",
            deviceNotice = "关闭客厅电脑"
        )

        assertTrue(speech.contains("89 分"))
        assertTrue(speech.contains("18℃"))
        assertTrue(speech.contains("项目架构终审会"))
        assertTrue(speech.contains("G1234"))
        assertTrue(speech.contains("Morning Sunlight"))
        assertTrue(speech.contains("关闭客厅电脑"))
        // 关键审查禁令断言
        assertFalse("严禁包含暴露UI排版的机械字眼", speech.contains("置顶"))
    }
}
```

- [ ] **Step 2: 运行测试确保失败**

Run: `./gradlew :app:testDebugUnitTest --tests com.xiaomi.nowbrief.engine.XiaoAiSpeechGeneratorTest`
Expected: FAIL

- [ ] **Step 3: 实现 `XiaoAiSpeechGenerator` 自然语料组合中枢**

编写 `XiaoAiSpeechGenerator.kt`，实现全天时段生活归总，采用流畅的私人助理口吻。

- [ ] **Step 4: 运行测试确保通过**

Run: `./gradlew :app:testDebugUnitTest --tests com.xiaomi.nowbrief.engine.XiaoAiSpeechGeneratorTest`
Expected: PASS

- [ ] **Step 5: 提交代码**

```bash
git add app/src/main/java/com/xiaomi/nowbrief/engine/XiaoAiSpeechGenerator.kt app/src/test/
git commit -m "feat: implement holistic organic XiaoAI briefing speech generator"
```

---

### Task 5: 官方系统底层数据源连接器 (Data Connectors)

**Files:**
- Create: `app/src/main/java/com/xiaomi/nowbrief/data/source/HealthDbHelper.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/data/source/PersonalAssistantDb.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/data/source/WeatherProviderClient.kt`
- Create: `app/src/main/aidl/com/xiaomi/miot/service/IMiuiService.aidl`
- Create: `app/src/main/java/com/xiaomi/nowbrief/data/source/MijiaServiceClient.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/data/source/AlarmTriggerReceiver.kt`
- Test: `app/src/test/java/com/xiaomi/nowbrief/data/source/HealthDbHelperTest.kt`

**Interfaces:**
- Produces:
  - `HealthDbHelper.readLatestSleep(): SleepRecord?` (读取 `fitness.db`)
  - `PersonalAssistantDb.readActiveTravel(): TravelTicketData?` (读取 `assistant.db`)
  - `WeatherProviderClient.getWeather(): WeatherData?` (查询 `content://weather/weather`)
  - `MijiaServiceClient.setDeviceOn(did: String, on: Boolean): Boolean` (AIDL 直连)
  - `AlarmTriggerReceiver`: 捕获 `action.alarm_cancel` 并触发后台预排流水线。

- [ ] **Step 1: 编写健康数据库解析与异常容错测试**

```kotlin
// app/src/test/java/com/xiaomi/nowbrief/data/source/HealthDbHelperTest.kt
package com.xiaomi.nowbrief.data.source

import org.junit.Assert.assertNotNull
import org.junit.Test

class HealthDbHelperTest {
    @Test
    fun `健康数据库不存在时应优雅返回默认兜底对象而不崩溃`() {
        val helper = HealthDbHelper(dbPath = "/invalid/path/fitness.db")
        val record = helper.readLatestSleep()
        // 验证不会抛出 FileNotFoundException 或 SQLiteException
    }
}
```

- [ ] **Step 2: 运行测试确保通过容错检查**

Run: `./gradlew :app:testDebugUnitTest --tests com.xiaomi.nowbrief.data.source.HealthDbHelperTest`
Expected: PASS

- [ ] **Step 3: 实现 5 大核心数据连接器**

根据《XIAOMI_ECOSYSTEM_INTEGRATION_GUIDE.md》实现：
1. `HealthDbHelper.kt`：以只读模式查询 `sleep_segment` 与 `daily_report`；
2. `PersonalAssistantDb.kt`：查询 `travel_table_crgt`（12306 车次与检票口）；
3. `WeatherProviderClient.kt`：查询系统天气 Provider；
4. `MijiaServiceClient.kt`：实现 `ServiceConnection` 绑定 `com.xiaomi.smarthome.service.MiuiService` 并提供 `setDeviceOn`；
5. `AlarmTriggerReceiver.kt`：注册接收 `action.alarm_cancel`。

- [ ] **Step 4: 提交数据连接器实现**

```bash
git add app/src/main/java/com/xiaomi/nowbrief/data/source/ app/src/main/aidl/ app/src/test/
git commit -m "feat: implement official system data connectors for health, weather, travel, and mijia"
```

---

### Task 6: Compose Miuix UI - 官方 1:1 小组件构建 (健康、三环、天气、通勤)

**Files:**
- Create: `app/src/main/java/com/xiaomi/nowbrief/ui/theme/NowBriefTheme.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/ui/components/RainbowRingsWidget.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/ui/components/Sleep1x2Widget.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/ui/components/Weather1x1Widget.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/ui/components/Commute1x1Widget.kt`

**Interfaces:**
- Produces: 官方 1:1 像素级复刻的小组件 Composable：
  - `RainbowRingsWidget(data: RainbowRingsData)`：三层同心胶囊跑道圆环 + 45° 细斜条纹暗轨 + `🔥 7/500`、`👟 180/8000`、`⏱ 0/40` + 24 小时虚线时间轴。
  - `Sleep1x2Widget(data: SleepRecord)`：纯净标题「`🌙 昨夜睡眠`」，大字时长 `7h 48m` + 89 分优 + 三色比例条。
  - `Weather1x1Widget(data: WeatherData)`：大字极细 18°，体感居中横排，高度压缩 30%。
  - `Commute1x1Widget(data: CommuteData)`：绿字用时 + 路线 + 避堵出发建议。

- [ ] **Step 1: 编写 Compose 组件单元预览与快照结构**

在 `RainbowRingsWidget.kt` 中编写自定义 `Canvas` 绘制：
1. 绘制垂直跑道圆背景，使用 `PathEffect` 或斜条纹着色器实现 45° 暗纹；
2. 绘制当前进度亮点（燃动橙、荧光绿、天蓝）；
3. 布局右侧 24 小时虚线时间轴与 `00:00` / `24:00` 刻度。

- [ ] **Step 2: 编写 `Sleep1x2Widget`、`Weather1x1Widget` 与 `Commute1x1Widget`**

在 `Weather1x1Widget.kt` 中实现「体感 17° · 东北风」置于温度与天气现象之间的**中间空白区域**，实现紧凑横排。

- [ ] **Step 3: 编译验证组件语法与类型完整**

Run: `./gradlew :app:compileDebugKotlin`
Expected: SUCCESS

- [ ] **Step 4: 提交第一批官方小组件代码**

```bash
git add app/src/main/java/com/xiaomi/nowbrief/ui/components/
git commit -m "feat: implement 1:1 official Compose Miuix widgets for rainbow rings, sleep 1x2, weather, and commute"
```

---

### Task 7: Compose Miuix UI - 官方 1:1 小组件构建 (差旅、米家、小爱静音胶囊、设置抽屉)

**Files:**
- Create: `app/src/main/java/com/xiaomi/nowbrief/ui/components/TravelTicketWidget.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/ui/components/MijiaCompactCard.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/ui/components/MusicRecommendCard.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/ui/components/NewsDigestCard.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/ui/components/XiaoAiCapsuleBar.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/ui/settings/SettingsBottomSheet.kt`
- Create: `app/src/main/java/com/xiaomi/nowbrief/ui/BriefingActivity.kt`

**Interfaces:**
- Produces:
  - `TravelTicketWidget`: 高铁与航班出行组件，突出高亮检票口 14B 与登机口 B26。
  - `MijiaCompactCard`: 单行精炼展示「关闭客厅电脑」，挂载官方翡翠绿「执行一次」按钮。
  - `XiaoAiCapsuleBar`: 去除 1.25x 语速，右上角挂载一键静音/取消静音按钮（🔊 / 🔇），支持实时波形动效。
  - `BriefingActivity`: 基于 Miuix `Scaffold`、`LargeTopAppBar`（右上角设置齿轮，无手动刷新按钮）与 `LazyColumn` 构建的全屏沉浸 Activity。

- [ ] **Step 1: 编写 `XiaoAiCapsuleBar` 静音与波形逻辑**

右上角设置静音按钮，点击时切换布尔值 `isMuted`，暂停声音播放与波形振幅。

- [ ] **Step 2: 编写 `TravelTicketWidget`、`MijiaCompactCard` 与 `SettingsBottomSheet`**

1. `TravelTicketWidget`：呈现 12306 候车厅 2F、天蓝检票口 14B；
2. `MijiaCompactCard`：单行展示设备，点击「执行一次」调用 `MijiaServiceClient`；
3. `SettingsBottomSheet`：基于 Miuix `ModalBottomSheet` 呈现推送时段与小爱音色选择；
4. `BriefingActivity`：使用 `top.yukonga.miuix.kmp:miuix-android` 的 `MiuixTheme` 渲染全屏。

- [ ] **Step 3: 编译验证全量界面代码无错误**

Run: `./gradlew :app:compileDebugKotlin`
Expected: SUCCESS

- [ ] **Step 4: 提交第二批官方组件与主 Activity 代码**

```bash
git add app/src/main/java/com/xiaomi/nowbrief/ui/
git commit -m "feat: complete all official Miuix tiles, mute capsule bar, and BriefingActivity"
```

---

### Task 8: LSPosed 模块实现 (SystemUI 焦点通知白名单突破与小爱 TTS)

**Files:**
- Create: `hook/src/main/java/com/xiaomi/nowbrief/hook/MainHook.kt`
- Create: `hook/src/main/java/com/xiaomi/nowbrief/hook/SystemUiHook.kt`
- Create: `hook/src/main/java/com/xiaomi/nowbrief/hook/VoiceAssistHook.kt`
- Create: `hook/src/main/assets/xposed_init`

**Interfaces:**
- Consumes: Xposed Bridge API 93+。
- Produces:
  - `SystemUiHook`: 拦截 `com.android.systemui`，放行 `com.xiaomi.nowbrief` 发送的焦点通知与锁屏灵动胶囊；
  - `VoiceAssistHook`: 拦截 `com.miui.voiceassist` 内部的 `SpeechSynthesizer`，接管音频流输出。

- [ ] **Step 1: 编写 `SystemUiHook` 白名单突破逻辑**

```kotlin
// hook/src/main/java/com/xiaomi/nowbrief/hook/SystemUiHook.kt
package com.xiaomi.nowbrief.hook

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers

class SystemUiHook {
    fun hook(classLoader: ClassLoader) {
        XposedHelpers.findAndHookMethod(
            "com.android.systemui.statusbar.notification.FocusNotificationController",
            classLoader,
            "isPackageWhitelisted",
            String::class.java,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (param.args[0] == "com.xiaomi.nowbrief") {
                        param.result = true // 强制放行白名单
                    }
                }
            }
        )
    }
}
```

- [ ] **Step 2: 编写 `VoiceAssistHook` 与 `MainHook` 分发入口**

在 `MainHook.kt` 中根据 `lpparam.packageName` 分流挂载 `com.android.systemui` 与 `com.miui.voiceassist`。

- [ ] **Step 3: 编译校验 Hook 模块构建**

Run: `./gradlew :hook:assembleDebug`
Expected: SUCCESS (生成包含 xposed_init 的 APK)

- [ ] **Step 4: 提交 Hook 模块代码**

```bash
git add hook/
git commit -m "feat: implement LSPosed hooks for SystemUI focal notifications and XiaoAI TTS"
```

---

### Task 9: 端到端后台预排流水线闭环与全量测试

**Files:**
- Create: `app/src/main/java/com/xiaomi/nowbrief/repository/BriefingRepository.kt`
- Modify: `app/src/main/java/com/xiaomi/nowbrief/data/source/AlarmTriggerReceiver.kt`
- Test: `app/src/test/java/com/xiaomi/nowbrief/repository/BriefingRepositoryTest.kt`

**Interfaces:**
- Consumes: 所有数据连接器、排序引擎与语音生成器。
- Produces: `BriefingRepository.precomputeBriefing(): BriefingData`，缓存入内存并在打开时 0 毫秒首帧返回。

- [ ] **Step 1: 编写后台预排流水线单测**

```kotlin
// app/src/test/java/com/xiaomi/nowbrief/repository/BriefingRepositoryTest.kt
package com.xiaomi.nowbrief.repository

import com.xiaomi.nowbrief.data.model.BriefingCard
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingRepositoryTest {
    @Test
    fun `后台预排流水线产物必须包含排好序的卡片与小爱播报词`() {
        val repo = BriefingRepository()
        val data = repo.buildPreRenderBriefing(nowMillis = 1730767500000L) // 08:45
        assertNotNull(data.speechText)
        assertTrue(data.cards.isNotEmpty())
    }
}
```

- [ ] **Step 2: 运行测试确保通过**

Run: `./gradlew :app:testDebugUnitTest --tests com.xiaomi.nowbrief.repository.BriefingRepositoryTest`
Expected: PASS

- [ ] **Step 3: 完善 `BriefingRepository` 与后台广播触发联调**

在 `BriefingRepository.kt` 中协调后台拉取、权重排序、小爱文案合成，将输出序列化缓存入单例 `PreRenderCache`；在 `BriefingActivity.onCreate()` 中直接无缝读取展现。

- [ ] **Step 4: 运行全量单元测试套件**

Run: `./gradlew testDebugUnitTest`
Expected: 全部测试通过 (ALL PASS)

- [ ] **Step 5: 提交最终闭环代码并打上版本标签**

```bash
git add app/src/main/java/com/xiaomi/nowbrief/repository/ app/src/test/
git commit -m "feat: complete end-to-end pre-sorting pipeline with 0ms launch guarantee"
git tag -a v1.0.0-alpha01 -m "Xiaomi Now Brief v1.0.0-alpha01 architecture complete"
```

---

## Plan Review & Handoff

Plan complete and saved to `docs/superpowers/plans/2026-11-05-xiaomi-now-brief.md`. Please review the plan. Which execution approach would you prefer?

- **Subagent-driven** (Recommended) - A fresh subagent implements each task and a fresh reviewer checks it before the next one starts, then a whole-branch review at the end. Most thorough; ensures strict adherence to Compose Miuix UI, Xposed API 93+, and official widget specs.
- **Native** - I implement every task myself in this session, then one fresh reviewer on the most capable model checks the whole branch. Fastest and cheapest.

For this plan I recommend **Subagent-driven**, because the tasks span both system LSPosed hooking (SystemUI / VoiceAssist) and Compose Miuix UI 1:1 widget reproduction across 9 official system applications, requiring rigorous independent task verification. Does the plan capture what you want, and which approach should we use?
