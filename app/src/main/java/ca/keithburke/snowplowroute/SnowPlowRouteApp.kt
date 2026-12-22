package ca.keithburke.snowplowroute

import android.app.Application
import ca.keithburke.snowplowroute.data.SnowPlowRepository
import ca.keithburke.snowplowroute.data.auth.BiometricAuthManager
import ca.keithburke.snowplowroute.data.cloud.SupabaseAuthClient
import ca.keithburke.snowplowroute.data.cloud.SupabaseHttp
import ca.keithburke.snowplowroute.data.cloud.SupabaseSessionStore
import ca.keithburke.snowplowroute.data.cloud.SupabaseSyncRepository
import ca.keithburke.snowplowroute.data.db.AppDatabase
import ca.keithburke.snowplowroute.data.photo.PhotoStorage
import ca.keithburke.snowplowroute.data.weather.AndroidLocationResolver
import ca.keithburke.snowplowroute.data.weather.CityForecastRepository
import ca.keithburke.snowplowroute.data.weather.GeoMetSnowfallRepository
import ca.keithburke.snowplowroute.data.weather.WeatherSettingsStore

class SnowPlowRouteApp : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var photoStorage: PhotoStorage
        private set
    lateinit var repository: SnowPlowRepository
        private set
    lateinit var weatherSettings: WeatherSettingsStore
        private set
    lateinit var snowfallRepository: GeoMetSnowfallRepository
        private set
    lateinit var forecastRepository: CityForecastRepository
        private set
    lateinit var sessionStore: SupabaseSessionStore
        private set
    lateinit var syncRepository: SupabaseSyncRepository
        private set
    lateinit var biometricAuth: BiometricAuthManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.create(this)
        photoStorage = PhotoStorage(this)
        repository = SnowPlowRepository(database, photoStorage)
        weatherSettings = WeatherSettingsStore(this)
        val locationResolver = AndroidLocationResolver(this)
        snowfallRepository = GeoMetSnowfallRepository(
            database = database,
            locationResolver = locationResolver,
        )
        forecastRepository = CityForecastRepository(locationResolver)
        sessionStore = SupabaseSessionStore(this)
        biometricAuth = BiometricAuthManager(this)
        val http = SupabaseHttp()
        syncRepository = SupabaseSyncRepository(
            database = database,
            weatherSettings = weatherSettings,
            auth = SupabaseAuthClient(http, sessionStore),
            sessionStore = sessionStore,
            biometricAuth = biometricAuth,
            http = http,
        )
    }
}
