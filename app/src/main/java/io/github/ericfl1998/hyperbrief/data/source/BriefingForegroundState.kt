package io.github.ericfl1998.hyperbrief.data.source

/** 简报主页是否处于前台；自动刷新只在后台执行。 */
internal object BriefingForegroundState {
    @Volatile
    var isForeground: Boolean = false
}
