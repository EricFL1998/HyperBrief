package io.github.ericfl1998.hyperbrief.data.source

import io.github.ericfl1998.hyperbrief.data.model.CarData
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * 小鹏汽车车辆状态解析器。
 *
 * 数据来源包括桌面小组件（WidgetProviderSmall/Wide/Large 的 RemoteViews 文本）、
 * XpMMKV / SharedPreferences / Room 缓存中的 JSON 字段。
 */
internal object XpengCarDataParser {
    private val BATTERY_KEYS = setOf(
        "batterysoc", "chargesoc", "soc", "batterypercent", "batterypercentage",
        "batterylevel", "residuebattery", "currentbattery", "batteryvalue", "socpercent",
        "remainbattery", "electricquantity"
    )
    private val RANGE_KEYS = setOf(
        "availabledistance", "remainingrange", "remainingrangekm", "remainrange", "range",
        "maxrangesoc", "totalendurancemileage", "batteryendurance", "electricrange",
        "evrange", "cltcrange", "drivingrange", "remainmileage", "leftrange"
    )
    private val FUEL_RANGE_KEYS = setOf("fuelavailabledistance", "fuelrange", "fuelremainingrange")
    private val FUEL_PERCENT_KEYS = setOf("fueltankremainpercent", "fuelpercent", "oilpercent", "fuellevel")
    private val MILEAGE_KEYS = setOf(
        "totalmileage", "odometer", "totalodometer", "mileage", "totaldistance", "odometerinfo"
    )
    private val INSIDE_TEMP_KEYS = setOf(
        "insidetemperature", "insidetemp", "cabintemperature", "cabintemp",
        "incartemperature", "indoortemperature", "innertemperature", "interiortemperature"
    )
    private val OUTSIDE_TEMP_KEYS = setOf(
        "outsidetemperature", "outsidetemp", "outdoortemperature", "outdoortemp",
        "ambienttemperature", "externaltemperature", "envtemperature"
    )
    private val CHARGE_KEYS = setOf(
        "chargingstate", "chargestate", "chargestatus", "chargingstatus", "ischarging",
        "charging", "chargeconnectorstatus", "fastchargeportstatus"
    )
    private val MODEL_KEYS = setOf(
        "vehiclename", "carname", "carmodel", "vehiclemodel", "modelname",
        "seriesname", "vehicleseries", "vehicletype", "carnickname"
    )
    private val SCORE_KEYS = BATTERY_KEYS + RANGE_KEYS + CHARGE_KEYS + MILEAGE_KEYS
    private val JSON_KEYWORDS = listOf(
        "batterySoc", "chargeInfo", "availableDistance", "odometerInfo", "chargingState",
        "totalMileage", "tpms", "chargeState"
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
        val range = CarJsonSupport.normalizeDistanceKm(CarJsonSupport.findNumber(obj, RANGE_KEYS))
        val fuelRange = CarJsonSupport.normalizeDistanceKm(CarJsonSupport.findNumber(obj, FUEL_RANGE_KEYS))
        val fuelPercent = CarJsonSupport.findNumber(obj, FUEL_PERCENT_KEYS)?.toInt()?.takeIf { it in 0..100 }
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
            remainingRangeKm = range ?: fuelRange,
            cltcRangeKm = CarJsonSupport.normalizeDistanceKm(CarJsonSupport.findNumber(obj, setOf("maxrangesoc", "cltcrange")))
                ?.takeIf { it != (range ?: fuelRange) },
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
                if (raw.contains("总里程") || raw.contains("累计")) null
                else Regex("""-?\d{1,5}(?:\.\d+)?""").find(raw)?.value?.toDoubleOrNull()?.roundToInt()
            }
        }
        val socRaw = byId["charge_soc"]
        val soc = socRaw?.let { raw ->
            val value = Regex("""(\d{1,3})(?:\.\d+)?\s*%?""").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
            value?.let { CarJsonSupport.normalizeBattery(it.toDouble()) }
        } ?: Regex("""(\d{1,3})\s*%""").find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..100 }
        val odometerValue = idNumber("odometer_info")
        val superCharge = idNumber("tv_super_charge")
        val superFuel = idNumber("tv_super_fuel")
        val kmTokens = Regex("""(\d{1,5}(?:\.\d+)?)\s*(?:km|KM|公里)""").findAll(joined)
            .mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        val odometerText = byId["odometer_info"].orEmpty()
        val isOdometerMileage = odometerText.contains("总里程") || odometerText.contains("累计") || joined.contains("总里程")
        val range = when {
            odometerValue != null && !isOdometerMileage -> odometerValue
            superCharge != null && superFuel != null -> superCharge + superFuel
            superCharge != null -> superCharge
            superFuel != null -> superFuel
            kmTokens.isNotEmpty() -> kmTokens.first().roundToInt()
            else -> null
        }?.takeIf { it in 0..2000 }
        val mileage = when {
            odometerValue != null && isOdometerMileage -> odometerValue.toDouble()
            joined.contains("总里程") -> kmTokens.lastOrNull()
            else -> null
        }?.takeIf { it >= 0.0 }
        val charging = when {
            joined.contains("充电中") || joined.contains("正在充电") || joined.contains("充电剩余") -> 1
            joined.contains("未充电") || joined.contains("未在充电") -> 0
            else -> null
        }
        val tires = TirePressureParser.parseText(joined)
        val model = Regex("""(小鹏)?\s?(P[3579]|G[3679]|X9|MONA\s?M03)\b""", RegexOption.IGNORE_CASE)
            .find(joined)?.value?.trim()?.take(30).orEmpty()
        return CarData(
            model = model,
            batteryPercent = soc,
            remainingRangeKm = range,
            cltcRangeKm = superCharge?.takeIf { it != range && superFuel != null },
            totalMileageKm = mileage,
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
            is Number -> value.toInt().takeIf { it == 0 || it == 1 }
            is String -> {
                val text = value.trim().uppercase()
                when {
                    text == "TRUE" || text == "1" || text.contains("CHARGING") && !text.contains("NOT") ||
                        text.contains("充电中") || text.contains("正在充电") -> 1
                    text == "FALSE" || text == "0" || text.contains("NOT_CHARGING") ||
                        text.contains("IDLE") || text.contains("STOP") || text.contains("未充电") -> 0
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
        val battery = valueFor("batterySoc", "chargeSoc", "batteryPercent", "soc")
            ?.roundToInt()?.takeIf { it in 0..100 }
        val range = valueFor(
            "availableDistance", "remainingRange", "remainRange", "maxRangeSoc", "range"
        )?.roundToInt()?.takeIf { it in 0..2000 }
        val mileage = valueFor("totalMileage", "odometer", "totalDistance")?.takeIf { it >= 0.0 }
        val inside = valueFor("insideTemp", "cabinTemperature", "insideTemperature")?.takeIf { it in -50.0..80.0 }
        val outside = valueFor("outsideTemp", "outsideTemperature", "ambientTemperature")?.takeIf { it in -60.0..80.0 }
        val charge = when {
            Regex("""(?i)"?(isCharging|charging)"?\s*[:=]\s*true""").containsMatchIn(text) -> 1
            text.contains("充电中") || text.contains("正在充电") -> 1
            text.contains("未充电") -> 0
            else -> valueFor("chargingState", "chargeState", "chargeStatus")?.roundToInt()
                ?.takeIf { it == 0 || it == 1 }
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
