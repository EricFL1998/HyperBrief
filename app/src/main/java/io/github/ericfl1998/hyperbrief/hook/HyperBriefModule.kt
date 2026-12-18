package io.github.ericfl1998.hyperbrief.hook

import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam

/**
 * LibXposed API 102 模块入口。
 * 所有 Hook 直接通过 XposedModule.hook(...).intercept(...) 进入 Chain。
 */
class HyperBriefModule : XposedModule() {
    private var processName: String = ""

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        processName = param.processName
        Lx.attach(this)
        Lx.log("[HyperBrief-Hook] LibXposed API ${apiVersion} loaded in $processName")
    }

    override fun onPackageReady(param: PackageReadyParam) {
        Lx.attach(this)
        val hookPackage = MainHook.HookPackage(
            packageName = param.packageName,
            processName = processName.ifBlank { param.packageName },
            classLoader = param.classLoader,
            appInfo = param.applicationInfo
        )
        try {
            MainHook().handleLoadPackage(hookPackage)
        } catch (failure: Throwable) {
            Lx.log("[HyperBrief-Hook] Entry failed: ${failure.message}")
        }
    }
}
