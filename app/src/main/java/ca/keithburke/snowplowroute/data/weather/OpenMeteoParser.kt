package ca.keithburke.snowplowroute.data.weather

import ca.keithburke.snowplowroute.domain.CityForecast
import ca.keithburke.snowplowroute.domain.CurrentConditions
import ca.keithburke.snowplowroute.domain.ForecastSlot
import ca.keithburke.snowplowroute.domain.ForecastSlotSpec
import ca.keithburke.snowplowroute.domain.RollingForecast
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object OpenMeteoParser {
    private val HOUR_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

    fun parse(raw: String, city: String, now: LocalDateTime): CityForecast {
        val json = JSONObject(raw)
        val current = json.optJSONObject("current")
            ?: throw IllegalStateException("Forecast did not include current conditions.")
        val currentCode = current.optInt("weather_code", 3)
        val currentCondition = RollingForecast.conditionFor(currentCode)
        val hourly = json.optJSONObject("hourly")
            ?: throw IllegalStateException("Forecast did not include hourly data.")
        val hours = readHours(hourly)
        val slots = RollingForecast.upcomingSlots(now).map { spec -> aggregate(spec, hours) }
        return CityForecast(
            city = city,
            current = CurrentConditions(
                temperatureC = current.optDouble("temperature_2m"),
                feelsLikeC = current.optDouble("apparent_temperature").takeIf { current.has("apparent_temperature") && !current.isNull("apparent_temperature") },
                condition = currentCondition.first,
                icon = currentCondition.second,
                weatherCode = currentCode,
            ),
            slots = slots,
        )
    }

    private fun readHours(hourly: JSONObject): List<HourSample> {
        val times = hourly.optJSONArray("time") ?: return emptyList()
        val temps = hourly.optJSONArray("temperature_2m")
        val feels = hourly.optJSONArray("apparent_temperature")
        val pops = hourly.optJSONArray("precipitation_probability")
        val snow = hourly.optJSONArray("snowfall")
        val codes = hourly.optJSONArray("weather_code")
        return List(times.length()) { index ->
            HourSample(
                time = LocalDateTime.parse(times.getString(index), HOUR_FORMAT),
                temperatureC = temps?.optDouble(index) ?: 0.0,
                feelsLikeC = feels?.optDouble(index),
                precipProbability = pops?.optInt(index) ?: 0,
                snowfallCm = snow?.optDouble(index) ?: 0.0,
                weatherCode = codes?.optInt(index) ?: 3,
            )
        }
    }

    private fun aggregate(spec: ForecastSlotSpec, hours: List<HourSample>): ForecastSlot {
        val matching = hours.filter { sample ->
            sample.time.toLocalDate() == spec.date &&
                sample.time.hour >= spec.startHour &&
                sample.time.hour < spec.endHourExclusive
        }
        val code = matching.maxByOrNull { RollingForecast.severity(it.weatherCode) }?.weatherCode ?: 3
        val condition = RollingForecast.conditionFor(code)
        val temperature = if (matching.isEmpty()) 0.0 else matching.map { it.temperatureC }.average()
        return ForecastSlot(
            label = spec.label,
            date = spec.date.toString(),
            period = spec.period,
            temperatureC = temperature,
            condition = condition.first,
            icon = condition.second,
            weatherCode = code,
            precipProbability = matching.maxOfOrNull { it.precipProbability } ?: 0,
            snowfallCm = matching.sumOf { it.snowfallCm },
        )
    }

    private data class HourSample(
        val time: LocalDateTime,
        val temperatureC: Double,
        val feelsLikeC: Double?,
        val precipProbability: Int,
        val snowfallCm: Double,
        val weatherCode: Int,
    )
}
