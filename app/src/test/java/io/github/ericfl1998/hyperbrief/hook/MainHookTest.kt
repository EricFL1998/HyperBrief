package io.github.ericfl1998.hyperbrief.hook

import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.After
import org.junit.Before
import org.junit.Test

class MainHookTest {

    private lateinit var mockSystemUiHook: SystemUiHook
    private lateinit var mockVoiceAssistHook: VoiceAssistHook
    private lateinit var mockDeskClockHook: DeskClockHook
    private lateinit var mockHyperMindHook: HyperMindHook
    private lateinit var mockAmapHook: AmapCommuteHook
    private lateinit var mockHealthWidgetHook: HealthWidgetHook
    private lateinit var mainHook: MainHook

    @Before
    fun setUp() {
        mockkStatic(XposedBridge::class)
        every { XposedBridge.log(any<String>()) } just runs
        every { XposedBridge.log(any<Throwable>()) } just runs

        mockSystemUiHook = mockk(relaxed = true)
        mockVoiceAssistHook = mockk(relaxed = true)
        mockDeskClockHook = mockk(relaxed = true)
        mockHyperMindHook = mockk(relaxed = true)
        mockAmapHook = mockk(relaxed = true)
        mockHealthWidgetHook = mockk(relaxed = true)
        mainHook = MainHook(
            mockSystemUiHook,
            mockVoiceAssistHook,
            mockDeskClockHook,
            mockHyperMindHook,
            mockAmapHook,
            mockHealthWidgetHook
        )
    }

    @After
    fun tearDown() {
        clearAllMocks()
        unmockkStatic(XposedBridge::class)
    }

    private fun createLoadPackageParam(
        pkgName: String,
        classLoader: ClassLoader,
    ): XC_LoadPackage.LoadPackageParam {
        val param = mockk<XC_LoadPackage.LoadPackageParam>(relaxed = true)
        param.packageName = pkgName
        param.classLoader = classLoader
        return param
    }

    @Test
    fun handleLoadPackage_whenPackageIsSystemUi_invokesSystemUiHook() {
        val mockClassLoader = mockk<ClassLoader>(relaxed = true)
        val param = createLoadPackageParam("com.android.systemui", mockClassLoader)

        mainHook.handleLoadPackage(param)

        verify(exactly = 1) { mockSystemUiHook.hook(mockClassLoader) }
        verify(exactly = 0) { mockVoiceAssistHook.hook(any()) }
    }

    @Test
    fun handleLoadPackage_whenPackageIsVoiceAssist_invokesVoiceAssistHook() {
        val mockClassLoader = mockk<ClassLoader>(relaxed = true)
        val param = createLoadPackageParam("com.miui.voiceassist", mockClassLoader)

        mainHook.handleLoadPackage(param)

        verify(exactly = 1) { mockVoiceAssistHook.hook(mockClassLoader) }
        verify(exactly = 0) { mockSystemUiHook.hook(any()) }
    }

    @Test
    fun handleLoadPackage_whenPackageIsAicr_invokesHyperMindHook() {
        val mockClassLoader = mockk<ClassLoader>(relaxed = true)
        val param = createLoadPackageParam("com.xiaomi.aicr", mockClassLoader)

        mainHook.handleLoadPackage(param)

        verify(exactly = 1) { mockHyperMindHook.hook(mockClassLoader) }
        verify(exactly = 0) { mockAmapHook.hook(any()) }
    }

    @Test
    fun handleLoadPackage_whenPackageIsAmap_invokesAmapHook() {
        val mockClassLoader = mockk<ClassLoader>(relaxed = true)
        val param = createLoadPackageParam("com.autonavi.minimap", mockClassLoader)

        mainHook.handleLoadPackage(param)

        verify(exactly = 1) { mockAmapHook.hook(mockClassLoader) }
        verify(exactly = 0) { mockHyperMindHook.hook(any()) }
    }

    @Test
    fun handleLoadPackage_whenPackageIsHealth_invokesHealthWidgetHook() {
        val mockClassLoader = mockk<ClassLoader>(relaxed = true)
        val param = createLoadPackageParam("com.mi.health", mockClassLoader)

        mainHook.handleLoadPackage(param)

        verify(exactly = 1) { mockHealthWidgetHook.hook(mockClassLoader) }
    }

    @Test
    fun handleLoadPackage_whenPackageIsHeytapHealth_invokesHealthWidgetHook() {
        val mockClassLoader = mockk<ClassLoader>(relaxed = true)
        val param = createLoadPackageParam("com.heytap.health", mockClassLoader)

        mainHook.handleLoadPackage(param)

        verify(exactly = 1) { mockHealthWidgetHook.hook(mockClassLoader, "oppo") }
    }

    @Test
    fun handleLoadPackage_whenPackageIsVivoHealth_invokesHealthWidgetHook() {
        val mockClassLoader = mockk<ClassLoader>(relaxed = true)
        val param = createLoadPackageParam("com.vivo.health", mockClassLoader)

        mainHook.handleLoadPackage(param)

        verify(exactly = 1) { mockHealthWidgetHook.hook(mockClassLoader, "vivo") }
    }

    @Test
    fun handleLoadPackage_whenPackageIsOther_doesNotInvokeAnyHook() {
        val mockClassLoader = mockk<ClassLoader>(relaxed = true)
        val param = createLoadPackageParam("com.android.settings", mockClassLoader)

        mainHook.handleLoadPackage(param)

        verify(exactly = 0) { mockSystemUiHook.hook(any()) }
        verify(exactly = 0) { mockVoiceAssistHook.hook(any()) }
        verify(exactly = 0) { mockDeskClockHook.hook(any()) }
        verify(exactly = 0) { mockHyperMindHook.hook(any()) }
        verify(exactly = 0) { mockAmapHook.hook(any()) }
    }

    @Test
    fun handleLoadPackage_whenParamIsNull_doesNotCrash() {
        mainHook.handleLoadPackage(null)

        verify(exactly = 0) { mockSystemUiHook.hook(any()) }
        verify(exactly = 0) { mockVoiceAssistHook.hook(any()) }
        verify(exactly = 0) { mockDeskClockHook.hook(any()) }
    }

    @Test
    fun handleLoadPackage_whenSystemUiHookThrows_doesNotPropagateException() {
        val mockClassLoader = mockk<ClassLoader>(relaxed = true)
        val param = createLoadPackageParam("com.android.systemui", mockClassLoader)
        every { mockSystemUiHook.hook(any()) } throws RuntimeException("SystemUI hook failure")

        // Should not throw
        mainHook.handleLoadPackage(param)

        verify(exactly = 1) { mockSystemUiHook.hook(mockClassLoader) }
    }

    @Test
    fun handleLoadPackage_whenVoiceAssistHookThrows_doesNotPropagateException() {
        val mockClassLoader = mockk<ClassLoader>(relaxed = true)
        val param = createLoadPackageParam("com.miui.voiceassist", mockClassLoader)
        every { mockVoiceAssistHook.hook(any()) } throws RuntimeException("VoiceAssist hook failure")

        // Should not throw
        mainHook.handleLoadPackage(param)

        verify(exactly = 1) { mockVoiceAssistHook.hook(mockClassLoader) }
    }
}
