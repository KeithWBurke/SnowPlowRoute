package ca.keithburke.snowplowroute.data.weather

import ca.keithburke.snowplowroute.data.db.AppDatabase
import ca.keithburke.snowplowroute.data.db.PropertyStationEntity
import ca.keithburke.snowplowroute.data.db.SnowfallCacheEntity
import ca.keithburke.snowplowroute.data.db.SnowfallClimatologyEntity
import ca.keithburke.snowplowroute.domain.ClimateStation
import ca.keithburke.snowplowroute.domain.DateFormats
import ca.keithburke.snowplowroute.domain.GeoPoint
import ca.keithburke.snowplowroute.domain.SnowClimatology
import ca.keithburke.snowplowroute.domain.SnowDayObservation
import ca.keithburke.snowplowroute.domain.SnowfallComparison
import ca.keithburke.snowplowroute.domain.SnowfallMath
import ca.keithburke.snowplowroute.domain.StationSelector
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

class CanadianLocationException(message: String = SnowfallMath.CANADA_ONLY_NOTICE) : Exception(message)

class GeoMetSnowfallRepository(
    private val database: AppDatabase,
    private val locationResolver: LocationResolver,
    private val http: WeatherHttpClient = WeatherHttpClient(),
) {
    private val cacheDao = database.snowfallCacheDao()
    private val climatologyDao = database.snowfallClimatologyDao()
    private val stationDao = database.propertyStationDao()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun peekCachedDaily(location: String, date: String): Double? {
        val key = SnowfallMath.locationKey(location)
        if (key.isBlank()) return null
        return cacheDao.get(key, date)?.dailySnowCm
    }

    suspend fun loadComparison(
        location: String,
        date: String,
        forceRefresh: Boolean = false,
    ): SnowfallComparison {
        val trimmed = location.trim()
        require(trimmed.isNotEmpty()) { "Enter a property address or location override." }
        val locationKey = SnowfallMath.locationKey(trimmed)
        val lastYearDate = DateFormats.sameDateLastYear(date)
        val monthDay = DateFormats.monthDay(date)

        val cachedThis = cacheDao.get(locationKey, date)
        val cachedLast = cacheDao.get(locationKey, lastYearDate)
        val cachedClimo = climatologyDao.get(locationKey, monthDay)
        val cachedStation = stationDao.get(locationKey)
        val today = DateFormats.today()
        val cacheFresh = !forceRefresh &&
            cachedThis != null &&
            cachedLast != null &&
            cachedClimo != null &&
            cachedStation != null &&
            (cachedThis.permanent || date != today)

        if (cacheFresh) {
            return comparisonFromCache(date, trimmed, cachedStation!!, cachedThis!!, cachedLast!!, cachedClimo!!)
        }

        val station = resolveStation(trimmed, locationKey, forceRefresh)
        val parsed = DateFormats.parse(date)
        val dailyUrl = buildString {
            append("https://api.weather.gc.ca/collections/climate-daily/items?")
            append("CLIMATE_IDENTIFIER=").append(WeatherHttpClient.encodeQuery(station.climateIdentifier))
            append("&LOCAL_MONTH=").append(parsed.monthValue)
            append("&LOCAL_DAY=").append(parsed.dayOfMonth)
            append("&f=json&limit=500")
            append("&properties=LOCAL_YEAR,LOCAL_MONTH,LOCAL_DAY,TOTAL_SNOW,TOTAL_SNOW_FLAG,STATION_NAME,CLIMATE_IDENTIFIER")
        }
        val dailyRecords = GeoMetParser.parseDaily(http.get(dailyUrl))
        val (thisYearSnow, lastYearSnow, priorSnow) = GeoMetParser.sameDateComparison(dailyRecords, date)
        val climatologyMean = SnowfallMath.climatologyAverage(priorSnow)

        val thisHourly = loadHourly(station.climateIdentifier, date, thisYearSnow)
        val lastHourly = loadHourly(station.climateIdentifier, lastYearDate, lastYearSnow)

        val thisEntity = SnowfallCacheEntity(
            locationKey = locationKey,
            date = date,
            dailySnowCm = thisYearSnow,
            hourlySnowCmJson = json.encodeToString(thisHourly.hourlyCm),
            hourlyAvailable = thisHourly.available,
            source = SOURCE,
            stationName = station.stationName,
            climateIdentifier = station.climateIdentifier,
            fetchedAt = System.currentTimeMillis(),
            permanent = date < today,
        )
        val lastEntity = SnowfallCacheEntity(
            locationKey = locationKey,
            date = lastYearDate,
            dailySnowCm = lastYearSnow,
            hourlySnowCmJson = json.encodeToString(lastHourly.hourlyCm),
            hourlyAvailable = lastHourly.available,
            source = SOURCE,
            stationName = station.stationName,
            climateIdentifier = station.climateIdentifier,
            fetchedAt = System.currentTimeMillis(),
            permanent = true,
        )
        cacheDao.upsert(thisEntity)
        cacheDao.upsert(lastEntity)

        val climoEntity = if (climatologyMean != null) {
            SnowfallClimatologyEntity(
                locationKey = locationKey,
                monthDay = monthDay,
                meanCm = climatologyMean,
                minCm = priorSnow.minOrNull(),
                maxCm = priorSnow.maxOrNull(),
                sampleYears = priorSnow.size,
                source = SOURCE,
                fetchedAt = System.currentTimeMillis(),
            ).also { climatologyDao.upsert(it) }
        } else {
            null
        }

        return SnowfallComparison(
            selectedDate = date,
            locationLabel = trimmed,
            stationName = station.stationName,
            climateIdentifier = station.climateIdentifier,
            thisYear = thisEntity.toObservation(),
            lastYear = lastEntity.toObservation(),
            climatology = climoEntity?.toDomain(),
            hourlyCumulative = SnowfallMath.cumulativeHourly(thisHourly.hourlyCm),
            hourlyAvailable = thisHourly.available,
            hourlyNote = thisHourly.note,
            sourceLabel = SnowfallMath.ECCC_ATTRIBUTION,
            fromCache = false,
        )
    }

    private suspend fun resolveStation(
        location: String,
        locationKey: String,
        forceRefresh: Boolean,
    ): PropertyStationEntity {
        if (!forceRefresh) {
            stationDao.get(locationKey)?.let { return it }
        }
        val point = locationResolver.resolve(location)
            ?: throw IllegalStateException("Could not geocode \"$location\". Try a more complete Canadian address.")
        if (!CanadaLocation.isCanadian(point.countryCode, point.latitude, point.longitude)) {
            throw CanadianLocationException()
        }
        val station = findNearestStation(point)
            ?: throw CanadianLocationException()
        val entity = PropertyStationEntity(
            locationKey = locationKey,
            climateIdentifier = station.climateIdentifier,
            stationName = station.stationName,
            propertyLatitude = point.latitude,
            propertyLongitude = point.longitude,
            stationLatitude = station.latitude,
            stationLongitude = station.longitude,
            hasHourlyData = station.hasHourlyData,
            resolvedAddress = point.label.ifBlank { location },
            fetchedAt = System.currentTimeMillis(),
        )
        stationDao.upsert(entity)
        return entity
    }

    private fun findNearestStation(point: GeoPoint): ClimateStation? {
        val today = LocalDate.now().toString()
        val deltas = listOf(0.4 to 0.6, 1.0 to 1.5, 2.5 to 3.5)
        for ((dLat, dLon) in deltas) {
            val bbox = listOf(
                point.longitude - dLon,
                point.latitude - dLat,
                point.longitude + dLon,
                point.latitude + dLat,
            ).joinToString(",")
            val url = "https://api.weather.gc.ca/collections/climate-stations/items?bbox=$bbox&f=json&limit=200"
            val stations = GeoMetParser.parseStations(http.get(url))
            StationSelector.nearestActive(point, stations, today)?.let { return it }
        }
        return null
    }

    private fun loadHourly(
        climateIdentifier: String,
        date: String,
        dailySnowCm: Double?,
    ): ca.keithburke.snowplowroute.domain.HourlySnowEstimate {
        val parsed = DateFormats.parse(date)
        val url = buildString {
            append("https://api.weather.gc.ca/collections/climate-hourly/items?")
            append("CLIMATE_IDENTIFIER=").append(WeatherHttpClient.encodeQuery(climateIdentifier))
            append("&LOCAL_YEAR=").append(parsed.year)
            append("&LOCAL_MONTH=").append(parsed.monthValue)
            append("&LOCAL_DAY=").append(parsed.dayOfMonth)
            append("&f=json&limit=24")
            append("&properties=LOCAL_HOUR,TEMP,PRECIP_AMOUNT,WEATHER_ENG_DESC")
        }
        val samples = runCatching { GeoMetParser.parseHourly(http.get(url)) }.getOrDefault(emptyList())
        return SnowfallMath.estimateHourlySnow(samples, dailySnowCm)
    }

    private fun comparisonFromCache(
        date: String,
        location: String,
        station: PropertyStationEntity,
        thisYear: SnowfallCacheEntity,
        lastYear: SnowfallCacheEntity,
        climatology: SnowfallClimatologyEntity,
    ): SnowfallComparison {
        val hourly = thisYear.hourlyList()
        return SnowfallComparison(
            selectedDate = date,
            locationLabel = location,
            stationName = station.stationName,
            climateIdentifier = station.climateIdentifier,
            thisYear = thisYear.toObservation(),
            lastYear = lastYear.toObservation(),
            climatology = climatology.toDomain(),
            hourlyCumulative = SnowfallMath.cumulativeHourly(hourly),
            hourlyAvailable = thisYear.hourlyAvailable,
            hourlyNote = if (thisYear.hourlyAvailable) null else SnowfallMath.HOURLY_UNAVAILABLE,
            sourceLabel = SnowfallMath.ECCC_ATTRIBUTION,
            fromCache = true,
        )
    }

    private fun SnowfallCacheEntity.toObservation() = SnowDayObservation(
        locationKey = locationKey,
        date = date,
        dailySnowCm = dailySnowCm,
        hourlySnowCm = hourlyList(),
        hourlyAvailable = hourlyAvailable,
        source = source,
        stationName = stationName,
        climateIdentifier = climateIdentifier,
    )

    private fun SnowfallCacheEntity.hourlyList(): List<Double> =
        runCatching { json.decodeFromString<List<Double>>(hourlySnowCmJson) }
            .getOrDefault(emptyList())
            .let { SnowfallMath.normalizeHourly(it) }

    private fun SnowfallClimatologyEntity.toDomain() = SnowClimatology(
        locationKey = locationKey,
        monthDay = monthDay,
        meanCm = meanCm,
        minCm = minCm,
        maxCm = maxCm,
        sampleYears = sampleYears,
        source = source,
    )

    companion object {
        const val SOURCE = "eccc-geomet"
    }
}
