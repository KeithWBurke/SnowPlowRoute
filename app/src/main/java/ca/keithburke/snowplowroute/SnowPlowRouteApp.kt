package ca.keithburke.snowplowroute

import android.app.Application
import ca.keithburke.snowplowroute.data.SnowPlowRepository
import ca.keithburke.snowplowroute.data.db.AppDatabase
import ca.keithburke.snowplowroute.data.photo.PhotoStorage
import ca.keithburke.snowplowroute.data.weather.AndroidLocationResolver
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

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.create(this)
        photoStorage = PhotoStorage(this)
        repository = SnowPlowRepository(database, photoStorage)
        weatherSettings = WeatherSettingsStore(this)
        snowfallRepository = GeoMetSnowfallRepository(
            database = database,
            locationResolver = AndroidLocationResolver(this),
        )
    }
}
