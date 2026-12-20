package io.github.ericfl1998.hyperbrief.hook

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import io.github.ericfl1998.hyperbrief.data.source.KeyguardOverlayContract
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

/**
 * 锁屏快捷方式打开 HyperBrief 时，Activity 会通过 showWhenLocked 遮挡锁屏。
 * MIUI 检测到 keyguard 被遮挡会关闭全屏息屏显示，退回经典黑色 AOD。
 * 这里在 HyperBrief 锁屏浮层期间忽略这次遮挡，让系统保留用户设置的全屏 AOD 样式。
 */
object KeyguardAodHook {
    private data class PendingOcclusion(
        val method: java.lang.reflect.Method,
        val target: WeakReference<Any>
    )

    @Volatile
    private var overlayActive = false
    private var receiverRegistered = false
    private val pendingOcclusions = CopyOnWriteArrayList<PendingOcclusion>()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == KeyguardOverlayContract.ACTION_STATE_CHANGED) {
                overlayActive = intent.getBooleanExtra(KeyguardOverlayContract.EXTRA_ACTIVE, false)
                Lx.log("[HyperBrief-Hook] HyperBrief keyguard overlay active=$overlayActive")
                if (overlayActive) {
                    resetPendingOcclusions()
                }
            }
        }
    }

    fun hook(classLoader: ClassLoader) {
        registerOverlayReceiver()
        hookApplicationCreate(classLoader)
        hookOcclusionCallback(
            "com.android.keyguard.injector.DozeServiceHostInjector\$initialize\$2",
            classLoader,
            "DozeServiceHostInjector"
        )
        hookOcclusionCallback(
            "com.android.keyguard.fullaod.MiuiFullAodManager\$6",
            classLoader,
            "MiuiFullAodManager"
        )
        hookOcclusionCallback(
            "com.android.keyguard.panel.KeyguardPanelViewController\$keyguardUpdateMonitorInjectorCallback\$1",
            classLoader,
            "KeyguardPanelViewController"
        )
    }

    private fun hookApplicationCreate(classLoader: ClassLoader) {
        val handle = Lx.hookMethod(
            "com.android.systemui.application.impl.SystemUIApplicationImpl",
            classLoader,
            "onCreate"
        ) { chain ->
            val result = chain.proceed()
            registerOverlayReceiver(chain.thisObject as? Application)
            result
        }
        if (handle != null) {
            Lx.log("[HyperBrief-Hook] Hooked SystemUIApplication onCreate for keyguard overlay receiver")
        } else {
            Lx.log("[HyperBrief-Hook] SystemUIApplication onCreate hook failed")
        }
    }

    private fun registerOverlayReceiver(app: Application? = Lx.currentApplication()) {
        if (receiverRegistered) return
        if (app == null) {
            Lx.log("[HyperBrief-Hook] Keyguard overlay receiver skipped: no application")
            return
        }
        runCatching {
            val filter = IntentFilter(KeyguardOverlayContract.ACTION_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                app.registerReceiver(receiver, filter)
            }
            receiverRegistered = true
            Lx.log("[HyperBrief-Hook] Keyguard overlay receiver registered")
        }.onFailure {
            Lx.log("[HyperBrief-Hook] Keyguard overlay receiver failed: ${it.message}")
        }
    }

    private fun hookOcclusionCallback(className: String, classLoader: ClassLoader, label: String) {
        val handle = Lx.hookMethod(
            className,
            classLoader,
            "onKeyguardOccludedChanged",
            arrayOf(Boolean::class.javaPrimitiveType!!)
        ) { chain ->
            val occluded = chain.args.firstOrNull() as? Boolean ?: false
            val thisObject = chain.thisObject
            when {
                !occluded -> {
                    if (thisObject != null) {
                        pendingOcclusions.removeAll { it.target.get() === thisObject }
                    }
                    chain.proceed()
                }
                overlayActive && thisObject != null -> {
                    Lx.log("[HyperBrief-Hook] Ignoring keyguard occlusion for HyperBrief overlay ($label)")
                    chain.proceedWith(thisObject, arrayOf<Any?>(false))
                }
                else -> {
                    val method = chain.executable as? java.lang.reflect.Method
                    if (method != null && thisObject != null) {
                        pendingOcclusions.removeAll { it.target.get() === thisObject }
                        pendingOcclusions.add(PendingOcclusion(method, WeakReference(thisObject)))
                    }
                    chain.proceed()
                }
            }
        }
        if (handle != null) {
            Lx.log("[HyperBrief-Hook] Hooked $label keyguard occlusion")
        } else {
            Lx.log("[HyperBrief-Hook] $label keyguard occlusion hook failed")
        }
    }

    private fun resetPendingOcclusions() {
        val pending = pendingOcclusions.toList()
        pendingOcclusions.clear()
        for (item in pending) {
            val target = item.target.get() ?: continue
            runCatching {
                item.method.isAccessible = true
                item.method.invoke(target, false)
                Lx.log("[HyperBrief-Hook] Reset keyguard occlusion for HyperBrief overlay")
            }.onFailure {
                Lx.log("[HyperBrief-Hook] Reset keyguard occlusion failed: ${it.message}")
            }
        }
    }
}
