package ca.keithburke.snowplowroute.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id")
    suspend fun getById(id: String): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(customer: CustomerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(customers: List<CustomerEntity>)

    @Query("DELETE FROM customers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM customers")
    suspend fun deleteAll()
}

@Dao
interface DailyRouteStopDao {
    @Query("SELECT * FROM daily_route_stops WHERE date = :date ORDER BY sortOrder ASC")
    fun observeForDate(date: String): Flow<List<DailyRouteStopEntity>>

    @Query("SELECT * FROM daily_route_stops WHERE date = :date ORDER BY sortOrder ASC")
    suspend fun getForDate(date: String): List<DailyRouteStopEntity>

    @Query("SELECT * FROM daily_route_stops")
    suspend fun getAll(): List<DailyRouteStopEntity>

    @Query("SELECT * FROM daily_route_stops WHERE date = :date AND customerId = :customerId")
    suspend fun get(date: String, customerId: String): DailyRouteStopEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stop: DailyRouteStopEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(stops: List<DailyRouteStopEntity>)

    @Update
    suspend fun update(stop: DailyRouteStopEntity)

    @Query("DELETE FROM daily_route_stops WHERE date = :date AND customerId = :customerId")
    suspend fun delete(date: String, customerId: String)

    @Query("DELETE FROM daily_route_stops")
    suspend fun deleteAll()

    @Query("UPDATE daily_route_stops SET completed = 0 WHERE date = :date")
    suspend fun clearChecks(date: String)

    @Query("UPDATE daily_route_stops SET photoPath = NULL WHERE date = :date")
    suspend fun clearPhotoPaths(date: String)

    @Query("SELECT photoPath FROM daily_route_stops WHERE customerId = :customerId AND photoPath IS NOT NULL")
    suspend fun photoPathsForCustomer(customerId: String): List<String>
}

@Dao
interface DayReportDao {
    @Query("SELECT * FROM day_reports WHERE date = :date")
    fun observe(date: String): Flow<DayReportEntity?>

    @Query("SELECT * FROM day_reports WHERE date = :date")
    suspend fun get(date: String): DayReportEntity?

    @Query("SELECT * FROM day_reports ORDER BY date ASC")
    suspend fun getAll(): List<DayReportEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(report: DayReportEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(reports: List<DayReportEntity>)

    @Query("DELETE FROM day_reports")
    suspend fun deleteAll()
}

@Dao
interface SnowfallCacheDao {
    @Query("SELECT * FROM snowfall_cache WHERE climateIdentifier = :climateIdentifier AND date = :date")
    suspend fun get(climateIdentifier: String, date: String): SnowfallCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SnowfallCacheEntity)

    @Query("DELETE FROM snowfall_cache")
    suspend fun deleteAll()
}

@Dao
interface SnowfallClimatologyDao {
    @Query("SELECT * FROM snowfall_climatology WHERE climateIdentifier = :climateIdentifier AND monthDay = :monthDay")
    suspend fun get(climateIdentifier: String, monthDay: String): SnowfallClimatologyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SnowfallClimatologyEntity)

    @Query("DELETE FROM snowfall_climatology")
    suspend fun deleteAll()
}

@Dao
interface PropertyStationDao {
    @Query("SELECT * FROM property_stations WHERE locationKey = :locationKey")
    suspend fun get(locationKey: String): PropertyStationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PropertyStationEntity)

    @Query("DELETE FROM property_stations WHERE locationKey = :locationKey")
    suspend fun delete(locationKey: String)

    @Query("DELETE FROM property_stations")
    suspend fun deleteAll()
}
