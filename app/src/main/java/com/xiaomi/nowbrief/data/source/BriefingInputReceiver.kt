package com.xiaomi.nowbrief.data.source

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 显式广播入口：LSPosed hook、端侧 LLM、自动化脚本都可以把推荐写进收件箱。
 * receiver 不导出（exported=false），只能由本应用或同签名的 hook 定向触发。
 */
class BriefingInputReceiver : BroadcastReceiver() {

    companion object {
        const val TAG = "BriefingInputReceiver"
        const val ACTION_PUSH_SUGGESTION = "com.xiaomi.nowbrief.action.PUSH_SUGGESTION"
        const val EXTRA_CATEGORY = "category"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val EXTRA_SOURCE_PACKAGE = "source_package"
        const val ACTION_REFRESH = "com.xiaomi.nowbrief.action.REFRESH"
    }

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        when (intent.action) {
            ACTION_PUSH_SUGGESTION -> {
                val category = runCatching {
                    SuggestionCategory.valueOf(intent.getStringExtra(EXTRA_CATEGORY).orEmpty())
                }.getOrNull() ?: return
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
                val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
                if (title.isBlank() && body.isBlank()) return
                SuggestionInbox(context).put(
                    SuggestionEntry(
                        category = category,
                        title = title,
                        body = body,
                        packageName = intent.getStringExtra(EXTRA_SOURCE_PACKAGE).orEmpty(),
                        timestamp = System.currentTimeMillis()
                    )
                )
            }
            ACTION_REFRESH -> {
                val pending = goAsync()
                val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
                scope.launch {
                    try {
                        BriefingRepository(context).refreshBriefing()
                        Log.d(TAG, "Refresh requested via broadcast")
                    } catch (t: Throwable) {
                        Log.e(TAG, "Refresh failed", t)
                    } finally {
                        pending.finish()
                        scope.cancel()
                    }
                }
            }
        }
    }
}
