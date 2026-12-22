package ca.keithburke.snowplowroute.data.weather

import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class OpenMeteoDaySnow(
    val date: String,
    val dailySnowCm: Double?,
    val hourlySnowCm: List<Double>,
)

object OpenMeteoSnow {
    fun url(latitude: Double, longitude: Double, date: String, today: LocalDate = LocalDate.now()): String {
        val target = LocalDate.parse(date)
        val ageDays = ChronoUnit.DAYS.between(target, today)
        return if (ageDays in 0..92) {
            "https://api.open-meteo.com/v1/forecast?" +
                "latitude=$latitude&longitude=$longitude" +
                "&past_days=92&forecast_days=3" +
                "&hourly=snowfall&daily=snowfall_sum&timezone=auto"
        } else {
            "https://archive-api.open-meteo.com/v1/archive?" +
                "latitude=$latitude&longitude=$longitude" +
                "&start_date=$date&end_date=$date" +
                "&hourly=snowfall&daily=snowfall_sum&timezone=auto"
        }
    }

    fun parseDay(raw: String, date: String): OpenMeteoDaySnow {
        val json = JSONObject(raw)
        val hourly = json.optJSONObject("hourly")
        val times = hourly?.optJSONArray("time")
        val snow = hourly?.optJSONArray("snowfall")
        val hours = MutableList(24) { 0.0 }
        if (times != null && snow != null) {
            for (index in 0 until times.length()) {
                val stamp = times.optString(index)
                if (!stamp.startsWith(date) || stamp.length < 13) continue
                val hour = stamp.substring(11, 13).toIntOrNull() ?: continue
                if (hour in 0..23) {
                    hours[hour] = snow.optDouble(index, 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                }
            }
        }
        val daily = json.optJSONObject("daily")
        val dailyTimes = daily?.optJSONArray("time")
        val dailySnow = daily?.optJSONArray("snowfall_sum")
        var dailyValue: Double? = null
        if (dailyTimes != null && dailySnow != null) {
            for (index in 0 until dailyTimes.length()) {
                if (dailyTimes.optString(index) == date && !dailySnow.isNull(index)) {
                    dailyValue = dailySnow.optDouble(index)
                }
            }
        }
        return OpenMeteoDaySnow(date, dailyValue, hours)
    }
}
