package ca.keithburke.snowplowroute.domain

import java.util.Locale

data class CityOption(
    val label: String,
    val latitude: Double,
    val longitude: Double,
    val aliases: List<String> = emptyList(),
) {
    fun toPoint() = GeoPoint(
        latitude = latitude,
        longitude = longitude,
        countryCode = "CA",
        label = label,
    )
}

object ServiceArea {
    const val DEFAULT_LABEL = "Trenton, ON"
    const val DEFAULT_STATION_NAME = "TRENTON A"
    const val DEFAULT_CLIMATE_IDENTIFIER = "6158875"
    const val DEFAULT_LATITUDE = 44.1189
    const val DEFAULT_LONGITUDE = -77.5281
    const val OTHER_CITY_LABEL = "Other Canadian city…"

    val POPULAR_CITIES: List<CityOption> = listOf(
        CityOption(DEFAULT_LABEL, DEFAULT_LATITUDE, DEFAULT_LONGITUDE, listOf("Trenton", "Trenton, Ontario", "Trenton Ontario", "Trenton, ON, Canada")),
        CityOption("Belleville, ON", 44.1628, -77.3832, listOf("Belleville", "Belleville, Ontario")),
        CityOption("Brighton, ON", 44.1222, -77.7642, listOf("Brighton", "Brighton, Ontario")),
        CityOption("Cobourg, ON", 43.9593, -78.1677, listOf("Cobourg", "Cobourg, Ontario")),
        CityOption("Kingston, ON", 44.2312, -76.4860, listOf("Kingston", "Kingston, Ontario")),
        CityOption("Peterborough, ON", 44.3091, -78.3197, listOf("Peterborough", "Peterborough, Ontario")),
        CityOption("Oshawa, ON", 43.8971, -78.8658, listOf("Oshawa", "Oshawa, Ontario")),
        CityOption("Ottawa, ON", 45.4215, -75.6972, listOf("Ottawa", "Ottawa, Ontario")),
        CityOption("Toronto, ON", 43.6532, -79.3832, listOf("Toronto", "Toronto, Ontario")),
        CityOption("Montreal, QC", 45.5019, -73.5674, listOf("Montreal", "Montréal", "Montreal, Quebec", "Montréal, QC")),
        CityOption("Picton, ON", 44.0084, -77.1394, listOf("Picton", "Picton, Ontario")),
        CityOption("Napanee, ON", 44.2501, -76.9494, listOf("Napanee", "Greater Napanee")),
        CityOption("Bowmanville, ON", 43.9126, -78.6880, listOf("Bowmanville", "Clarington")),
        CityOption("Hamilton, ON", 43.2557, -79.8711, listOf("Hamilton", "Hamilton, Ontario")),
        CityOption("London, ON", 42.9849, -81.2453, listOf("London", "London, Ontario")),
        CityOption("Quebec City, QC", 46.8139, -71.2080, listOf("Quebec", "Québec", "Quebec City", "Québec City")),
        CityOption("Winnipeg, MB", 49.8951, -97.1384, listOf("Winnipeg", "Winnipeg, Manitoba")),
        CityOption("Calgary, AB", 51.0447, -114.0719, listOf("Calgary", "Calgary, Alberta")),
        CityOption("Vancouver, BC", 49.2827, -123.1207, listOf("Vancouver", "Vancouver, British Columbia")),
    )

    fun normalize(label: String?): String {
        val trimmed = label?.trim().orEmpty()
        if (trimmed.isBlank()) return DEFAULT_LABEL
        return matchPopularCity(trimmed)?.label ?: trimmed
    }

    fun locationKey(label: String?): String = SnowfallMath.locationKey(normalize(label))

    fun stationCacheKey(climateIdentifier: String): String =
        climateIdentifier.trim().uppercase(Locale.US)

    fun isDefaultArea(label: String?): Boolean =
        matchPopularCity(label)?.label == DEFAULT_LABEL || SnowfallMath.locationKey(label.orEmpty()) in defaultKeys()

    fun matchPopularCity(label: String?): CityOption? {
        val key = SnowfallMath.locationKey(label.orEmpty())
        if (key.isBlank()) return POPULAR_CITIES.first()
        return POPULAR_CITIES.firstOrNull { city ->
            SnowfallMath.locationKey(city.label) == key ||
                city.aliases.any { SnowfallMath.locationKey(it) == key }
        }
    }

    fun knownPoint(label: String?): GeoPoint? = matchPopularCity(label)?.toPoint()
        ?: if (isDefaultArea(label)) defaultPoint() else null

    fun defaultPoint() = GeoPoint(
        latitude = DEFAULT_LATITUDE,
        longitude = DEFAULT_LONGITUDE,
        countryCode = "CA",
        label = DEFAULT_LABEL,
    )

    fun filterCities(query: String): List<CityOption> {
        val key = SnowfallMath.locationKey(query)
        if (key.isBlank()) return POPULAR_CITIES
        return POPULAR_CITIES.filter { city ->
            SnowfallMath.locationKey(city.label).contains(key) ||
                city.aliases.any { SnowfallMath.locationKey(it).contains(key) }
        }
    }

    private fun defaultKeys(): Set<String> {
        val trenton = POPULAR_CITIES.first()
        return (listOf(trenton.label) + trenton.aliases).map { SnowfallMath.locationKey(it) }.toSet()
    }
}
