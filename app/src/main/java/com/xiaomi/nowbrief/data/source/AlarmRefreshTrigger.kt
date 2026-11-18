package com.xiaomi.nowbrief.data.source

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 来自其它进程（时钟 hook、provider call、显式广播）的刷新请求统一走这里。
 */
internal object AlarmRefreshTrigger {

    fun request(context: Context) {
        val appContext = context.applicationContext ?: context
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                BriefingRepository(appContext).refreshBriefing()
            } catch (_: Throwable) {
            }
        }
    }
}
