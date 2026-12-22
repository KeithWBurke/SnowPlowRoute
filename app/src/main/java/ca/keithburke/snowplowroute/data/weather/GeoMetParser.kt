package ca.keithburke.snowplowroute.data.weather

import ca.keithburke.snowplowroute.domain.ClimateStation
import ca.keithburke.snowplowroute.domain.HourlyWeatherSample
import ca.keithburke.snowplowroute.domain.SnowfallMath
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

data class DailySnowRecord(
    val year: Int,
    val month: Int,
    val day: Int,
    val totalSnowCm: Double?,
    val stationName: String?,
    val climateIdentifier: String?,
)

class GeoMetParseException(message: String, cause: Throwable? = null) : Exception(message, cause)

object GeoMetParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseDaily(raw: String): List<DailySnowRecord> {
        return features(raw).mapNotNull { feature ->
            val props = feature["properties"] as? JsonObject ?: return@mapNotNull null
            val year = intOf(props, "LOCAL_YEAR") ?: return@mapNotNull null
            val month = intOf(props, "LOCAL_MONTH") ?: return@mapNotNull null
            val day = intOf(props, "LOCAL_DAY") ?: return@mapNotNull null
            DailySnowRecord(
                year = year,
                month = month,
                day = day,
                totalSnowCm = snowAmount(props),
                stationName = stringOf(props, "STATION_NAME"),
                climateIdentifier = stringOf(props, "CLIMATE_IDENTIFIER"),
            )
        }
    }

    fun parseHourly(raw: String): List<HourlyWeatherSample> {
        return features(raw).mapNotNull { feature ->
            val props = feature["properties"] as? JsonObject ?: return@mapNotNull null
            val hour = intOf(props, "LOCAL_HOUR") ?: return@mapNotNull null
            HourlyWeatherSample(
                hour = hour,
                tempC = doubleOf(props, "TEMP"),
                precipMm = doubleOf(props, "PRECIP_AMOUNT"),
                weatherDescription = stringOf(props, "WEATHER_ENG_DESC"),
            )
        }
    }

    fun parseStations(raw: String): List<ClimateStation> {
        return features(raw).mapNotNull { feature ->
            val props = feature["properties"] as? JsonObject ?: return@mapNotNull null
            val id = stringOf(props, "CLIMATE_IDENTIFIER") ?: return@mapNotNull null
            val name = stringOf(props, "STATION_NAME") ?: id
            val coords = (feature["geometry"] as? JsonObject)?.get("coordinates") as? JsonArray
            val lon = coords?.getOrNull(0)?.let { (it as? JsonPrimitive)?.asDouble() }
                ?: decimalCoord(props, "LONGITUDE")
            val lat = coords?.getOrNull(1)?.let { (it as? JsonPrimitive)?.asDouble() }
                ?: decimalCoord(props, "LATITUDE")
            if (lat == null || lon == null) return@mapNotNull null
            ClimateStation(
                climateIdentifier = id,
                stationName = name,
                latitude = lat,
                longitude = lon,
                dailyLastDate = stringOf(props, "DLY_LAST_DATE", "LAST_DATE"),
                hasHourlyData = stringOf(props, "HAS_HOURLY_DATA").equals("Y", ignoreCase = true),
                country = stringOf(props, "COUNTRY") ?: "CAN",
            )
        }
    }

    fun sameDateComparison(
        records: List<DailySnowRecord>,
        selectedDate: String,
    ): Triple<Double?, Double?, List<Double>> {
        val year = selectedDate.take(4).toInt()
        val month = selectedDate.substring(5, 7).toInt()
        val day = selectedDate.substring(8, 10).toInt()
        val sameDay = records.filter { it.month == month && it.day == day }
        val thisYear = sameDay.firstOrNull { it.year == year }?.totalSnowCm
        val lastYear = sameDay.firstOrNull { it.year == year - 1 }?.totalSnowCm
        val prior = sameDay.filter { it.year < year }.mapNotNull { it.totalSnowCm }
        return Triple(thisYear, lastYear, prior)
    }

    private fun snowAmount(props: JsonObject): Double? {
        val flag = stringOf(props, "TOTAL_SNOW_FLAG", "TOTAL_SNOWFALL_FLAG")
        if (flag.equals("M", ignoreCase = true)) return null
        return doubleOf(props, "TOTAL_SNOW", "TOTAL_SNOWFALL")
    }

    private fun features(raw: String): List<JsonObject> {
        val root = try {
            json.parseToJsonElement(raw)
        } catch (error: Exception) {
            throw GeoMetParseException("GeoMet response is not valid JSON.", error)
        } as? JsonObject ?: throw GeoMetParseException("GeoMet response must be a JSON object.")
        val array = root["features"] as? JsonArray ?: return emptyList()
        return array.mapNotNull { it as? JsonObject }
    }

    private fun decimalCoord(props: JsonObject, key: String): Double? {
        val raw = doubleOf(props, key) ?: return null
        // Station metadata stores lat/lon as integer millionths of a degree.
        return if (kotlin.math.abs(raw) > 180.0) raw / 10_000_000.0 else raw
    }

    private fun stringOf(obj: JsonObject, vararg keys: String): String? {
        keys.forEach { key ->
            val primitive = obj[key] as? JsonPrimitive ?: return@forEach
            val content = primitive.contentOrNull?.trim()
            if (!content.isNullOrEmpty() && content != "null") return content
        }
        return null
    }

    private fun doubleOf(obj: JsonObject, vararg keys: String): Double? {
        keys.forEach { key ->
            val value = obj[key] ?: return@forEach
            if (value is JsonNull) return@forEach
            val primitive = value as? JsonPrimitive ?: return@forEach
            primitive.doubleOrNull?.let { return it }
            primitive.contentOrNull?.toDoubleOrNull()?.let { return it }
        }
        return null
    }

    private fun intOf(obj: JsonObject, vararg keys: String): Int? {
        keys.forEach { key ->
            val primitive = obj[key] as? JsonPrimitive ?: return@forEach
            primitive.intOrNull?.let { return it }
            primitive.contentOrNull?.toIntOrNull()?.let { return it }
            primitive.doubleOrNull?.toInt()?.let { return it }
        }
        return null
    }

    private fun JsonPrimitive.asDouble(): Double? = doubleOrNull ?: contentOrNull?.toDoubleOrNull()
}

object CanadaLocation {
    fun isCanadian(countryCode: String?, latitude: Double, longitude: Double): Boolean {
        if (!countryCode.isNullOrBlank()) {
            return countryCode.equals("CA", ignoreCase = true) || countryCode.equals("CAN", ignoreCase = true)
        }
        return SnowfallMath.isInCanada(latitude, longitude)
    }
}
