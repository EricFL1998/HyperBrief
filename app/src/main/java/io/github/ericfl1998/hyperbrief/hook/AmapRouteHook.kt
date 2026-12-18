package io.github.ericfl1998.hyperbrief.hook

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import io.github.ericfl1998.hyperbrief.data.source.AmapRouteContract
import io.github.ericfl1998.hyperbrief.data.source.CommuteSuggestionParser
import io.github.ericfl1998.hyperbrief.data.source.VoiceStateProvider
import org.json.JSONObject
import java.lang.reflect.Proxy
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 在高德进程内用高德自己的 POI 搜索与通勤后台接口查询“家 → 目的地”的实时路线。
 * HyperBrief 通过显式广播发起查询；本 Hook 注入 homePoi / companyPoi 并回传结果。
 */
internal object AmapRouteQuery {
    private const val TAG = "[HyperBrief-Hook]"
    private const val ROUTE_PATH = "/ws/faas/amap-navigation/widget-commute-fc"
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "HyperBrief-AmapRoute").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    var activeOriginLon: Double? = null

    @Volatile
    var activeOriginLat: Double? = null

    fun geoPoint(classLoader: ClassLoader, lon: Double, lat: Double): Any? = runCatching {
        val geoPointClass = Class.forName("com.autonavi.common.model.GeoPoint", false, classLoader)
        val constructor = geoPointClass.getConstructor(
            Double::class.javaPrimitiveType,
            Double::class.javaPrimitiveType
        )
        constructor.isAccessible = true
        constructor.newInstance(lon, lat)
    }.getOrNull()

    fun handle(context: Context, intent: Intent, classLoader: ClassLoader) {
        if (intent.action != AmapRouteContract.ACTION_QUERY_ROUTE) return
        val routeKey = intent.getStringExtra(AmapRouteContract.EXTRA_ROUTE_KEY).orEmpty().trim()
        val destination = intent.getStringExtra(AmapRouteContract.EXTRA_DESTINATION).orEmpty().trim()
        val kind = intent.getStringExtra(AmapRouteContract.EXTRA_KIND).orEmpty().trim()
        if (routeKey.isEmpty() || destination.isEmpty()) return
        XposedBridge.log("$TAG Amap route query start key=$routeKey kind=$kind")

        executor.execute {
            runCatching {
                val origin = resolveOrigin(context, classLoader)
                if (origin == null) {
                    XposedBridge.log("$TAG Amap route query skipped: origin unavailable")
                    return@execute
                }
                mainHandler.post {
                    runCatching {
                        searchDestination(classLoader, destinationQueries(destination, kind), origin, kind) { destinationPoi ->
                            if (destinationPoi == null) {
                                XposedBridge.log("$TAG Amap route query: destination not resolved")
                            } else {
                                requestRoute(context, classLoader, routeKey, origin, destinationPoi, destination)
                            }
                        }
                    }.onFailure { XposedBridge.log("$TAG Amap search failed: ${it.javaClass.simpleName}: ${it.message}") }
                }
            }.onFailure { XposedBridge.log("$TAG Amap route query failed: ${it.javaClass.simpleName}: ${it.message}") }
        }
    }

    private data class PoiData(
        val id: String,
        val name: String,
        val address: String,
        val lon: Double,
        val lat: Double,
        val cityCode: String,
        val rawJson: String? = null,
    )

    private fun destinationQueries(destination: String, kind: String): List<String> {
        val result = mutableListOf<String>()
        val trimmed = destination.trim()
        when (kind) {
            AmapRouteContract.KIND_TRAIN -> {
                if (!trimmed.contains("站")) result.add("${trimmed}站")
                result.add(trimmed)
            }
            AmapRouteContract.KIND_FLIGHT -> {
                if (!trimmed.contains("机场")) result.add("${trimmed}机场")
                result.add(trimmed)
            }
            else -> {
                result.add(trimmed)
                result.add(trimmed.substringBefore('（').trim())
                result.add(trimmed.substringBefore('(').trim())
                result.add(trimmed.substringBefore(' ').trim())
            }
        }
        return result.filter { it.isNotBlank() }.distinct().take(4)
    }

    private fun resolveOrigin(context: Context, classLoader: ClassLoader): PoiData? {
        val homeJson = runCatching {
            val helper = Class.forName(
                "com.autonavi.bundle.routecommute.desktopwidget.data.RouteCommuteDataHelper",
                false, classLoader
            )
            helper.getMethod("b").invoke(null) as? String
        }.getOrNull()
        if (!homeJson.isNullOrBlank()) {
            parsePoiJson(homeJson)?.let { return it }
        }
        return currentLocationPoi(classLoader)
    }

    private fun currentLocationPoi(classLoader: ClassLoader): PoiData? {
        return runCatching {
            val bsm = bundleServiceManager(classLoader) ?: return null
            val center = getBundleService(bsm, classLoader, "com.autonavi.bundle.desktopwidget.api.IDesktopWidgetServiceCenter") ?: return null
            val locationService = callGetService(center, "service_location") ?: return null
            val location = findMethod(locationService.javaClass, "getLatestPosition", 0)?.invoke(locationService)
                ?: findMethod(locationService.javaClass, "getLatestPosition", 1)?.invoke(locationService, 10_000L)
                ?: return null
            val lat = (findMethod(location.javaClass, "getLatitude", 0)?.invoke(location) as? Number)?.toDouble() ?: return null
            val lon = (findMethod(location.javaClass, "getLongitude", 0)?.invoke(location) as? Number)?.toDouble() ?: return null
            val json = JSONObject()
                .put("poiid", "")
                .put("name", "当前位置")
                .put("address", "")
                .put("lon", lon)
                .put("lat", lat)
                .put("cityCode", "")
                .toString()
            PoiData("", "当前位置", "", lon, lat, "", json)
        }.getOrNull()
    }

    private fun parsePoiJson(raw: String): PoiData? = runCatching {
        val obj = JSONObject(raw)
        val lon = obj.optDouble("lon", Double.NaN)
        val lat = obj.optDouble("lat", Double.NaN)
        if (lon.isNaN() || lat.isNaN()) return null
        PoiData(
            id = obj.optString("poiid"),
            name = obj.optString("name").ifBlank { "家" },
            address = obj.optString("address"),
            lon = lon,
            lat = lat,
            cityCode = obj.optString("cityCode"),
            rawJson = raw
        )
    }.getOrNull()

    private fun searchDestination(
        classLoader: ClassLoader,
        keywords: List<String>,
        origin: PoiData,
        kind: String,
        onResult: (PoiData?) -> Unit
    ) {
        val service = runCatching {
            val bsm = bundleServiceManager(classLoader) ?: return@runCatching null
            getBundleService(bsm, classLoader, "com.amap.bundle.searchservice.api.ISearchService")
        }.getOrNull()
        if (service == null) {
            XposedBridge.log("$TAG Amap search service unavailable")
            onResult(null)
            return
        }
        val paramClass = Class.forName("com.autonavi.bundle.entity.search.InfoliteParam", false, classLoader)
        val callbackClass = Class.forName("com.amap.bundle.searchservice.api.SearchBaseCallback", false, classLoader)
        val finished = AtomicBoolean(false)
        var index = 0

        fun attemptNext() {
            if (finished.get()) return
            if (index >= keywords.size) {
                if (finished.compareAndSet(false, true)) onResult(null)
                return
            }
            val keyword = keywords[index++]
            activeOriginLon = origin.lon
            activeOriginLat = origin.lat
            val callback = Proxy.newProxyInstance(classLoader, arrayOf(callbackClass)) { proxy, method, args ->
                when (method.name) {
                    "callback" -> {
                        val parsed = runCatching { parseSearchResult(args?.firstOrNull(), keyword, kind) }.getOrNull()
                        if (parsed != null) {
                            if (finished.compareAndSet(false, true)) onResult(parsed)
                        } else {
                            attemptNext()
                        }
                        null
                    }
                    "error" -> {
                        attemptNext()
                        null
                    }
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.getOrNull(0)
                    "toString" -> "HyperBriefAmapSearchCallback"
                    else -> null
                }
            }
            runCatching {
                val param = buildInfoliteParam(paramClass, keyword, origin)
                val method = service.javaClass.methods.firstOrNull {
                    it.name == "infoliteSearchEx" && it.parameterCount == 3
                } ?: findMethod(service.javaClass, "infoliteSearchEx", 3) ?: error("infoliteSearchEx missing")
                method.isAccessible = true
                method.invoke(service, param, 2, callback)
            }.onSuccess {
                activeOriginLon = null
                activeOriginLat = null
            }.onFailure {
                val cause = (it as? java.lang.reflect.InvocationTargetException)?.targetException ?: it
                XposedBridge.log("$TAG Amap search invoke failed: ${cause.javaClass.simpleName}: ${cause.message}\n${cause.stackTraceToString().take(1400)}")
                attemptNext()
            }
        }
        attemptNext()
    }

    private fun buildInfoliteParam(paramClass: Class<*>, keyword: String, origin: PoiData): Any {
        val param = paramClass.getDeclaredConstructor().newInstance()
        fun set(name: String, value: Any?) {
            runCatching { paramClass.getField(name).set(param, value) }
        }
        set("pagesize", 5)
        set("pagenum", 1)
        set("search_operate", 1)
        set("version", "2.19")
        set("qii", true)
        set("need_utd", true)
        set("direct_jump", true)
        set("citysuggestion", true)
        set("addr_poi_merge", true)
        set("need_codepoint", true)
        set("need_parkinfo", true)
        set("is_classify", true)
        set("query_mode", "normal")
        set("transfer_filter_flag", "0")
        set("cluster_state", "5")
        set("transfer_pdheatmap", "0")
        set("need_recommend", "1")
        set("utd_sceneid", "101000")
        set("scenario", 1)
        set("query_type", "TQUERY")
        set("keywords", keyword)
        set("user_loc", "${origin.lon},${origin.lat}")
        set("user_city", origin.cityCode)
        set("longitude", origin.lon)
        set("latitude", origin.lat)
        set("superid", "")
        return param
    }

    private fun parseSearchResult(result: Any?, query: String, kind: String): PoiData? {
        if (result == null) return null
        val raw = runCatching { result.javaClass.getField("A").get(result) as? String }.getOrNull() ?: return null
        val list = JSONObject(raw).optJSONArray("poi_list") ?: return null
        var best: JSONObject? = null
        var bestScore = Int.MIN_VALUE
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val name = item.optString("name")
            val lon = item.optDouble("longitude", Double.NaN)
            val lat = item.optDouble("latitude", Double.NaN)
            if (lon.isNaN() || lat.isNaN()) continue
            var score = 0
            if (name == query) score += 8 else if (name.contains(query) || query.contains(name)) score += 5
            val address = item.optString("address")
            if (address.contains(query)) score += 1
            if (kind == AmapRouteContract.KIND_TRAIN) {
                if (name.contains("高铁") || name.contains("火车") || name.endsWith("站")) score += 6
                if (name.contains("地铁") || name.contains("公交") || name.contains("停车") || name.contains("售票") || name.contains("充电") || name.contains("入口") || name.contains("出口")) score -= 8
            } else if (kind == AmapRouteContract.KIND_FLIGHT) {
                if (name.contains("机场") || name.contains("航站")) score += 6
                if (name.contains("停车") || name.contains("公交") || name.contains("地铁") || name.contains("酒店") || name.contains("售票")) score -= 8
            }
            if (score > bestScore) {
                bestScore = score
                best = item
            }
        }
        val chosen = best ?: return null
        return PoiData(
            id = chosen.optString("id"),
            name = chosen.optString("name").ifBlank { query },
            address = chosen.optString("address"),
            lon = chosen.optDouble("longitude"),
            lat = chosen.optDouble("latitude"),
            cityCode = chosen.optString("districtcode").ifBlank { chosen.optString("areacode") }
        )
    }

    private fun requestRoute(
        context: Context,
        classLoader: ClassLoader,
        routeKey: String,
        origin: PoiData,
        destination: PoiData,
        destinationQuery: String
    ) {
        runCatching {
            val network = networkService(classLoader)
            if (network == null) {
                XposedBridge.log("$TAG Amap network service unavailable")
                return
            }
            val requestClass = Class.forName("com.autonavi.bundle.desktopwidget.DwNetworkRequest", false, classLoader)
            val request = requestClass.getDeclaredConstructor().newInstance()
            val params = HashMap<String, String>()
            params["userLat"] = origin.lat.toString()
            params["userLon"] = origin.lon.toString()
            params["commuteOption"] = buildCommuteOption(classLoader)
            readStoreValue(classLoader, "SP_KEY_OFTEN_CAR_INFO").takeIf { it.isNotBlank() }?.let { params["vehicleInfo"] = it }
            params["homePoi"] = origin.rawJson ?: buildPoiJson(origin)
            params["companyPoi"] = buildPoiJson(destination)
            setField(request, "a", "aos_url")
            setField(request, "b", ROUTE_PATH)
            setField(request, "c", params)
            setField(request, "d", listOf("channel", "div"))

            val callbackClass = Class.forName("com.autonavi.bundle.desktopwidget.IDwNetworkService\$ResponseCallback", false, classLoader)
            val callback = Proxy.newProxyInstance(classLoader, arrayOf(callbackClass)) { proxy, method, args ->
                when (method.name) {
                    "onSuccess" -> {
                        val raw = args?.firstOrNull() as? String
                        handleRouteResponse(context, routeKey, origin, destination, destinationQuery, raw)
                        null
                    }
                    "onFail" -> {
                        val error = args?.firstOrNull()
                        XposedBridge.log("$TAG Amap route request failed: ${error?.javaClass?.simpleName}: $error")
                        null
                    }
                    "hashCode" -> System.identityHashCode(proxy)
                    "equals" -> proxy === args?.getOrNull(0)
                    "toString" -> "HyperBriefAmapRouteCallback"
                    else -> null
                }
            }
            val post = network.javaClass.methods.firstOrNull {
                it.name == "post" && it.parameterCount == 2 && it.parameterTypes[0].name == requestClass.name
            } ?: findMethod(network.javaClass, "post", 2) ?: error("network post missing")
            post.isAccessible = true
            post.invoke(network, request, callback)
            XposedBridge.log("$TAG Amap route request posted key=$routeKey")
        }.onFailure { XposedBridge.log("$TAG Amap route request error: ${it.javaClass.simpleName}: ${it.message}") }
    }

    private fun handleRouteResponse(
        context: Context,
        routeKey: String,
        origin: PoiData,
        destination: PoiData,
        destinationQuery: String,
        raw: String?
    ) {
        if (raw.isNullOrBlank()) {
            XposedBridge.log("$TAG Amap route response empty")
            return
        }
        val route = parseInjectedRoute(raw)
        if (route == null) {
            XposedBridge.log("$TAG Amap route response unparsed: ${raw.take(600)}")
            return
        }
        val payload = JSONObject()
            .put("routeKey", routeKey)
            .put("originName", origin.name)
            .put("destinationName", destination.name)
            .put("destinationQuery", destinationQuery)
            .put("durationMinutes", route.durationMinutes)
            .put("condition", route.condition)
            .put("suggestion", "")
            .toString()
        executor.execute {
            runCatching {
                val accepted = context.contentResolver.call(
                    VoiceStateProvider.CONTENT_URI,
                    VoiceStateProvider.METHOD_COMMUTE_ROUTE,
                    payload,
                    null
                )?.getBoolean(VoiceStateProvider.EXTRA_ACCEPTED) == true
                XposedBridge.log("$TAG Amap route result accepted=$accepted duration=${route.durationMinutes} condition=${route.condition}")
            }.onFailure { XposedBridge.log("$TAG Amap route result push failed: ${it.message}") }
        }
    }

    private data class RouteResult(val durationMinutes: Int, val condition: String)

    private fun parseInjectedRoute(raw: String): RouteResult? {
        return runCatching {
            val root = JSONObject(raw)
            if (!root.optBoolean("result")) return null
            val data = root.optJSONObject("data") ?: return null
            val list = data.optJSONArray("dataList")
            var selected: JSONObject? = null
            if (list != null) {
                for (i in 0 until list.length()) {
                    val item = list.optJSONObject(i) ?: continue
                    if (item.optString("type") == "company") {
                        selected = item
                        break
                    }
                }
                if (selected == null) {
                    for (i in 0 until list.length()) {
                        val item = list.optJSONObject(i) ?: continue
                        if (parseDuration(item.optString("title")) != null) {
                            selected = item
                            break
                        }
                    }
                }
            }
            val title = selected?.optString("title").orEmpty()
            val duration = parseDuration(title)
                ?: CommuteSuggestionParser.parse(null, raw)?.durationMinutes?.takeIf { it > 0 }
                ?: return null
            val condition = conditionFromStatus(selected?.optString("status"), selected?.optString("ratio"))
            RouteResult(duration, condition)
        }.getOrNull()
    }

    private fun parseDuration(text: String): Int? {
        if (text.isBlank()) return null
        return CommuteSuggestionParser.parse(null, text)?.durationMinutes?.takeIf { it > 0 }
    }

    private fun conditionFromStatus(statusRaw: String?, ratioRaw: String?): String {
        val statuses = statusRaw.orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }
        if (statuses.isEmpty()) return ""
        val ratios = ratioRaw.orEmpty().split(',').mapNotNull { it.trim().toDoubleOrNull() }
        var total = 0.0
        var weighted = 0.0
        var maxStatus = 0
        statuses.forEachIndexed { index, status ->
            val ratio = ratios.getOrNull(index)?.takeIf { it > 0.0 } ?: 1.0
            total += ratio
            weighted += status * ratio
            if (status > maxStatus) maxStatus = status
        }
        val average = if (total > 0.0) weighted / total else statuses.average()
        return when {
            maxStatus >= 4 || average >= 2.5 -> "拥堵"
            average >= 1.5 -> "缓行"
            else -> "畅通"
        }
    }

    private fun buildPoiJson(poi: PoiData): String = JSONObject()
        .put("poiid", poi.id)
        .put("name", poi.name)
        .put("address", poi.address)
        .put("phoneNumbers", "")
        .put("new_type", "")
        .put("lon", poi.lon)
        .put("lat", poi.lat)
        .put("cityCode", poi.cityCode)
        .toString()

    private fun buildCommuteOption(classLoader: ClassLoader): String {
        val option = JSONObject()
        runCatching {
            val time = readStoreValue(classLoader, "SP_KEY_COMMUTE_TIME")
            if (time.isNotBlank()) option.put("commuteTime", time)
            val type = readStoreValue(classLoader, "SP_KEY_COMMUTE_TYPE")
            option.put("commuteType", if (type.isBlank() || type == "-1") "0" else type)
        }
        if (!option.has("commuteType")) option.put("commuteType", "0")
        return option.toString()
    }

    private fun readStoreValue(classLoader: ClassLoader, key: String): String = runCatching {
        val helper = Class.forName("com.autonavi.bundle.desktopwidget.utils.DwStoreHelper", false, classLoader)
        helper.getMethod("a", String::class.java, String::class.java).invoke(null, key, "") as? String ?: ""
    }.getOrDefault("")

    private fun bundleServiceManager(classLoader: ClassLoader): Any? {
        val bsmClass = Class.forName("com.autonavi.wing.BundleServiceManager", false, classLoader)
        return bsmClass.getMethod("getInstance").invoke(null)
    }

    private fun getBundleService(manager: Any, classLoader: ClassLoader, serviceClassName: String): Any? {
        val serviceClass = Class.forName(serviceClassName, false, classLoader)
        val method = manager.javaClass.methods.firstOrNull {
            it.name == "getBundleService" && it.parameterCount == 1 && it.parameterTypes[0] == Class::class.java
        } ?: findMethod(manager.javaClass, "getBundleService", 1) ?: return null
        method.isAccessible = true
        return method.invoke(manager, serviceClass)
    }

    private fun networkService(classLoader: ClassLoader): Any? {
        val manager = bundleServiceManager(classLoader) ?: return null
        val center = getBundleService(
            manager, classLoader,
            "com.autonavi.bundle.desktopwidget.api.IDesktopWidgetServiceCenter"
        ) ?: return null
        return callGetService(center, "service_network")
    }

    private fun callGetService(owner: Any, serviceName: String): Any? {
        return runCatching {
            val method = owner.javaClass.methods.firstOrNull {
                it.name == "getService" && it.parameterCount == 1 && it.parameterTypes[0] == String::class.java
            } ?: findMethod(owner.javaClass, "getService", 1) ?: return null
            method.isAccessible = true
            method.invoke(owner, serviceName)
        }.getOrNull()
    }

    private fun setField(target: Any, name: String, value: Any?) {
        runCatching {
            val field = target.javaClass.getField(name)
            field.isAccessible = true
            field.set(target, value)
        }.onFailure { XposedBridge.log("$TAG DwNetworkRequest field $name failed: ${it.message}") }
    }

    private fun findMethod(type: Class<*>, name: String, parameterCount: Int): java.lang.reflect.Method? =
        type.methods.firstOrNull { it.name == name && it.parameterCount == parameterCount }
}

internal object AmapRouteHook {
    private const val TAG = "[HyperBrief-Hook]"

    fun hook(classLoader: ClassLoader) {
        val receiverCallback = object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val context = param.args.getOrNull(0) as? Context ?: return
                val intent = param.args.getOrNull(1) as? Intent ?: return
                if (intent.action == AmapRouteContract.ACTION_QUERY_ROUTE) {
                    AmapRouteQuery.handle(context, intent, classLoader)
                }
            }
        }
        for (receiverName in listOf(
            "com.amap.bundle.desktopwidget_dynamic.ability.base.DWAbsProvider",
            AmapRouteContract.WAKEUP_RECEIVER
        )) {
            try {
                val receiverClass = XposedHelpers.findClass(receiverName, classLoader)
                XposedHelpers.findAndHookMethod(
                    receiverClass,
                    "onReceive",
                    Context::class.java,
                    Intent::class.java,
                    receiverCallback
                )
                XposedBridge.log("$TAG Amap route receiver hooked: ${receiverClass.simpleName}")
            } catch (t: Throwable) {
                XposedBridge.log("$TAG Amap route receiver hook failed: $receiverName: ${t.message}")
            }
        }
        try {
            val mapTool = XposedHelpers.findClass("com.amap.bundle.maptool.MapToolService", classLoader)
            XposedBridge.hookAllMethods(
                mapTool,
                "getMapPointFromLatestLocation",
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val lon = AmapRouteQuery.activeOriginLon ?: return
                        val lat = AmapRouteQuery.activeOriginLat ?: return
                        val geoPoint = AmapRouteQuery.geoPoint(classLoader, lon, lat) ?: return
                        param.result = geoPoint
                    }
                }
            )
            XposedBridge.log("$TAG Amap map tool fallback hooked")
        } catch (t: Throwable) {
            XposedBridge.log("$TAG Amap map tool hook failed: ${t.message}")
        }
    }
}
