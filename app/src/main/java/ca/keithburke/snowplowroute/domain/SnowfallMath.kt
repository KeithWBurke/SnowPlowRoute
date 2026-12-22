package ca.keithburke.snowplowroute.domain

import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

data class HourlyWeatherSample(
    val hour: Int,
    val tempC: Double?,
    val precipMm: Double?,
    val weatherDescription: String? = null,
)

data class HourlySnowEstimate(
    val hourlyCm: List<Double>,
    val available: Boolean,
    val note: String?,
)

data class HourlyChartScale(
    val maxDisplay: Double,
    val ticks: List<Double>,
    val unit: SnowUnit,
)

object SnowfallMath {
    const val CM_PER_INCH = 2.54
    const val HOURS_IN_DAY = 24
    const val SNOW_TEMP_C = 1.0
    const val CANADA_ONLY_NOTICE = "Canadian locations only (ECCC stations)"
    const val HOURLY_UNAVAILABLE = "Hourly breakdown unavailable for this station/date"
    const val ECCC_ATTRIBUTION = "Weather data: Environment and Climate Change Canada (MSC GeoMet)"

    fun cmToInches(cm: Double): Double = cm / CM_PER_INCH

    fun inchesToCm(inches: Double): Double = inches * CM_PER_INCH

    fun convert(cm: Double, unit: SnowUnit): Double = when (unit) {
        SnowUnit.CM -> cm
        SnowUnit.INCH -> cmToInches(cm)
    }

    fun unitLabel(unit: SnowUnit): String = when (unit) {
        SnowUnit.CM -> "cm"
        SnowUnit.INCH -> "in"
    }

    fun formatAmount(cm: Double?, unit: SnowUnit): String {
        if (cm == null) return "—"
        val value = convert(cm, unit)
        val pattern = if (unit == SnowUnit.CM) "%.1f" else "%.2f"
        return String.format(Locale.US, pattern, value) + " " + unitLabel(unit)
    }

    fun hourlyChartScale(maxHourlyCm: Double, unit: SnowUnit, tickCount: Int = 5): HourlyChartScale {
        val intervals = (tickCount - 1).coerceAtLeast(1)
        val displayMax = convert(maxHourlyCm.coerceAtLeast(0.0), unit)
        val defaultMax = if (unit == SnowUnit.CM) 2.0 else 1.0
        val target = maxOf(displayMax, defaultMax)
        val step = niceAxisStep(target / intervals, unit)
        val maxDisplay = step * intervals
        val ticks = List(intervals + 1) { index -> roundAxis(index * step) }
        return HourlyChartScale(maxDisplay = maxDisplay, ticks = ticks, unit = unit)
    }

    fun formatAxisTick(displayValue: Double, unit: SnowUnit): String {
        val rounded = roundAxis(displayValue)
        return when (unit) {
            SnowUnit.CM -> {
                val number = if (rounded == 0.0) {
                    "0"
                } else if (rounded % 1.0 == 0.0) {
                    rounded.toInt().toString()
                } else {
                    String.format(Locale.US, "%.1f", rounded)
                }
                "$number cm"
            }
            SnowUnit.INCH -> {
                if (rounded == 0.0) "0" else String.format(Locale.US, "%.1f in", rounded)
            }
        }
    }

    private fun niceAxisStep(roughStep: Double, unit: SnowUnit): Double {
        val candidates = if (unit == SnowUnit.CM) {
            listOf(0.5, 1.0, 2.0, 2.5, 5.0, 10.0, 20.0, 25.0, 50.0)
        } else {
            listOf(0.25, 0.5, 1.0, 2.0, 2.5, 5.0, 10.0)
        }
        return candidates.firstOrNull { it + 1e-9 >= roughStep }
            ?: (kotlin.math.ceil(roughStep / candidates.last()) * candidates.last())
    }

    private fun roundAxis(value: Double): Double = round(value * 100.0) / 100.0

    fun normalizeHourly(hourly: List<Double>?): List<Double> {
        val source = hourly.orEmpty()
        return List(HOURS_IN_DAY) { index ->
            source.getOrNull(index)?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        }
    }

    /**
     * Per-hour snowfall from midnight through 11 PM.
     * Index 0 is 12:00 AM–1:00 AM; index 14 is 2:00 PM–3:00 PM.
     */
    fun hourlyPoints(hourlyCm: List<Double>?): List<HourlySnowPoint> {
        val hours = normalizeHourly(hourlyCm)
        var running = 0.0
        return hours.mapIndexed { hour, amount ->
            running += amount
            HourlySnowPoint(
                hour = hour,
                hourlyCm = amount,
                cumulativeCm = roundCm(running),
            )
        }
    }

    /**
     * Running total from midnight through each hour.
     * Index 0 is 12:00 AM–1:00 AM; index 14 is through 2:00 PM.
     */
    fun cumulativeHourly(hourlyCm: List<Double>?): List<HourlySnowPoint> = hourlyPoints(hourlyCm)

    fun climatologyAverage(dailyTotalsCm: List<Double>): Double? {
        val usable = dailyTotalsCm.filter { it.isFinite() }
        if (usable.isEmpty()) return null
        return roundCm(usable.average())
    }

    /**
     * Estimate hourly snowfall from climate-hourly precip and temperature.
     * 1 mm liquid precip at or below 1°C is treated as 1.0 cm snow.
     * When an official daily TOTAL_SNOW is available, hourly bars are scaled so
     * the 24-hour cumulative total matches that daily amount.
     */
    fun estimateHourlySnow(
        samples: List<HourlyWeatherSample>,
        dailySnowCm: Double?,
    ): HourlySnowEstimate {
        if (samples.isEmpty()) {
            return HourlySnowEstimate(List(HOURS_IN_DAY) { 0.0 }, false, HOURLY_UNAVAILABLE)
        }
        val buckets = MutableList(HOURS_IN_DAY) { 0.0 }
        samples.forEach { sample ->
            if (sample.hour !in 0 until HOURS_IN_DAY) return@forEach
            val temp = sample.tempC
            val precip = sample.precipMm
            if (temp != null && temp <= SNOW_TEMP_C && precip != null && precip > 0.0) {
                buckets[sample.hour] = precip
            }
        }

        if (dailySnowCm != null && dailySnowCm <= 0.0) {
            return HourlySnowEstimate(List(HOURS_IN_DAY) { 0.0 }, true, null)
        }

        val estimatedSum = buckets.sum()
        if (estimatedSum > 0.0 && dailySnowCm != null && dailySnowCm > 0.0) {
            val scale = dailySnowCm / estimatedSum
            return HourlySnowEstimate(buckets.map { roundCm(it * scale) }, true, null)
        }
        if (estimatedSum > 0.0) {
            return HourlySnowEstimate(buckets.map { roundCm(it) }, true, null)
        }

        return HourlySnowEstimate(List(HOURS_IN_DAY) { 0.0 }, false, HOURLY_UNAVAILABLE)
    }

    /**
     * Scale a real hourly snowfall profile so the 24-hour total matches an official
     * daily amount. Zero hours stay zero; the daily total is never split evenly.
     */
    fun scaleHourlyToDaily(hourlyCm: List<Double>?, dailySnowCm: Double?): HourlySnowEstimate {
        val hours = normalizeHourly(hourlyCm)
        val sum = hours.sum()
        if (sum <= 0.0) {
            val dailyIsZero = dailySnowCm != null && dailySnowCm <= 0.0
            return HourlySnowEstimate(hours, dailyIsZero, if (dailyIsZero) null else HOURLY_UNAVAILABLE)
        }
        if (dailySnowCm != null && dailySnowCm > 0.0) {
            val scale = dailySnowCm / sum
            return HourlySnowEstimate(hours.map { roundCm(it * scale) }, true, null)
        }
        return HourlySnowEstimate(hours.map { roundCm(it) }, true, null)
    }

    fun isLikelySnowHour(sample: HourlyWeatherSample): Boolean {
        val description = sample.weatherDescription.orEmpty().lowercase(Locale.US)
        val mentionsSnow = description.contains("snow") || description.contains("ice pellet")
        val coldEnough = sample.tempC != null && sample.tempC <= SNOW_TEMP_C
        return mentionsSnow || (coldEnough && (sample.precipMm ?: 0.0) > 0.0)
    }

    fun roundCm(value: Double): Double = round(value * 1000.0) / 1000.0

    fun locationKey(location: String): String =
        location.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ")

    fun hourLabel(hour: Int): String {
        val normalized = ((hour % 24) + 24) % 24
        val suffix = if (normalized < 12) "AM" else "PM"
        val display = when (normalized) {
            0 -> 12
            in 1..12 -> normalized
            else -> normalized - 12
        }
        return String.format(Locale.US, "%d:00 %s", display, suffix)
    }

    fun isInCanada(latitude: Double, longitude: Double): Boolean =
        latitude in 41.6..83.2 && longitude in -141.1..-52.5

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 2 * earthKm * atan2(sqrt(a), sqrt(1 - a))
    }
}

object StationSelector {
    fun nearestActive(
        origin: GeoPoint,
        stations: List<ClimateStation>,
        asOfDate: String,
        maxAgeYears: Int = 3,
    ): ClimateStation? {
        val cutoffYear = asOfDate.take(4).toIntOrNull()?.minus(maxAgeYears) ?: 0
        return stations
            .filter { station ->
                station.country.isNullOrBlank() || station.country.equals("CAN", ignoreCase = true)
            }
            .filter { station ->
                val lastYear = station.dailyLastDate?.take(4)?.toIntOrNull()
                lastYear == null || lastYear >= cutoffYear
            }
            .minByOrNull { station ->
                SnowfallMath.haversineKm(origin.latitude, origin.longitude, station.latitude, station.longitude)
            }
    }
}
