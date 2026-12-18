package io.github.ericfl1998.hyperbrief.hook

import de.robv.android.xposed.XposedBridge
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VoiceAssistHookTest {

    private lateinit var voiceAssistHook: VoiceAssistHook

    @Before
    fun setUp() {
        mockkStatic(XposedBridge::class)
        every { XposedBridge.log(any<String>()) } just runs
        every { XposedBridge.log(any<Throwable>()) } just runs

        VoiceAssistHookConfig.reset()
        voiceAssistHook = VoiceAssistHook()
    }

    @After
    fun tearDown() {
        VoiceAssistHookConfig.reset()
        clearAllMocks()
        unmockkStatic(XposedBridge::class)
    }

    @Test
    fun hook_withMockClassLoader_doesNotThrowEvenWhenClassesNotFound() {
        val testClassLoader = java.net.URLClassLoader(emptyArray(), java.lang.ClassLoader.getSystemClassLoader())
        voiceAssistHook.hook(testClassLoader)
    }

    @Test
    fun speechHandler_whenMuted_returnsMuteAction() {
        val handler = VoiceAssistSpeechHandler()
        VoiceAssistHookConfig.isMuted = true

        val action = handler.processSpeak("早上好，为您播报今日简报")

        assertEquals(SpeakAction.Mute, action)
    }

    @Test
    fun speechHandler_whenOverrideProvided_returnsOverrideAction() {
        val handler = VoiceAssistSpeechHandler()
        VoiceAssistHookConfig.speechOverride = "自定义早报插播"

        val action = handler.processSpeak("原始播报内容")

        assertEquals(SpeakAction.Override("自定义早报插播"), action)
    }

    @Test
    fun speechHandler_whenInterceptorConfigured_returnsInterceptedText() {
        val handler = VoiceAssistSpeechHandler()
        VoiceAssistHookConfig.speechInterceptor = { text -> "【小爱】$text" }

        val action = handler.processSpeak("多云 18 度")

        assertEquals(SpeakAction.Override("【小爱】多云 18 度"), action)
    }

    @Test
    fun speechHandler_default_returnsPassThrough() {
        val handler = VoiceAssistSpeechHandler()
        val action = handler.processSpeak("多云 18 度")

        assertEquals(SpeakAction.PassThrough, action)
    }
}
