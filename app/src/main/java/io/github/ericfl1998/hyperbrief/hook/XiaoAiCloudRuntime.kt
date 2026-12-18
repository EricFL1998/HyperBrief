package io.github.ericfl1998.hyperbrief.hook

import android.content.Context
import io.github.ericfl1998.hyperbrief.data.source.LocalModelBackend
import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicBoolean

internal object XiaoAiCloudRuntime {
    private val serviceClasses = listOf("ep.j", "sp.j")
    private val backend = LocalModelBackend.XIAOAI

    fun generate(context: Context, loader: ClassLoader, requestId: String, prompt: String, deadline: Long) {
        val finished = AtomicBoolean(false)
        fun fail(error: Throwable) {
            if (finished.compareAndSet(false, true)) {
                val cause = error.cause ?: error
                XposedBridge.log("[HyperBrief-Hook] XiaoAi LLM failed: ${cause.javaClass.simpleName}, ${cause.message?.take(160)}")
                LocalModelRuntime.sendError(context, requestId, backend, cause.javaClass.simpleName)
            }
        }
        try {
            val serviceClass = serviceClasses.firstNotNullOfOrNull { name ->
                runCatching { Class.forName(name, false, loader) }.getOrNull()?.takeIf { clazz ->
                    clazz.methods.any { it.name == "generateText" && it.parameterCount == 7 && it.parameterTypes.last().name == "kotlin.coroutines.Continuation" }
                }
            } ?: error("Unsupported XiaoAi LLM version")
            val generate = serviceClass.methods.single { it.name == "generateText" && it.parameterCount == 7 }
            val constructor = serviceClass.constructors.single { it.parameterCount == 9 && it.parameterTypes.first() == Context::class.java }
            val background = constructor.parameterTypes[7].getField("BACKGROUND").get(null)
            val timeout = (deadline - System.currentTimeMillis() - 2_000L).coerceIn(1L, 35_000L)
            val service = constructor.newInstance(context, 0.3, 512, timeout, false, null, "HyperBrief", background, false)
            val continuationClass = generate.parameterTypes.last()
            val emptyContext = Class.forName("kotlin.coroutines.EmptyCoroutineContext", true, loader).getField("INSTANCE").get(null)
            val suspended = Class.forName("kotlin.coroutines.intrinsics.IntrinsicsKt", true, loader)
                .getMethod("getCOROUTINE_SUSPENDED").apply { isAccessible = true }.invoke(null)
            val throwOnFailure = Class.forName("kotlin.ResultKt", true, loader).getMethod("throwOnFailure", Any::class.java)
            fun complete(output: Any?) {
                if (finished.get()) return
                try {
                    throwOnFailure.invoke(null, output)
                    val text = output?.javaClass?.methods?.firstOrNull { it.name == "getText" && it.parameterCount == 0 }
                        ?.invoke(output) as? String
                    if (text.isNullOrBlank()) {
                        val errorType = output?.javaClass?.methods?.firstOrNull { it.name == "getErrorType" && it.parameterCount == 0 }
                            ?.invoke(output)?.toString().orEmpty()
                        error("XiaoAi LLM returned no text ($errorType)")
                    }
                    if (finished.compareAndSet(false, true)) LocalModelRuntime.sendResult(context, requestId, backend, text)
                } catch (failure: Throwable) {
                    fail(failure)
                }
            }
            val continuation = Proxy.newProxyInstance(loader, arrayOf(continuationClass)) { proxy, method, args ->
                when (method.name) {
                    "getContext" -> emptyContext
                    "resumeWith" -> { complete(args?.firstOrNull()); null }
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.firstOrNull()
                    "toString" -> "HyperBriefXiaoAiContinuation"
                    else -> null
                }
            }
            val output = generate.invoke(service, "你是个人简报推荐助手，仅返回请求规定的 JSON。", prompt, "", "mimo-omni", true, null, continuation)
            if (output !== suspended) complete(output)
        } catch (failure: Throwable) {
            fail(failure)
        }
    }
}
