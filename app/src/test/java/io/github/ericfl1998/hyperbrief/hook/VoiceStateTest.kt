package io.github.ericfl1998.hyperbrief.hook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceStateTest {

    @Test
    fun `主应用静音时 hook 返回 Mute`() {
        val handler = VoiceAssistSpeechHandler(remoteState = { VoiceState(muted = true) })
        assertEquals(SpeakAction.Mute, handler.processSpeak("原始播报"))
    }

    @Test
    fun `主应用插播文本时优先替换原文`() {
        val handler = VoiceAssistSpeechHandler(
            remoteState = { VoiceState(muted = false, speechOverride = "今日简报插播") }
        )
        assertEquals(SpeakAction.Override("今日简报插播"), handler.processSpeak("原始播报"))
    }

    @Test
    fun `主应用无状态时保持原样放行`() {
        val handler = VoiceAssistSpeechHandler(remoteState = { VoiceState() })
        assertEquals(SpeakAction.PassThrough, handler.processSpeak("多云 18 度"))
    }

    @Test
    fun `读取远端状态失败时不应崩溃`() {
        val handler = VoiceAssistSpeechHandler(remoteState = { throw IllegalStateException("no provider") })
        val action = handler.processSpeak("多云 18 度")
        assertTrue(action is SpeakAction.PassThrough)
    }
}
