package com.xiaomi.nowbrief.hook

import de.robv.android.xposed.XposedBridge
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Before
import org.junit.Test

class SystemUiHookTest {

    private lateinit var systemUiHook: SystemUiHook

    @Before
    fun setUp() {
        mockkStatic(XposedBridge::class)
        every { XposedBridge.log(any<String>()) } just runs
        every { XposedBridge.log(any<Throwable>()) } just runs

        systemUiHook = SystemUiHook()
    }

    @After
    fun tearDown() {
        clearAllMocks()
        unmockkStatic(XposedBridge::class)
    }

    @Test
    fun hook_withMockClassLoader_doesNotThrowEvenWhenClassesNotFound() {
        val mockClassLoader = mockk<ClassLoader>(relaxed = true)
        // Should catch any ClassNotFound / Stub errors defensively without throwing
        systemUiHook.hook(mockClassLoader)
    }
}
