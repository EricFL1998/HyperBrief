package com.xiaomi.nowbrief.ui

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import com.xiaomi.nowbrief.data.model.BriefingData
import com.xiaomi.nowbrief.data.model.SleepCard
import com.xiaomi.nowbrief.data.model.WeatherCard
import com.xiaomi.nowbrief.data.source.BriefingPreferences
import com.xiaomi.nowbrief.data.source.BriefingRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

class BriefingViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val sharedPrefsMap = mutableMapOf<String, Any>()
    private val mockEditor = mockk<SharedPreferences.Editor>(relaxed = true)
    private val mockPrefs = mockk<SharedPreferences>(relaxed = true)
    private val mockContext = mockk<Context>(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { mockContext.getSharedPreferences(any(), any()) } returns mockPrefs
        every { mockPrefs.getBoolean(any<String>(), any()) } answers {
            (sharedPrefsMap[firstArg<String>()] as? Boolean) ?: secondArg<Boolean>()
        }
        every { mockPrefs.getString(any<String>(), any()) } answers {
            (sharedPrefsMap[firstArg<String>()] as? String) ?: secondArg<String?>()
        }
        every { mockEditor.putBoolean(any(), any()) } answers {
            sharedPrefsMap[firstArg<String>()] = secondArg<Boolean>()
            mockEditor
        }
        every { mockEditor.putString(any(), any()) } answers {
            sharedPrefsMap[firstArg<String>()] = secondArg<String>()
            mockEditor
        }
        every { mockEditor.apply() } answers { }
        every { mockPrefs.edit() } returns mockEditor
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `ViewModel 必须有 Application 单参构造供默认工厂实例化`() {
        val constructor = BriefingViewModel::class.java.getConstructor(Application::class.java)
        assertNotNull("缺少 (Application) 构造器会导致 activity 启动即崩", constructor)
    }

    @Test
    fun `首帧从缓存同步出图并标记示例数据`() {
        val application = mockk<Application>(relaxed = true)
        every { application.getSharedPreferences(any(), any()) } returns mockPrefs
        val repository = mockk<BriefingRepository>(relaxed = true)
        every { repository.getCachedBriefing() } returns BriefingData(
            cards = listOf(WeatherCard(), SleepCard()),
            speechText = "缓存播报",
            isSampleData = true
        )
        val preferences = BriefingPreferences(mockContext)

        val viewModel = BriefingViewModel(application, repository, preferences)
        val state = viewModel.uiState.value

        assertEquals(2, state.cards.size)
        assertEquals("缓存播报", state.speechText)
        assertEquals(true, state.isSampleData)
    }

    @Test
    fun `切换卡片可见性只过滤本地列表不再回读缓存`() {
        val application = mockk<Application>(relaxed = true)
        every { application.getSharedPreferences(any(), any()) } returns mockPrefs
        val repository = mockk<BriefingRepository>(relaxed = true)
        every { repository.getCachedBriefing() } returns BriefingData(
            cards = listOf(WeatherCard(), SleepCard()),
            speechText = "x"
        )
        val preferences = BriefingPreferences(mockContext)
        val viewModel = BriefingViewModel(application, repository, preferences)

        viewModel.toggleCardVisibility(BriefingPreferences.CARD_SLEEP, false)
        assertEquals(1, viewModel.uiState.value.cards.size)

        viewModel.toggleCardVisibility(BriefingPreferences.CARD_SLEEP, true)
        assertEquals(2, viewModel.uiState.value.cards.size)

        verify(exactly = 1) { repository.getCachedBriefing() }
    }

    @Test
    fun `静音状态持久化并回写到状态流`() {
        val application = mockk<Application>(relaxed = true)
        every { application.getSharedPreferences(any(), any()) } returns mockPrefs
        val repository = mockk<BriefingRepository>(relaxed = true)
        every { repository.getCachedBriefing() } returns BriefingData()
        val preferences = BriefingPreferences(mockContext)
        val viewModel = BriefingViewModel(application, repository, preferences)

        viewModel.setVoiceMuted(true)

        assertEquals(true, viewModel.uiState.value.voiceMuted)
        assertEquals(true, preferences.voiceMuted)
    }
}
