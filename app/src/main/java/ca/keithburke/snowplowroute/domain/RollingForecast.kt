package ca.keithburke.snowplowroute.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

enum class ForecastPeriodKind { MORNING, AFTERNOON, EVENING }

data class ForecastSlotSpec(
    val date: LocalDate,
    val period: ForecastPeriodKind,
    val label: String,
) {
    val startHour: Int
        get() = when (period) {
            ForecastPeriodKind.MORNING -> 6
            ForecastPeriodKind.AFTERNOON -> 12
            ForecastPeriodKind.EVENING -> 18
        }

    val endHourExclusive: Int
        get() = when (period) {
            ForecastPeriodKind.MORNING -> 12
            ForecastPeriodKind.AFTERNOON -> 18
            ForecastPeriodKind.EVENING -> 24
        }
}

data class CurrentConditions(
    val temperatureC: Double,
    val feelsLikeC: Double?,
    val condition: String,
    val icon: String,
    val weatherCode: Int,
)

data class ForecastSlot(
    val label: String,
    val date: String,
    val period: ForecastPeriodKind,
    val temperatureC: Double,
    val condition: String,
    val icon: String,
    val weatherCode: Int,
    val precipProbability: Int,
    val snowfallCm: Double,
)

data class CityForecast(
    val city: String,
    val current: CurrentConditions,
    val slots: List<ForecastSlot>,
)

object RollingForecast {
    fun upcomingSlots(now: LocalDateTime, count: Int = 6): List<ForecastSlotSpec> {
        val start = firstUpcoming(now)
        val slots = mutableListOf<ForecastSlotSpec>()
        var date = start.first
        var period = start.second
        repeat(count) {
            slots += ForecastSlotSpec(date, period, labelFor(now.toLocalDate(), date, period, now.hour))
            val next = nextPeriod(date, period)
            date = next.first
            period = next.second
        }
        return slots
    }

    fun formatTemperature(celsius: Double?, unit: SnowUnit): String {
        if (celsius == null) return "—"
        return if (unit == SnowUnit.CM) {
            String.format(Locale.US, "%.0f°C", celsius)
        } else {
            String.format(Locale.US, "%.0f°F", celsius * 9.0 / 5.0 + 32.0)
        }
    }

    fun conditionFor(weatherCode: Int): Pair<String, String> = when (weatherCode) {
        0 -> "Clear" to "☀️"
        1 -> "Mainly clear" to "🌤️"
        2 -> "Partly cloudy" to "⛅"
        3 -> "Cloudy" to "☁️"
        45, 48 -> "Fog" to "🌫️"
        51, 53, 55 -> "Drizzle" to "🌦️"
        56, 57 -> "Freezing drizzle" to "🌧️"
        61, 63, 65 -> "Rain" to "🌧️"
        66, 67 -> "Freezing rain" to "🧊"
        71 -> "Snow" to "🌨️"
        73, 75 -> "Snow" to "❄️"
        77 -> "Snow grains" to "🌨️"
        80, 81, 82 -> "Rain showers" to "🌧️"
        85, 86 -> "Flurries" to "🌨️"
        95, 96, 99 -> "Thunderstorm" to "⛈️"
        else -> "Cloudy" to "☁️"
    }

    fun severity(weatherCode: Int): Int = when (weatherCode) {
        66, 67, 56, 57 -> 80
        71, 73, 75, 77, 85, 86 -> 70
        95, 96, 99 -> 60
        61, 63, 65, 80, 81, 82 -> 50
        51, 53, 55 -> 40
        45, 48 -> 30
        3 -> 20
        2 -> 10
        1 -> 5
        else -> 0
    }

    private fun firstUpcoming(now: LocalDateTime): Pair<LocalDate, ForecastPeriodKind> {
        val today = now.toLocalDate()
        return when (now.hour) {
            in 0..5 -> today to ForecastPeriodKind.MORNING
            in 6..11 -> today to ForecastPeriodKind.AFTERNOON
            in 12..17 -> today to ForecastPeriodKind.EVENING
            else -> today.plusDays(1) to ForecastPeriodKind.MORNING
        }
    }

    private fun nextPeriod(date: LocalDate, period: ForecastPeriodKind): Pair<LocalDate, ForecastPeriodKind> =
        when (period) {
            ForecastPeriodKind.MORNING -> date to ForecastPeriodKind.AFTERNOON
            ForecastPeriodKind.AFTERNOON -> date to ForecastPeriodKind.EVENING
            ForecastPeriodKind.EVENING -> date.plusDays(1) to ForecastPeriodKind.MORNING
        }

    private fun labelFor(
        today: LocalDate,
        date: LocalDate,
        period: ForecastPeriodKind,
        hour: Int,
    ): String {
        val periodName = period.name.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
        return when {
            date == today && hour in 0..5 -> "Today $periodName"
            date == today -> "This $periodName"
            date == today.plusDays(1) -> "Tomorrow $periodName"
            else -> "${date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US)} $periodName"
        }
    }
}
