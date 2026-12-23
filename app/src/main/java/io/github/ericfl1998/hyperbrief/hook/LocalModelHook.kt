package io.github.ericfl1998.hyperbrief.hook

import android.app.Application
import android.app.Instrumentation
import android.content.Context
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import io.github.ericfl1998.hyperbrief.data.source.BriefingAiPlanner
import io.github.ericfl1998.hyperbrief.data.source.LocalModelBackend
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import org.json.JSONObject
import java.lang.reflect.Proxy
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * 在 com.xiaomi.aiservice 进程中接入 Xiaomi Taiyi LLMKit，
 * 为 HyperBrief 提供端侧模型推理桥。
 */
open class LocalModelHook {

    open fun hook(classLoader: ClassLoader) {
        try {
            val method = Lx.findMethod(Instrumentation::class.java, "callApplicationOnCreate", Application::class.java)
                ?: throw NoSuchMethodException("Instrumentation#callApplicationOnCreate")
            Lx.hook(method) { chain ->
                val result = chain.proceed()
                val app = chain.args.firstOrNull() as? Application
                if (app != null && Application.getProcessName() == app.packageName) LocalModelBridge.start(app, classLoader)
                result
            }
            Lx.log("[HyperBrief-Hook] LocalModel lifecycle hook installed")
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] LocalModel Application hook failed: ${t.message}")
        }
    }
}

internal object LocalModelBridge {

    @Volatile
    private var started = false

    @Volatile
    private var lastRequestId = ""

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "HyperBrief-LocalModel").apply { isDaemon = true }
    }

    fun start(context: Context, classLoader: ClassLoader) {
        if (started) return
        started = true
        try {
            context.contentResolver.registerContentObserver(
                VoiceStateProvider.LOCAL_MODEL_URI,
                true,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        executor.execute { pollPending(context, classLoader) }
                    }
                },
            )
            executor.execute { pollPending(context, classLoader) }
            Lx.log("[HyperBrief-Hook] LocalModel observer ready")
        } catch (t: Throwable) {
            started = false
            Handler(Looper.getMainLooper()).postDelayed({ start(context, classLoader) }, 3_000L)
            Lx.log("[HyperBrief-Hook] LocalModel observer failed: ${t.message}")
        }
    }

    private fun pollPending(context: Context, classLoader: ClassLoader) {
        val state = readState(context) ?: return
        if (state.backend.packageName != context.packageName || state.status != VoiceStateProvider.STATUS_MODEL_PENDING ||
            state.deadline <= System.currentTimeMillis()) return
        if (state.requestId.isBlank() || state.requestId == lastRequestId) return
        lastRequestId = state.requestId
        Lx.log("[HyperBrief-Hook] LocalModel ${state.backend.label} inference requested (${state.prompt.length} characters)")
        try {
            if (state.backend == LocalModelBackend.XIAOAI) {
                XiaoAiCloudRuntime.generate(context, classLoader, state.requestId, state.prompt, state.deadline)
            } else {
                LocalModelRuntime.generate(context, classLoader, state.requestId, state.prompt, state.backend, state.deadline)
            }
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] LocalModel generate failed: ${t.message}")
            LocalModelRuntime.sendError(context, state.requestId, state.backend, t.message ?: t.javaClass.simpleName)
        }
    }

    private fun readState(context: Context): State? {
        return try {
            context.contentResolver.query(VoiceStateProvider.LOCAL_MODEL_URI, null, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                State(
                    requestId = cursor.getStringOrEmpty(VoiceStateProvider.COLUMN_MODEL_REQUEST_ID),
                    prompt = cursor.getStringOrEmpty(VoiceStateProvider.COLUMN_MODEL_PROMPT),
                    status = cursor.getStringOrEmpty(VoiceStateProvider.COLUMN_MODEL_STATUS),
                    backend = LocalModelBackend.fromApi(cursor.getStringOrEmpty(VoiceStateProvider.COLUMN_MODEL_BACKEND)),
                    deadline = cursor.getStringOrEmpty(VoiceStateProvider.COLUMN_MODEL_DEADLINE).toLongOrNull() ?: 0L,
                )
            } ?: run {
                Lx.log("[HyperBrief-Hook] LocalModel state unavailable")
                null
            }
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] LocalModel query failed: ${t.message}")
            null
        }
    }

    private fun android.database.Cursor.getStringOrEmpty(column: String): String {
        val index = getColumnIndex(column)
        return if (index >= 0 && !isNull(index)) getString(index).orEmpty() else ""
    }

    private data class State(
        val requestId: String,
        val prompt: String,
        val status: String,
        val backend: LocalModelBackend,
        val deadline: Long,
    )
}

internal object LocalModelRuntime {

    @Volatile
    private var kitInstance: Any? = null

    fun generate(context: Context, classLoader: ClassLoader, requestId: String, prompt: String, backend: LocalModelBackend, deadline: Long) {
        val finished = AtomicBoolean(false)
        try {
            val kitClass = Class.forName("com.xiaomi.taiyi.sdk.llm.api.LLMKit", false, classLoader)
            val kit = kitInstance ?: kitClass
                .getConstructor(Context::class.java)
                .newInstance(context)
                .also { kitInstance = it }
            val callbackClass = Class.forName("com.xiaomi.taiyi.sdk.llm.api.TaskCallback", false, classLoader)
            val tokens = StringBuilder()
            val taskId = AtomicReference<String>()
            val handler = Handler(Looper.getMainLooper())
            val cancelTask = {
                taskId.get()?.takeIf { it.isNotBlank() }?.let { id ->
                    handler.post { runCatching { kitClass.getMethod("cancel", String::class.java).invoke(kit, id) } }
                }
                Unit
            }
            val timeout = Runnable {
                if (finished.compareAndSet(false, true)) {
                    cancelTask()
                    sendError(context, requestId, backend, "${backend.label} inference timed out")
                }
            }
            val callback = Proxy.newProxyInstance(
                classLoader,
                arrayOf(callbackClass),
            ) { proxy, method, args ->
                when (method.name) {
                    "onChange" -> {
                        val response = args?.firstOrNull()
                        if (response != null) synchronized(tokens) {
                            (response.javaClass.getMethod("getId").invoke(response) as? String)?.let(taskId::set)
                            if (finished.get()) cancelTask()
                            else handleResponse(context, requestId, backend, response, tokens, finished, cancelTask)
                            if (finished.get()) handler.removeCallbacks(timeout)
                        }
                        null
                    }
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.firstOrNull()
                    "toString" -> "HyperBriefLocalModelCallback"
                    else -> null
                }
            }
            val settings = buildLocalSettings(classLoader, backend) ?: error("Local model settings unavailable")
            handler.postDelayed(timeout, (deadline - System.currentTimeMillis()).coerceAtLeast(0L))
            postPrompt(kitClass, kit, callbackClass, callback, settings, prompt, classLoader)
        } catch (t: Throwable) {
            if (finished.compareAndSet(false, true)) {
                sendError(context, requestId, backend, t.message ?: t.javaClass.simpleName)
            }
        }
    }

    /**
     * 新版 MiMo LoRA 插件（mimo_lora_offline_xiaoai:9）会按 ChatRequest JSON 渲染聊天模板，
     * postLLM 的纯文本 prompt 会被 ChatTemplateRenderer 当作 JSON 解析失败（10803）。
     * 优先走 postChat(ChatRequest)，旧版本没有 ChatRequest 时回退到 postLLM。
     */
    private const val LOCAL_JSON_SYSTEM_PROMPT =
        "你是数据格式引擎，唯一的输出是一个合法 JSON 对象，必须以 { 开头、以 } 结尾。" +
            "不要输出任何解释、问候、口语播报或 Markdown 代码块，不要省略字段。" +
            "即使模型习惯口语回答，也必须严格遵守用户消息中的 JSON 结构要求。"

    private fun postPrompt(
        kitClass: Class<*>,
        kit: Any,
        callbackClass: Class<*>,
        callback: Any,
        settings: Any,
        prompt: String,
        classLoader: ClassLoader,
    ) {
        var postChatFailure: String? = null
        val posted = runCatching {
            val chatRequestClass = Class.forName("com.xiaomi.taiyi.sdk.llm.data.ChatRequest", false, classLoader)
            val messageClass = Class.forName("com.xiaomi.taiyi.sdk.llm.data.ChatRequest\$Message", false, classLoader)
            val messageCtor = messageClass.getConstructor(String::class.java, String::class.java)
            val messages = java.util.ArrayList<Any>().apply {
                add(messageCtor.newInstance("system", LOCAL_JSON_SYSTEM_PROMPT))
                add(messageCtor.newInstance("user", prompt))
            }
            val chatRequest = chatRequestClass.getConstructor(
                String::class.java,
                List::class.java,
                List::class.java,
                Double::class.javaPrimitiveType,
                Integer::class.javaObjectType,
                Boolean::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType,
            ).newInstance("device-qwen-4b", messages, null, 0.0, null, false, false)
            val postChat = kitClass.getMethod("postChat", chatRequestClass, callbackClass, settings.javaClass)
            postChat.invoke(kit, chatRequest, callback, settings)
            true
        }.onFailure { postChatFailure = it.message ?: it.javaClass.simpleName }.getOrDefault(false)
        if (posted) {
            Lx.log("[HyperBrief-Hook] LocalModel submitted via postChat")
        } else {
            Lx.log("[HyperBrief-Hook] LocalModel postChat unavailable ($postChatFailure), falling back to postLLM")
            val postMethod = kitClass.getMethod("postLLM", String::class.java, callbackClass, settings.javaClass)
            postMethod.invoke(kit, prompt, callback, settings)
        }
    }

    private fun buildLocalSettings(classLoader: ClassLoader, backend: LocalModelBackend): Any? {
        return try {
            val aiHostClass = Class.forName("com.xiaomi.taiyi.sdk.base.data.AIHost", false, classLoader)
            val protocolClass = Class.forName("com.xiaomi.taiyi.sdk.llm.data.TaskProtocol", false, classLoader)
            val settingsClass = Class.forName("com.xiaomi.taiyi.sdk.llm.data.LLMSettings", false, classLoader)
            val host = aiHostClass.getConstructor(String::class.java).newInstance(backend.api)
            settingsClass.getConstructor(
                aiHostClass,
                protocolClass,
                Int::class.javaObjectType,
                String::class.java,
            ).newInstance(host, null, 0, "HyperBrief")
        } catch (_: Throwable) {
            null
        }
    }

    private fun handleResponse(
        context: Context,
        requestId: String,
        backend: LocalModelBackend,
        taskResponse: Any,
        tokens: StringBuilder,
        finished: AtomicBoolean,
        cancelTask: () -> Unit,
    ) {
        if (finished.get()) return
        val complete = callBoolean(taskResponse, "isComplete")
        val ok = callBoolean(taskResponse, "isOK")
        val response = taskResponse.javaClass.getMethod("getResponse").invoke(taskResponse)
        val body = response?.javaClass?.getMethod("getBody")?.invoke(response)
        if (body != null && callInt(taskResponse, "getCode") == 0 && callInt(response, "getCode") == 0 && callInt(body, "getSpecCode") == 0) {
            val ans = runCatching { body.javaClass.getMethod("getString", String::class.java, String::class.java).invoke(body, "ans", null) as? String }.getOrNull()
            val status = runCatching { body.javaClass.getMethod("getInt", String::class.java, Int::class.javaPrimitiveType).invoke(body, "status", 0) as? Int }.getOrNull()
            if (status == 4 && ans != null) tokens.append(ans)
            val text = if (status == 7) ans.orEmpty() else tokens.toString()
            val plan = BriefingAiPlanner.extractPlanJson(text)
            if (plan != null && finished.compareAndSet(false, true)) {
                sendResult(context, requestId, backend, plan)
                if (!complete) cancelTask()
                return
            }
        }
        if (!complete || !finished.compareAndSet(false, true)) return
        val code = callInt(taskResponse, "getCode")
        val specCode = body?.let { callInt(it, "getSpecCode") }
        val raw = if (ok) extractText(taskResponse) ?: tokens.toString() else null
        Lx.log("[HyperBrief-Hook] LocalModel ${backend.label} task completed status=${callInt(taskResponse, "getStatus")} code=$code spec=$specCode, streamed=${tokens.length}")
        if (!raw.isNullOrBlank()) sendResult(context, requestId, backend, raw)
        else sendError(context, requestId, backend, "LLM returned no complete plan (code=$code, spec=$specCode)")
    }

    private fun extractText(taskResponse: Any): String? {
        return try {
            val response = taskResponse.javaClass.methods
                .firstOrNull { it.name == "getResponse" && it.parameterCount == 0 }
                ?.invoke(taskResponse)
                ?: return null
            val body = response.javaClass.methods
                .firstOrNull { it.name == "getBody" && it.parameterCount == 0 }
                ?.invoke(response)
                ?: return null

            val jsonResult = body.javaClass.methods
                .firstOrNull { it.name == "getJsonResult" && it.parameterCount == 0 }
                ?.invoke(body)
                ?.toString()
                .orEmpty()
            parseJsonText(jsonResult)?.let { return it }

            for (key in listOf("response", "content", "answer", "text", "data", "ans", "result", "output")) {
                try {
                    val value = body.javaClass
                        .getMethod("getText", String::class.java)
                        .invoke(body, key)
                        ?.toString()
                    if (!value.isNullOrBlank()) return value
                } catch (_: Throwable) {
                }
                try {
                    val value = body.javaClass
                        .getMethod("getString", String::class.java, String::class.java)
                        .invoke(body, key, null)
                        ?.toString()
                    if (!value.isNullOrBlank()) return value
                } catch (_: Throwable) {
                }
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseJsonText(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return trimmed
        return try {
            val json = JSONObject(trimmed)
            if (json.has("cards") && json.has("music") && json.has("news")) return trimmed
            val keys = listOf("content", "text", "answer", "response", "result", "data", "ans", "output", "message")
            for (key in keys) {
                val value = json.opt(key)
                if (value is String && value.isNotBlank()) return value
                if (value is JSONObject) {
                    val nested = value.optString("content").ifBlank { value.optString("text") }
                    if (nested.isNotBlank()) return nested
                }
            }
            val choices = json.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val message = choices.optJSONObject(0)?.optJSONObject("message")
                val content = message?.optString("content").orEmpty()
                if (content.isNotBlank()) return content
            }
            null
        } catch (_: Throwable) {
            trimmed
        }
    }

    private fun callBoolean(target: Any, name: String): Boolean =
        try {
            (target.javaClass.methods.firstOrNull { it.name == name && it.parameterCount == 0 }?.invoke(target) as? Boolean) == true
        } catch (_: Throwable) {
            false
        }

    private fun callInt(target: Any, name: String): Int =
        try {
            (target.javaClass.methods.firstOrNull { it.name == name && it.parameterCount == 0 }?.invoke(target) as? Number)?.toInt() ?: -1
        } catch (_: Throwable) {
            -1
        }

    fun sendResult(context: Context, requestId: String, backend: LocalModelBackend, text: String) {
        send(context, requestId, backend, text, "")
    }

    fun sendError(context: Context, requestId: String, backend: LocalModelBackend, error: String) {
        send(context, requestId, backend, "", error)
    }

    private fun send(context: Context, requestId: String, backend: LocalModelBackend, result: String, error: String) {
        try {
            val extras = Bundle().apply {
                putString(VoiceStateProvider.EXTRA_MODEL_RESULT, result)
                putString(VoiceStateProvider.EXTRA_MODEL_BACKEND, backend.api)
                putString(VoiceStateProvider.EXTRA_MODEL_ERROR, error)
            }
            val accepted = context.contentResolver.call(
                VoiceStateProvider.CONTENT_URI,
                VoiceStateProvider.METHOD_LOCAL_MODEL_RESPONSE,
                requestId,
                extras,
            )?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true
            Lx.log("[HyperBrief-Hook] LocalModel ${backend.label} response accepted=$accepted, length=${result.length}, error=$error")
        } catch (t: Throwable) {
            Lx.log("[HyperBrief-Hook] LocalModel response failed: ${t.message}")
        }
    }
}
