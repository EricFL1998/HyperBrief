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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
        systemUiHook.hook(mockClassLoader)
    }

    @Test
    fun focusNotificationHandler_whitelistsHyperBriefPackage() {
        val handler = FocusNotificationHandler()
        assertTrue(handler.isWhitelisted("io.github.ericfl1998.hyperbrief"))
    }

    @Test
    fun shortCircuit_booleanMethodWithOurPackage_returnsTrue() {
        val handler = FocusNotificationHandler()
        val method = ArrayList::class.java.getMethod("isEmpty")
        assertTrue(FocusNotificationShortCircuit.shouldShortCircuitHandler(handler, method, arrayOf("io.github.ericfl1998.hyperbrief")))
    }

    @Test
    fun shortCircuit_nonBooleanMethod_neverWritesResult() {
        val handler = FocusNotificationHandler()
        // String.length() 返回 int，写成 Boolean 会导致 SystemUI ClassCastException
        val intMethod = String::class.java.getMethod("length")
        assertFalse(FocusNotificationShortCircuit.shouldShortCircuitHandler(handler, intMethod, arrayOf("io.github.ericfl1998.hyperbrief")))

        val voidMethod = StringBuilder::class.java.getMethod("trimToSize")
        assertFalse(FocusNotificationShortCircuit.shouldShortCircuitHandler(handler, voidMethod, arrayOf("io.github.ericfl1998.hyperbrief")))
    }

    @Test
    fun shortCircuit_otherPackageOrNullArgs_returnsFalse() {
        val handler = FocusNotificationHandler()
        val method = ArrayList::class.java.getMethod("isEmpty")
        assertFalse(FocusNotificationShortCircuit.shouldShortCircuitHandler(handler, method, arrayOf("com.example.other")))
        assertFalse(FocusNotificationShortCircuit.shouldShortCircuitHandler(handler, method, null))
    }

    @Test
    fun focusNotificationHandler_doesNotWhitelistOtherPackages() {
        val handler = FocusNotificationHandler()
        assertFalse(handler.isWhitelisted("com.example.otherapp"))
        assertFalse(handler.isWhitelisted(null))
    }
}
