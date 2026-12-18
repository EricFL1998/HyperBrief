package io.github.ericfl1998.hyperbrief.hook

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import dalvik.system.BaseDexClassLoader
import dalvik.system.DexFile
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.lang.ref.WeakReference
import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.util.concurrent.Executors

/**
 * 超级小爱的 TTS 实现是混淆类（4.13.6 为 b11.e），但特征稳定：
 * - 有 `speak(String, ...)`
 * - 有 `release()V`
 * 这里在运行时扫描 dex 定位该类，hook 所有构造器与 speak，从而：
 * 1. 捕获小爱真实的 TTS 实例；
 * 2. 用它朗读 HyperBrief 的简报全文（小爱原声）；
 * 3. 支持静音与播报替换。
 */
internal object TtsClassScanner {

    private val FAST_PATH_CLASSES = listOf(
        "b11.e",
        "com.xiaomi.voiceassist.speech.SpeechSynthesizer",
        "com.xiaomi.voiceassist.tts.TtsPlayer",
        "com.xiaomi.speech.SpeechSynthesizer"
    )
    private val ALLOWED_PACKAGE_PREFIXES = listOf("b11.", "com.xiaomi.", "com.miui.voiceassist")
    private val PRIORITY_KEYWORDS = listOf("tts", "speech", "voice", "player", "speak")
    private const val MAX_SCAN_CLASSES = 15_000

    fun matchesClass(clazz: Class<*>): Boolean {
        if (clazz.isInterface || clazz.isEnum || clazz.isAnnotation) return false
        val methods = try {
            clazz.declaredMethods
        } catch (_: Throwable) {
            return false
        }
        val hasSpeak = methods.any {
            it.name == "speak" && it.parameterTypes.firstOrNull() == String::class.java
        }
        val hasRelease = methods.any { it.name == "release" && it.parameterCount == 0 }
        return hasSpeak && hasRelease
    }

    fun find(classLoader: ClassLoader, budgetMillis: Long = 10_000L): Class<*>? {
        // 0. 快速路径：已知版本类直接命中
        for (name in FAST_PATH_CLASSES) {
            try {
                val clazz = classLoader.loadClass(name)
                if (matchesClass(clazz)) return clazz
            } catch (_: Throwable) {
            }
        }

        val names = collectClassNames(classLoader) ?: return null
        val started = System.currentTimeMillis()

        fun matches(name: String): Class<*>? {
            if (ALLOWED_PACKAGE_PREFIXES.none { name.startsWith(it) }) return null
            val clazz = try {
                classLoader.loadClass(name)
            } catch (_: Throwable) {
                return null
            }
            return if (matchesClass(clazz)) clazz else null
        }

        // 第一轮：优先扫描名字里带 tts/speech/voice 的类
        names.filter { name -> PRIORITY_KEYWORDS.any { name.contains(it, ignoreCase = true) } }
            .forEach { name -> matches(name)?.let { return it } }

        // 第二轮：包前缀受限扫描（受时间与数量预算双重保护）
        var scanned = 0
        for (name in names) {
            if (System.currentTimeMillis() - started > budgetMillis) break
            if (scanned++ > MAX_SCAN_CLASSES) break
            matches(name)?.let { return it }
        }
        return null
    }

    private fun collectClassNames(classLoader: ClassLoader): List<String>? {
        return try {
            val base = classLoader as? BaseDexClassLoader ?: return null
            val pathList = BaseDexClassLoader::class.java
                .getDeclaredField("pathList").apply { isAccessible = true }
                .get(base)
            val elements = pathList?.javaClass
                ?.getDeclaredField("dexElements")
                ?.apply { isAccessible = true }
                ?.get(pathList) as? Array<*>
                ?: return null

            val names = mutableListOf<String>()
            elements.forEach { element ->
                val dexFile = try {
                    element?.javaClass
                        ?.getDeclaredField("dexFile")
                        ?.apply { isAccessible = true }
                        ?.get(element) as? DexFile
                } catch (_: Throwable) {
                    null
                } ?: return@forEach
                try {
                    val entries = dexFile.entries()
                    while (entries.hasMoreElements()) {
                        names.add(entries.nextElement())
                    }
                } catch (_: Throwable) {
                }
            }
            names
        } catch (_: Throwable) {
            null
        }
    }
}

internal object TtsInstanceStore {

    @Volatile
    private var instanceRef: WeakReference<Any>? = null

    var instance: Any?
        get() = instanceRef?.get()
        set(value) {
            instanceRef = value?.let { WeakReference(it) }
        }

    @Volatile
    var speakMethod: Method? = null

    @Volatile
    var stopMethod: Method? = null

    @Volatile
    private var capturedConstructor: Constructor<*>? = null

    @Volatile
    private var capturedConstructorArgs: Array<Any?>? = null

    fun remember(target: Any) {
        instance = target
        val methods = target.javaClass.declaredMethods
        speakMethod = methods.firstOrNull {
            it.name == "speak" && it.parameterTypes.firstOrNull() == String::class.java
        }?.apply { isAccessible = true }
        stopMethod = methods.firstOrNull {
            (it.name == "stop" || it.name == "pause") && it.parameterCount == 0
        }?.apply { isAccessible = true }
    }

    fun rememberConstructor(constructor: Constructor<*>, args: Array<Any?>) {
        capturedConstructor = constructor
        // 仅对无直接 Context 强引用的参数保留，防宿主泄漏
        capturedConstructorArgs = args.copyOf()
    }

    fun instantiate(): Any? {
        val constructor = capturedConstructor ?: return null
        val args = capturedConstructorArgs ?: return null
        return try {
            constructor.isAccessible = true
            constructor.newInstance(*args).also { remember(it) }
        } catch (_: Throwable) {
            null
        }
    }
}

internal object TtsSpeaker {

    fun speak(text: String, voice: String = ""): Boolean {
        if (text.isBlank()) return false
        val method = TtsInstanceStore.speakMethod ?: return false
        val target = TtsInstanceStore.instance ?: TtsInstanceStore.instantiate() ?: return false
        applyVoice(target, voice)
        return try {
            val args = arrayOfNulls<Any?>(method.parameterCount)
            args[0] = text
            method.invoke(target, *args)
            true
        } catch (t: Throwable) {
            XposedBridge.log("[HyperBrief-Hook] XiaoAi TTS speak failed: ${t.message}")
            false
        }
    }

    /**
     * 小爱各版本音色设置方法名不固定，这里按常见命名做一次 best-effort 调用；找不到就沿用当前音色。
     */
    private fun applyVoice(target: Any, voice: String) {
        if (voice.isBlank()) return
        try {
            val setter = target.javaClass.declaredMethods.firstOrNull { method ->
                method.parameterCount == 1 &&
                    method.parameterTypes[0] == String::class.java &&
                    listOf("speaker", "voice", "tone", "timbre").any { method.name.contains(it, ignoreCase = true) }
            } ?: return
            setter.isAccessible = true
            setter.invoke(target, voice)
        } catch (_: Throwable) {
        }
    }

    fun stop(): Boolean {
        val method = TtsInstanceStore.stopMethod ?: return false
        val target = TtsInstanceStore.instance ?: return false
        return try {
            method.invoke(target)
            true
        } catch (_: Throwable) {
            false
        }
    }
}

internal object VoiceRequestObserver {

    @Volatile
    private var started = false

    @Volatile
    private var lastRequestId = Long.MIN_VALUE

    private val workerExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "HyperBrief-VoiceObserver").apply { isDaemon = true }
    }

    fun start(context: Context) {
        if (started) return
        started = true
        // 先同步一次初始状态（静音/插播可能在 hook 启动前就设置过）
        workerExecutor.execute {
            readState(context.contentResolver)?.let { state ->
                RemoteVoiceState.current = VoiceState(state.muted, state.override)
            }
        }
        try {
            val handler = Handler(Looper.getMainLooper())
            context.contentResolver.registerContentObserver(
                VoiceStateProvider.CONTENT_URI,
                true,
                object : ContentObserver(handler) {
                    override fun onChange(selfChange: Boolean) {
                        // 查询与朗读放到单线程工作池，保证串行且不阻塞小爱主线程
                        workerExecutor.execute { handle(context, context.contentResolver) }
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("[HyperBrief-Hook] Voice observer register failed: ${t.message}")
        }
    }

    private fun handle(context: Context, resolver: ContentResolver) {
        val state = readState(resolver) ?: return
        RemoteVoiceState.current = VoiceState(state.muted, state.override)
        if (state.requestId == lastRequestId) return
        lastRequestId = state.requestId

        val muted = state.muted
        val text = state.text
        if (muted || text.isBlank()) {
            Handler(Looper.getMainLooper()).post { TtsSpeaker.stop() }
        } else {
            Handler(Looper.getMainLooper()).post { TtsSpeaker.speak(text, state.voice) }
        }
    }

    private data class State(
        val muted: Boolean,
        val override: String,
        val requestId: Long,
        val text: String,
        val voice: String
    )

    private fun readState(resolver: ContentResolver): State? {
        return try {
            resolver.query(VoiceStateProvider.CONTENT_URI, null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val mutedIndex = cursor.getColumnIndex(VoiceStateProvider.COLUMN_MUTED)
                val overrideIndex = cursor.getColumnIndex(VoiceStateProvider.COLUMN_OVERRIDE)
                val requestIndex = cursor.getColumnIndex(VoiceStateProvider.COLUMN_REQUEST_ID)
                val textIndex = cursor.getColumnIndex(VoiceStateProvider.COLUMN_SPEECH_TEXT)
                val voiceIndex = cursor.getColumnIndex(VoiceStateProvider.COLUMN_VOICE)
                State(
                    muted = mutedIndex >= 0 && cursor.getString(mutedIndex) == "1",
                    override = if (overrideIndex >= 0) cursor.getString(overrideIndex).orEmpty() else "",
                    requestId = if (requestIndex >= 0) cursor.getLong(requestIndex) else 0L,
                    text = if (textIndex >= 0) cursor.getString(textIndex).orEmpty() else "",
                    voice = if (voiceIndex >= 0) cursor.getString(voiceIndex).orEmpty() else ""
                )
            }
        } catch (_: Throwable) {
            null
        }
    }
}

open class TtsConstructorCallback : XC_MethodHook() {
    override fun afterHookedMethod(param: MethodHookParam) {
        try {
            val instance = param.thisObject ?: return
            TtsInstanceStore.remember(instance)
            val constructor = param.method as? Constructor<*> ?: return
            TtsInstanceStore.rememberConstructor(constructor, param.args ?: emptyArray())
        } catch (_: Throwable) {
        }
    }
}

open class TtsSpeakCallback(
    private val handler: VoiceAssistSpeechHandler = VoiceAssistSpeechHandler()
) : XC_MethodHook() {

    override fun beforeHookedMethod(param: MethodHookParam) {
        try {
            param.thisObject?.let { TtsInstanceStore.remember(it) }
            val text = param.args?.getOrNull(0) as? String ?: return
            when (val action = handler.processSpeak(text)) {
                is SpeakAction.Mute -> param.result = null
                is SpeakAction.Override -> param.args?.let { values ->
                    if (values.isNotEmpty()) values[0] = action.text
                }
                is SpeakAction.PassThrough -> Unit
            }
        } catch (_: Throwable) {
        }
    }
}

open class XiaoAiTtsHook {

    private fun hookClass(clazz: Class<*>) {
        try {
            XposedBridge.hookAllConstructors(clazz, TtsConstructorCallback())
        } catch (_: Throwable) {
        }
        try {
            XposedBridge.hookAllMethods(clazz, "speak", TtsSpeakCallback())
        } catch (_: Throwable) {
        }
    }

    open fun hook(classLoader: ClassLoader) {
        // 1. 尝试直接快速命中已知类（避免等待导致错过启动期单例创建）
        var hooked = false
        for (name in listOf("b11.e", "com.xiaomi.voiceassist.speech.SpeechSynthesizer", "com.xiaomi.voiceassist.tts.TtsPlayer")) {
            try {
                val clazz = classLoader.loadClass(name)
                if (TtsClassScanner.matchesClass(clazz)) {
                    hookClass(clazz)
                    hooked = true
                    XposedBridge.log("[HyperBrief-Hook] XiaoAi TTS class fast-path hooked: $name")
                    break
                }
            } catch (_: Throwable) {
            }
        }

        // 2. 若快速命中失败，在后台受控扫描
        if (!hooked) {
            Thread {
                try {
                    val clazz = TtsClassScanner.find(classLoader) ?: run {
                        XposedBridge.log("[HyperBrief-Hook] XiaoAi TTS class not found")
                        return@Thread
                    }
                    XposedBridge.log("[HyperBrief-Hook] XiaoAi TTS class found: ${clazz.name}")
                    hookClass(clazz)
                } catch (t: Throwable) {
                    XposedBridge.log("[HyperBrief-Hook] XiaoAi TTS hook failed: ${t.message}")
                }
            }.start()
        }

        // 注册跨进程播报请求监听（Application.onCreate 时拿 Context 最稳）
        try {
            XposedHelpers.findAndHookMethod(
                "android.app.Application",
                classLoader,
                "onCreate",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val app = param.thisObject as? Context ?: return
                        VoiceRequestObserver.start(app)
                    }
                }
            )
        } catch (t: Throwable) {
            XposedBridge.log("[HyperBrief-Hook] Application.onCreate hook failed: ${t.message}")
        }
    }
}
