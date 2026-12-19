package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarData
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * 理想汽车车辆状态解析器。
 *
 * 数据来源包括：
 * - 桌面小组件（BaseAppWidget / VehicleLargeAppWidget 使用 DynamicinfoRes 渲染）；
 * - CardCacheHelper 写入 MMKV 的 widget_vehicle_status（VehicleStatusBean JSON）；
 * - MVehicleStateManager 缓存到本地的 DynamicInfoRes JSON。
 */
internal object LiAutoCarDataParser {
    private val BATTERY_KEYS = setOf(
        "residuebattery", "currentbattery", "batterypercent", "batterypercentage",
        "batterylevel", "batterysoc", "soc", "stateofcharge", "electricquantity",
        "residuebatterypercent", "batteryvalue"
    )
    private val TOTAL_RANGE_KEYS = setOf(
        "totalendurancemileage", "totalendurance", "remainingrange", "remainingrangekm",
        "remainingmileage", "endurancerange", "drivingrange", "range"
    )
    private val BATTERY_RANGE_KEYS = setOf(
        "batteryendurance", "batteryendurancemileage", "electricendurance", "electricrange",
        "evrange", "evendurance", "cltcendurance", "cltcrange", "batteryrange"
    )
    private val FUEL_RANGE_KEYS = setOf(
        "fuelendurance", "fuelendurancemileage", "oilendurancemileage", "oilendurance",
        "fuelrange", "oilrange"
    )
    private val FUEL_PERCENT_KEYS = setOf("fuelpercent", "oilpercent", "residuefuelpercent", "fuellevel")
    private val MILEAGE_KEYS = setOf(
        "totalmileage", "totalmileagekm", "totalodometer", "odometer", "mileage",
        "totaldistance", "accumulatedmileage"
    )
    private val INSIDE_TEMP_KEYS = setOf(
        "indoortemperature", "insidetemperature", "insidetemp", "tempvalue",
        "cabintemperature", "incartemperature", "carindoortemperature", "innertemp"
    )
    private val OUTSIDE_TEMP_KEYS = setOf(
        "outdoortemperature", "outsidetemperature", "outsidetemp", "outdoortemp",
        "ambienttemperature", "envtemp", "externaltemperature"
    )
    private val CHARGE_KEYS = setOf("chargestatus", "chargingstatus", "chargestate", "ischarging", "charging")
    private val MODEL_KEYS = setOf(
        "vehiclename", "carname", "carmodel", "vehiclemodel", "modelname",
        "seriesname", "vehiclelistname", "vehiclealiasname", "autoname"
    )
    private val SCORE_KEYS = BATTERY_KEYS + TOTAL_RANGE_KEYS + BATTERY_RANGE_KEYS + CHARGE_KEYS + MILEAGE_KEYS
    private val JSON_KEYWORDS = listOf(
        "currentBattery", "residueBattery", "batteryEnduranceMileage", "totalEnduranceMileage",
        "vehEnergy", "enduranceStatus", "chargeStatus", "widget_vehicle_status"
    )

    fun looksLikeVehicleData(raw: String): Boolean {
        if (raw.length < 12 || raw.length > 400_000) return false
        val lower = raw.lowercase()
        return JSON_KEYWORDS.any { lower.contains(it.lowercase()) }
    }

    fun parse(raw: String, now: Long = System.currentTimeMillis()): CarData? {
        if (raw.isBlank()) return null
        val root = CarJsonSupport.extractBestJson(raw, JSON_KEYWORDS, SCORE_KEYS)
        if (root != null) parseObject(root, now)?.let { return it }
        return parseTextFallback(raw, now)
    }

    fun parseObject(obj: JSONObject, now: Long = System.currentTimeMillis()): CarData? {
        val battery = CarJsonSupport.findNumber(obj, BATTERY_KEYS)?.let(CarJsonSupport::normalizeBattery)
        val totalRange = CarJsonSupport.normalizeDistanceKm(CarJsonSupport.findNumber(obj, TOTAL_RANGE_KEYS))
        val batteryRange = CarJsonSupport.normalizeDistanceKm(CarJsonSupport.findNumber(obj, BATTERY_RANGE_KEYS))
        val fuelRange = CarJsonSupport.normalizeDistanceKm(CarJsonSupport.findNumber(obj, FUEL_RANGE_KEYS))
        val range = totalRange ?: when {
            batteryRange != null && fuelRange != null -> CarJsonSupport.normalizeDistanceKm(batteryRange.toDouble() + fuelRange)
            else -> batteryRange ?: fuelRange
        }
        val fuelPercent = CarJsonSupport.findNumber(obj, FUEL_PERCENT_KEYS)?.toInt()?.takeIf { it in 0..100 }
            ?: CarJsonSupport.findNumber(obj, setOf("residuefuel"))?.takeIf { it in 0.0..100.0 }?.roundToInt()
        val mileage = CarJsonSupport.normalizeMileageKm(CarJsonSupport.findNumber(obj, MILEAGE_KEYS))
        val inside = CarJsonSupport.findNumber(obj, INSIDE_TEMP_KEYS)?.takeIf { it in -50.0..80.0 }
        val outside = CarJsonSupport.findNumber(obj, OUTSIDE_TEMP_KEYS)?.takeIf { it in -60.0..80.0 }
        val charge = parseCharge(obj)
        val model = CarJsonSupport.findString(obj, MODEL_KEYS).orEmpty().trim().take(30)
        val tires = TirePressureParser.parseJson(obj)
        return CarData(
            model = model,
            batteryPercent = battery,
            fuelPercent = fuelPercent,
            remainingRangeKm = range,
            cltcRangeKm = batteryRange?.takeIf { it != range && fuelRange == null },
            totalMileageKm = mileage,
            insideTempC = inside,
            outsideTempC = outside,
            chargeState = charge,
            frontLeftTireKpa = tires.frontLeftKpa,
            frontRightTireKpa = tires.frontRightKpa,
            rearLeftTireKpa = tires.rearLeftKpa,
            rearRightTireKpa = tires.rearRightKpa,
            updatedAt = now
        ).takeIf { it.hasData }
    }

    fun parseWidgetTexts(texts: List<String>, now: Long = System.currentTimeMillis()): CarData? {
        if (texts.isEmpty()) return null
        val joined = texts.joinToString(" ")
        val byId = texts.mapNotNull { text ->
            val index = text.indexOf('=')
            if (index <= 0) null else text.substring(0, index).lowercase() to text.substring(index + 1).trim()
        }.toMap()
        fun idNumber(vararg ids: String): Int? = ids.firstNotNullOfOrNull { id ->
            byId[id]?.let { raw ->
                Regex("""-?\d{1,5}(?:\.\d+)?""").find(raw)?.value?.toDoubleOrNull()?.roundToInt()
            }
        }
        val totalRange = idNumber("tv_endurance", "tv_total_endurance")
        val batteryRange = idNumber("tv_electricity_value")
        val fuelRange = idNumber("tv_oil_value")
        val kmTokens = Regex("""(\d{1,5}(?:\.\d+)?)\s*(?:km|KM|公里)""").findAll(joined)
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        val range = totalRange
            ?: when {
                batteryRange != null && fuelRange != null -> batteryRange + fuelRange
                else -> batteryRange ?: fuelRange ?: kmTokens.firstOrNull()?.roundToInt()
            }?.takeIf { it in 0..2000 }
        val percentTokens = Regex("""(\d{1,3})\s*%""").findAll(joined)
            .mapNotNull { it.groupValues[1].toIntOrNull() }.filter { it in 0..100 }.toList()
        val chargingValue = idNumber("tv_charging_value")?.takeIf { it in 0..100 }
        val battery = chargingValue ?: percentTokens.firstOrNull()
        val charging = when {
            joined.contains("充电中") || joined.contains("正在充电") || joined.contains("预计") -> 1
            byId["tv_charge_status"]?.contains("充电") == true -> 1
            joined.contains("未充电") -> 0
            else -> null
        }
        val tires = TirePressureParser.parseText(joined)
        val model = Regex("""理想\s?(?:L\d{1,2}|MEGA|i\d{1,2})""", RegexOption.IGNORE_CASE).find(joined)?.value?.trim().orEmpty()
        return CarData(
            model = model,
            batteryPercent = battery,
            remainingRangeKm = range,
            cltcRangeKm = batteryRange?.takeIf { it != range && fuelRange == null },
            chargeState = charging,
            frontLeftTireKpa = tires.frontLeftKpa,
            frontRightTireKpa = tires.frontRightKpa,
            rearLeftTireKpa = tires.rearLeftKpa,
            rearRightTireKpa = tires.rearRightKpa,
            updatedAt = now
        ).takeIf { it.hasData }
    }

    private fun parseCharge(obj: JSONObject): Int? {
        val value = CarJsonSupport.findScalar(obj, CHARGE_KEYS) ?: return null
        return when (value) {
            is Boolean -> if (value) 1 else 0
            is Number -> if (value.toInt() == 50) 1 else 0
            is String -> {
                val text = value.trim()
                when {
                    text == "50" || text.contains("充电中") || text.contains("正在充电") ||
                        text.equals("charging", ignoreCase = true) || text.equals("true", ignoreCase = true) -> 1
                    text.contains("未充电") || text.equals("false", ignoreCase = true) || text == "0" -> 0
                    else -> null
                }
            }
            else -> null
        }
    }

    private fun parseTextFallback(text: String, now: Long): CarData? {
        fun valueFor(vararg keys: String): Double? {
            for (key in keys) {
                val escaped = Regex.escape(key)
                val match = Regex("""(?i)"?$escaped"?\s*[:=]\s*"?(-?\d+(?:\.\d+)?)""").find(text) ?: continue
                match.groupValues[1].toDoubleOrNull()?.let { return it }
            }
            return null
        }
        val battery = valueFor("residueBattery", "currentBattery", "batteryPercent", "soc")
            ?.roundToInt()?.takeIf { it in 0..100 }
        val range = valueFor(
            "totalEnduranceMileage", "batteryEnduranceMileage", "batteryEndurance",
            "remainingRange", "endurance"
        )?.roundToInt()?.takeIf { it in 0..2000 }
        val mileage = valueFor("totalMileage", "totalMileageKm", "odometer")?.takeIf { it >= 0.0 }
        val inside = valueFor("indoorTemperature", "insideTemp", "tempValue")?.takeIf { it in -50.0..80.0 }
        val outside = valueFor("outdoorTemperature", "outsideTemp", "ambientTemperature")?.takeIf { it in -60.0..80.0 }
        val charge = when {
            Regex("""(?i)"?(chargeStatus|isCharging)"?\s*[:=]\s*"?50""").containsMatchIn(text) -> 1
            Regex("""(?i)"?(isCharging|charging)"?\s*[:=]\s*true""").containsMatchIn(text) -> 1
            text.contains("充电中") || text.contains("正在充电") -> 1
            else -> valueFor("chargeStatus")?.roundToInt()?.let { if (it == 50) 1 else 0 }
        }
        val model = Regex("""(?i)"?(vehicleName|carName|carModel|vehicleModel|seriesName)"?\s*[:=]\s*"([^"]{1,40})"""")
            .find(text)?.groupValues?.getOrNull(2)?.trim()?.take(30).orEmpty()
        val tires = TirePressureParser.parseText(text)
        if (battery == null && range == null && mileage == null && inside == null && outside == null && !tires.hasData) return null
        return CarData(
            model = model,
            batteryPercent = battery,
            remainingRangeKm = range,
            totalMileageKm = mileage,
            insideTempC = inside,
            outsideTempC = outside,
            chargeState = charge,
            frontLeftTireKpa = tires.frontLeftKpa,
            frontRightTireKpa = tires.frontRightKpa,
            rearLeftTireKpa = tires.rearLeftKpa,
            rearRightTireKpa = tires.rearRightKpa,
            updatedAt = now
        ).takeIf { it.hasData }
    }
}
