package ca.keithburke.snowplowroute.data.weather

import ca.keithburke.snowplowroute.data.db.AppDatabase
import ca.keithburke.snowplowroute.data.db.PropertyStationEntity
import ca.keithburke.snowplowroute.data.db.SnowfallCacheEntity
import ca.keithburke.snowplowroute.data.db.SnowfallClimatologyEntity
import ca.keithburke.snowplowroute.domain.ClimateStation
import ca.keithburke.snowplowroute.domain.DateFormats
import ca.keithburke.snowplowroute.domain.GeoPoint
import ca.keithburke.snowplowroute.domain.ServiceArea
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
        val areaKey = ServiceArea.locationKey(location)
        val station = stationDao.get(areaKey) ?: return null
        return cacheDao.get(ServiceArea.stationCacheKey(station.climateIdentifier), date)?.dailySnowCm
    }

    suspend fun loadComparison(
        location: String,
        date: String,
        forceRefresh: Boolean = false,
    ): SnowfallComparison {
        val trimmed = ServiceArea.normalize(location)
        val areaKey = ServiceArea.locationKey(trimmed)
        val lastYearDate = DateFormats.sameDateLastYear(date)
        val monthDay = DateFormats.monthDay(date)
        val station = resolveStation(trimmed, areaKey, forceRefresh)
        val stationKey = ServiceArea.stationCacheKey(station.climateIdentifier)

        val cachedThis = cacheDao.get(stationKey, date)
        val cachedLast = cacheDao.get(stationKey, lastYearDate)
        val cachedClimo = climatologyDao.get(stationKey, monthDay)
        val today = DateFormats.today()
        val cacheFresh = !forceRefresh &&
            cachedThis != null &&
            cachedLast != null &&
            cachedClimo != null &&
            cachedThis.source == SOURCE &&
            cachedLast.source == SOURCE &&
            (cachedThis.permanent || date != today)

        if (cacheFresh) {
            return comparisonFromCache(date, trimmed, station, cachedThis!!, cachedLast!!, cachedClimo!!)
        }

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
        val (ecccThisYear, ecccLastYear, priorSnow) = GeoMetParser.sameDateComparison(dailyRecords, date)
        val climatologyMean = SnowfallMath.climatologyAverage(priorSnow)
        val meteoThis = loadOpenMeteoDay(station.propertyLatitude, station.propertyLongitude, date)
        val meteoLast = loadOpenMeteoDay(station.propertyLatitude, station.propertyLongitude, lastYearDate)
        val thisYearSnow = ecccThisYear ?: meteoThis?.dailySnowCm
        val lastYearSnow = ecccLastYear ?: meteoLast?.dailySnowCm

        val thisHourly = loadHourly(station, date, thisYearSnow, meteoThis)
        val lastHourly = loadHourly(station, lastYearDate, lastYearSnow, meteoLast)

        val thisEntity = SnowfallCacheEntity(
            climateIdentifier = stationKey,
            date = date,
            dailySnowCm = thisYearSnow,
            hourlySnowCmJson = json.encodeToString(thisHourly.hourlyCm),
            hourlyAvailable = thisHourly.available,
            source = SOURCE,
            stationName = station.stationName,
            fetchedAt = System.currentTimeMillis(),
            permanent = date < today,
        )
        val lastEntity = SnowfallCacheEntity(
            climateIdentifier = stationKey,
            date = lastYearDate,
            dailySnowCm = lastYearSnow,
            hourlySnowCmJson = json.encodeToString(lastHourly.hourlyCm),
            hourlyAvailable = lastHourly.available,
            source = SOURCE,
            stationName = station.stationName,
            fetchedAt = System.currentTimeMillis(),
            permanent = true,
        )
        cacheDao.upsert(thisEntity)
        cacheDao.upsert(lastEntity)

        val climoEntity = if (climatologyMean != null) {
            SnowfallClimatologyEntity(
                climateIdentifier = stationKey,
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
            hourlyCumulative = SnowfallMath.hourlyPoints(thisHourly.hourlyCm),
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
            ?: ServiceArea.knownPoint(location)
            ?: throw IllegalStateException("Could not find \"$location\". Try a Canadian town or city name.")
        if (!CanadaLocation.isCanadian(point.countryCode, point.latitude, point.longitude)) {
            throw CanadianLocationException()
        }
        val station = findNearestStation(point)
            ?: defaultStationIfNeeded(location, point)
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

    private fun defaultStationIfNeeded(location: String, point: GeoPoint): ClimateStation? {
        if (!ServiceArea.isDefaultArea(location) &&
            (point.latitude != ServiceArea.DEFAULT_LATITUDE || point.longitude != ServiceArea.DEFAULT_LONGITUDE)
        ) {
            return null
        }
        return ClimateStation(
            climateIdentifier = ServiceArea.DEFAULT_CLIMATE_IDENTIFIER,
            stationName = ServiceArea.DEFAULT_STATION_NAME,
            latitude = ServiceArea.DEFAULT_LATITUDE,
            longitude = ServiceArea.DEFAULT_LONGITUDE,
            dailyLastDate = LocalDate.now().toString(),
            hasHourlyData = true,
            country = "CAN",
        )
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
            val stations = runCatching { GeoMetParser.parseStations(http.get(url)) }.getOrDefault(emptyList())
            StationSelector.nearestActive(point, stations, today)?.let { return it }
        }
        return null
    }

    private fun loadOpenMeteoDay(latitude: Double, longitude: Double, date: String): OpenMeteoDaySnow? =
        runCatching {
            OpenMeteoSnow.parseDay(http.get(OpenMeteoSnow.url(latitude, longitude, date)), date)
        }.getOrNull()

    private fun loadHourly(
        station: PropertyStationEntity,
        date: String,
        dailySnowCm: Double?,
        meteo: OpenMeteoDaySnow?,
    ): ca.keithburke.snowplowroute.domain.HourlySnowEstimate {
        if (meteo != null && meteo.hourlySnowCm.any { it > 0.0 }) {
            return SnowfallMath.scaleHourlyToDaily(meteo.hourlySnowCm, dailySnowCm)
        }
        val parsed = DateFormats.parse(date)
        val url = buildString {
            append("https://api.weather.gc.ca/collections/climate-hourly/items?")
            append("CLIMATE_IDENTIFIER=").append(WeatherHttpClient.encodeQuery(station.climateIdentifier))
            append("&LOCAL_YEAR=").append(parsed.year)
            append("&LOCAL_MONTH=").append(parsed.monthValue)
            append("&LOCAL_DAY=").append(parsed.dayOfMonth)
            append("&f=json&limit=24")
            append("&properties=LOCAL_HOUR,TEMP,PRECIP_AMOUNT,WEATHER_ENG_DESC")
        }
        val samples = runCatching { GeoMetParser.parseHourly(http.get(url)) }.getOrDefault(emptyList())
        val estimated = SnowfallMath.estimateHourlySnow(samples, dailySnowCm)
        if (estimated.available) return estimated
        if (meteo != null && (dailySnowCm == null || dailySnowCm <= 0.0)) {
            return SnowfallMath.scaleHourlyToDaily(meteo.hourlySnowCm, dailySnowCm)
        }
        return estimated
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
            hourlyCumulative = SnowfallMath.hourlyPoints(hourly),
            hourlyAvailable = thisYear.hourlyAvailable,
            hourlyNote = if (thisYear.hourlyAvailable) null else SnowfallMath.HOURLY_UNAVAILABLE,
            sourceLabel = SnowfallMath.ECCC_ATTRIBUTION,
            fromCache = true,
        )
    }

    private fun SnowfallCacheEntity.toObservation() = SnowDayObservation(
        climateIdentifier = climateIdentifier,
        date = date,
        dailySnowCm = dailySnowCm,
        hourlySnowCm = hourlyList(),
        hourlyAvailable = hourlyAvailable,
        source = source,
        stationName = stationName,
    )

    private fun SnowfallCacheEntity.hourlyList(): List<Double> =
        runCatching { json.decodeFromString<List<Double>>(hourlySnowCmJson) }
            .getOrDefault(emptyList())
            .let { SnowfallMath.normalizeHourly(it) }

    private fun SnowfallClimatologyEntity.toDomain() = SnowClimatology(
        climateIdentifier = climateIdentifier,
        monthDay = monthDay,
        meanCm = meanCm,
        minCm = minCm,
        maxCm = maxCm,
        sampleYears = sampleYears,
        source = source,
    )

    companion object {
        const val SOURCE = "eccc-openmeteo-v2"
    }
}
