package io.github.ericfl1998.hyperbrief.hook

import android.app.Application
import android.util.Log
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedInterface.Chain
import io.github.libxposed.api.XposedInterface.HookHandle
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/**
 * LibXposed API 102 的进程中立工具：反射读取与 Hook 注册。
 * 所有 Hook 直接通过 XposedModule.hook(...).intercept(...) 进入 Chain。
 */
internal object Lx {
    private const val TAG = "HyperBrief-Hook"
    @Volatile
    var module: XposedModule? = null

    fun attach(module: XposedModule) {
        this.module = module
    }

    fun log(message: String) {
        val active = module
        if (active != null) {
            runCatching { active.log(Log.INFO, TAG, message) }.onSuccess { return }
        }
        runCatching { Log.i(TAG, message) }
    }

    fun log(throwable: Throwable) {
        log(Log.getStackTraceString(throwable))
    }

    fun currentApplication(): Application? {
        val active = module
        if (active != null) {
            runCatching {
                val activityThread = Class.forName("android.app.ActivityThread")
                val method = activityThread.getDeclaredMethod("currentApplication").apply { isAccessible = true }
                (method.invoke(null) as? Application)?.let { return it }
            }
        }
        return runCatching {
            val activityThread = Class.forName("android.app.ActivityThread")
            val method = activityThread.getDeclaredMethod("currentApplication").apply { isAccessible = true }
            method.invoke(null) as? Application
        }.getOrNull()
    }

    fun findClass(name: String, loader: ClassLoader): Class<*>? = runCatching {
        Class.forName(name, false, loader)
    }.getOrNull()

    fun requireClass(name: String, loader: ClassLoader): Class<*> {
        return findClass(name, loader) ?: throw ClassNotFoundException(name)
    }

    fun findMethod(clazz: Class<*>, name: String, vararg parameterTypes: Class<*>): Method? {
        var current: Class<*>? = clazz
        while (current != null) {
            runCatching {
                val method = current!!.getDeclaredMethod(name, *parameterTypes)
                method.isAccessible = true
                return method
            }
            current = current.superclass
        }
        return null
    }

    fun findExecutable(name: String, loader: ClassLoader, methodName: String, parameterTypes: Array<Class<*>>): Executable? {
        val clazz = findClass(name, loader) ?: return null
        return findMethod(clazz, methodName, *parameterTypes)
    }

    fun callMethod(target: Any?, name: String, vararg args: Any?): Any? {
        target ?: throw NullPointerException("callMethod target is null")
        val method = findBestMethod(target.javaClass, name, args)
            ?: throw NoSuchMethodException("${target.javaClass.name}#$name")
        method.isAccessible = true
        return try {
            method.invoke(target, *args)
        } catch (failure: InvocationTargetException) {
            throw failure.cause ?: failure
        }
    }

    fun callStaticMethod(clazz: Class<*>, name: String, vararg args: Any?): Any? {
        val method = findBestMethod(clazz, name, args) ?: throw NoSuchMethodException("${clazz.name}#$name")
        method.isAccessible = true
        return try {
            method.invoke(null, *args)
        } catch (failure: InvocationTargetException) {
            throw failure.cause ?: failure
        }
    }

    fun newInstance(clazz: Class<*>, vararg args: Any?): Any {
        val constructor = findBestConstructor(clazz, args) ?: throw NoSuchMethodException("${clazz.name} constructor")
        constructor.isAccessible = true
        return try {
            constructor.newInstance(*args)
        } catch (failure: InvocationTargetException) {
            throw failure.cause ?: failure
        }
    }

    fun getObjectField(target: Any, name: String): Any? {
        val field = findField(target.javaClass, name) ?: throw NoSuchFieldException(name)
        field.isAccessible = true
        return field.get(target)
    }

    fun getLongField(target: Any, name: String): Long = (getObjectField(target, name) as? Number)?.toLong() ?: 0L

    fun getBooleanField(target: Any, name: String): Boolean = getObjectField(target, name) as? Boolean ?: false

    fun hook(
        executable: Executable,
        priority: Int = XposedInterface.PRIORITY_DEFAULT,
        interceptor: (Chain) -> Any?
    ): HookHandle? {
        val active = module ?: return null
        executable.isAccessible = true
        return runCatching {
            active.hook(executable).setPriority(priority).intercept { chain -> interceptor(chain) }
        }.onFailure { log("[HyperBrief-Hook] hook ${executable.name} failed: ${it.message}") }.getOrNull()
    }

    fun hookMethod(
        name: String,
        loader: ClassLoader,
        methodName: String,
        parameterTypes: Array<Class<*>> = emptyArray(),
        interceptor: (Chain) -> Any?
    ): HookHandle? {
        val clazz = findClass(name, loader) ?: return null
        val method = findMethod(clazz, methodName, *parameterTypes) ?: return null
        return hook(method, interceptor = interceptor)
    }

    fun hookAllMethods(clazz: Class<*>, methodName: String, interceptor: (Chain) -> Any?): List<HookHandle> {
        val handles = mutableListOf<HookHandle>()
        val visited = mutableSetOf<String>()
        var current: Class<*>? = clazz
        while (current != null && current != Any::class.java) {
            current.declaredMethods.forEach { method ->
                if (method.name == methodName && visited.add(method.toGenericString())) {
                    hook(method, interceptor = interceptor)?.let { handles.add(it) }
                }
            }
            current = current.superclass
        }
        return handles
    }

    fun hookAllConstructors(clazz: Class<*>, interceptor: (Chain) -> Any?): List<HookHandle> {
        val handles = mutableListOf<HookHandle>()
        clazz.declaredConstructors.forEach { constructor ->
            hook(constructor, interceptor = interceptor)?.let { handles.add(it) }
        }
        return handles
    }

    fun hookAfterAllMethods(clazz: Class<*>, methodName: String, after: (Chain, Any?) -> Unit): List<HookHandle> =
        hookAllMethods(clazz, methodName) { chain ->
            val result = chain.proceed()
            after(chain, result)
            result
        }

    fun hookAfterAllConstructors(clazz: Class<*>, after: (Chain, Any?) -> Unit): List<HookHandle> =
        hookAllConstructors(clazz) { chain ->
            val result = chain.proceed()
            after(chain, result)
            result
        }

    fun hookAfterMethod(
        clazz: Class<*>,
        methodName: String,
        parameterTypes: Array<Class<*>> = emptyArray(),
        after: (Chain, Any?) -> Unit
    ): HookHandle? {
        val method = findMethod(clazz, methodName, *parameterTypes) ?: return null
        return hook(method) { chain ->
            val result = chain.proceed()
            after(chain, result)
            result
        }
    }

    fun hookAfterMethod(
        name: String,
        loader: ClassLoader,
        methodName: String,
        parameterTypes: Array<Class<*>> = emptyArray(),
        after: (Chain, Any?) -> Unit
    ): HookHandle? {
        val clazz = findClass(name, loader) ?: return null
        return hookAfterMethod(clazz, methodName, parameterTypes, after)
    }

    private fun findBestMethod(clazz: Class<*>, name: String, args: Array<out Any?>): Method? {
        var current: Class<*>? = clazz
        var fallback: Method? = null
        while (current != null) {
            current.declaredMethods.forEach { method ->
                if (method.name != name || method.parameterCount != args.size) return@forEach
                if (fallback == null) fallback = method
                if (method.parameterTypes.indices.all { index -> assignable(method.parameterTypes[index], args[index]) }) {
                    return method
                }
            }
            current = current.superclass
        }
        return fallback
    }

    private fun findBestConstructor(clazz: Class<*>, args: Array<out Any?>): Constructor<*>? {
        var fallback: Constructor<*>? = null
        clazz.declaredConstructors.forEach { constructor ->
            if (constructor.parameterCount != args.size) return@forEach
            if (fallback == null) fallback = constructor
            if (constructor.parameterTypes.indices.all { index -> assignable(constructor.parameterTypes[index], args[index]) }) {
                return constructor
            }
        }
        return fallback
    }

    private fun findField(clazz: Class<*>, name: String): java.lang.reflect.Field? {
        var current: Class<*>? = clazz
        while (current != null) {
            runCatching { return current!!.getDeclaredField(name) }
            current = current.superclass
        }
        return null
    }

    private fun assignable(type: Class<*>, value: Any?): Boolean {
        if (value == null) return !type.isPrimitive
        if (type.isInstance(value)) return true
        if (!type.isPrimitive) return false
        return when (type) {
            Boolean::class.javaPrimitiveType -> value is Boolean
            Byte::class.javaPrimitiveType -> value is Byte
            Short::class.javaPrimitiveType -> value is Short || value is Byte
            Int::class.javaPrimitiveType -> value is Int || value is Short || value is Byte
            Long::class.javaPrimitiveType -> value is Number
            Float::class.javaPrimitiveType -> value is Number
            Double::class.javaPrimitiveType -> value is Number
            Char::class.javaPrimitiveType -> value is Char
            else -> false
        }
    }
}
