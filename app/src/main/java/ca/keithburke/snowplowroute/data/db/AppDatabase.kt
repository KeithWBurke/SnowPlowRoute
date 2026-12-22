package ca.keithburke.snowplowroute.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CustomerEntity::class,
        DailyRouteStopEntity::class,
        DayReportEntity::class,
        SnowfallCacheEntity::class,
        SnowfallClimatologyEntity::class,
        PropertyStationEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun customerDao(): CustomerDao
    abstract fun dailyRouteStopDao(): DailyRouteStopDao
    abstract fun dayReportDao(): DayReportDao
    abstract fun snowfallCacheDao(): SnowfallCacheDao
    abstract fun snowfallClimatologyDao(): SnowfallClimatologyDao
    abstract fun propertyStationDao(): PropertyStationDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "snow_plow_route.db")
                .fallbackToDestructiveMigration()
                .build()
    }
}
