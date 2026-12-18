package io.github.ericfl1998.hyperbrief.data.source

import android.app.appfunctions.AppFunctionException
import android.app.appfunctions.AppFunctionService
import android.app.appfunctions.ExecuteAppFunctionRequest
import android.app.appfunctions.ExecuteAppFunctionResponse
import android.app.appsearch.GenericDocument
import android.content.pm.SigningInfo
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject

/**
 * 把「今日简报」暴露成 HyperOS AppFunction，小爱 / 澎湃 AI 引擎（com.xiaomi.aicr）
 * 与系统 OSBot 可以像调用天气 AppFunction 一样调用它。
 *
 * 函数清单见 assets/app_functions_v2.xml。
 */
class HyperBriefAppFunctionService : AppFunctionService() {

    override fun onExecuteFunction(
        request: ExecuteAppFunctionRequest,
        callingPackageName: String,
        callingSigningInfo: SigningInfo,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<ExecuteAppFunctionResponse, AppFunctionException>
    ) {
        try {
            val result = when (request.functionIdentifier) {
                FUNCTION_GET_TODAY -> buildTodayDocument()
                FUNCTION_REFRESH -> refreshDocument()
                else -> {
                    callback.onError(AppFunctionException(AppFunctionException.ERROR_FUNCTION_NOT_FOUND, "未知功能：${request.functionIdentifier}"))
                    return
                }
            }
            callback.onResult(ExecuteAppFunctionResponse(result))
        } catch (t: Throwable) {
            callback.onError(AppFunctionException(AppFunctionException.ERROR_APP_UNKNOWN_ERROR, t.message.orEmpty()))
        }
    }

    private fun buildTodayDocument(): GenericDocument {
        val data = PreRenderCache(applicationContext).getLatestBriefingData()
        val cards = JSONArray()
        data.cards.forEach { card ->
            cards.put(
                JSONObject().apply {
                    put("id", card.id)
                    put("type", card::class.java.simpleName)
                    HyperBriefWidgetProvider.cardTitle(card)?.let { put("title", it) }
                }
            )
        }
        val payload = JSONObject().apply {
            put("timeSlot", data.timeSlot.name)
            put("speech", data.speechText)
            put("generatedTimestamp", data.generatedTimestamp)
            put("cards", cards)
        }
        return document(buildString {
            append("今日简报：")
            append(data.speechText.ifBlank { "暂无简报内容" })
            append("\n")
            append(payload)
        })
    }

    private fun refreshDocument(): GenericDocument {
        val data = runBlocking { BriefingRepository(applicationContext).refreshBriefing() }
        HyperBriefWidgetProvider.updateAll(applicationContext)
        return document("已刷新今日简报，共 ${data.cards.size} 张卡片。")
    }

    private fun document(text: String): GenericDocument {
        val builder = GenericDocument.Builder<GenericDocument.Builder<*>>(NAMESPACE, DOCUMENT_ID, SCHEMA_TYPE)
        builder.setPropertyString(PROPERTY_RETURN_VALUE, text)
        return builder.build()
    }

    companion object {
        const val FUNCTION_GET_TODAY = "io.github.ericfl1998.hyperbrief#HyperBriefAppFunctionService#hyperbrief_get_today"
        const val FUNCTION_REFRESH = "io.github.ericfl1998.hyperbrief#HyperBriefAppFunctionService#hyperbrief_refresh"
        const val NAMESPACE = "io.github.ericfl1998.hyperbrief"
        const val DOCUMENT_ID = "today_briefing"
        const val SCHEMA_TYPE = "HyperBriefResult"
        const val PROPERTY_RETURN_VALUE = "return_value"
    }
}
