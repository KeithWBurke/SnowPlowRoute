package ca.keithburke.snowplowroute.data.weather

import ca.keithburke.snowplowroute.domain.CityForecast
import ca.keithburke.snowplowroute.domain.ServiceArea
import java.time.LocalDateTime

class CityForecastRepository(
    private val locationResolver: LocationResolver,
    private val http: WeatherHttpClient = WeatherHttpClient(),
) {
    fun load(city: String, now: LocalDateTime = LocalDateTime.now()): CityForecast {
        val label = ServiceArea.normalize(city)
        val point = locationResolver.resolve(label)
            ?: ServiceArea.knownPoint(label)
            ?: throw IllegalStateException("Could not find coordinates for \"$label\".")
        val url = buildString {
            append("https://api.open-meteo.com/v1/forecast?")
            append("latitude=").append(point.latitude)
            append("&longitude=").append(point.longitude)
            append("&current=temperature_2m,apparent_temperature,weather_code")
            append("&hourly=temperature_2m,apparent_temperature,precipitation_probability,snowfall,weather_code")
            append("&timezone=auto&forecast_days=3")
        }
        return OpenMeteoParser.parse(http.get(url), label, now)
    }
}
