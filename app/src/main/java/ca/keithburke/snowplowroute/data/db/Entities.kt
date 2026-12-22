package ca.keithburke.snowplowroute.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import ca.keithburke.snowplowroute.domain.Customer
import ca.keithburke.snowplowroute.domain.DailyRouteStop
import ca.keithburke.snowplowroute.domain.DayReport

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String,
    val phone: String,
    val plowCost: Double,
    val saltCost: Double,
    val notes: String,
) {
    fun toDomain() = Customer(id, name, address, phone, plowCost, saltCost, notes)

    companion object {
        fun fromDomain(customer: Customer) = CustomerEntity(
            id = customer.id,
            name = customer.name,
            address = customer.address,
            phone = customer.phone,
            plowCost = customer.plowCost,
            saltCost = customer.saltCost,
            notes = customer.notes,
        )
    }
}

@Entity(
    tableName = "daily_route_stops",
    primaryKeys = ["date", "customerId"],
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("customerId"), Index("date")],
)
data class DailyRouteStopEntity(
    val date: String,
    val customerId: String,
    val sortOrder: Int,
    val completed: Boolean,
    val plowCount: Int,
    val saltCount: Int,
    val photoPath: String?,
) {
    fun toDomain() = DailyRouteStop(date, customerId, sortOrder, completed, plowCount, saltCount, photoPath)

    companion object {
        fun fromDomain(stop: DailyRouteStop) = DailyRouteStopEntity(
            date = stop.date,
            customerId = stop.customerId,
            sortOrder = stop.sortOrder,
            completed = stop.completed,
            plowCount = stop.plowCount,
            saltCount = stop.saltCount,
            photoPath = stop.photoPath,
        )
    }
}

@Entity(tableName = "day_reports")
data class DayReportEntity(
    @PrimaryKey val date: String,
    val reportText: String,
    val totalAmount: Double,
    val createdAt: Long,
) {
    fun toDomain() = DayReport(date, reportText, totalAmount, createdAt)

    companion object {
        fun fromDomain(report: DayReport) = DayReportEntity(
            date = report.date,
            reportText = report.reportText,
            totalAmount = report.totalAmount,
            createdAt = report.createdAt,
        )
    }
}

@Entity(
    tableName = "snowfall_cache",
    primaryKeys = ["locationKey", "date"],
)
data class SnowfallCacheEntity(
    val locationKey: String,
    val date: String,
    val dailySnowCm: Double?,
    val hourlySnowCmJson: String,
    val hourlyAvailable: Boolean,
    val source: String,
    val stationName: String?,
    val climateIdentifier: String?,
    val fetchedAt: Long,
    val permanent: Boolean,
)

@Entity(
    tableName = "snowfall_climatology",
    primaryKeys = ["locationKey", "monthDay"],
)
data class SnowfallClimatologyEntity(
    val locationKey: String,
    val monthDay: String,
    val meanCm: Double,
    val minCm: Double?,
    val maxCm: Double?,
    val sampleYears: Int,
    val source: String,
    val fetchedAt: Long,
)

@Entity(tableName = "property_stations")
data class PropertyStationEntity(
    @PrimaryKey val locationKey: String,
    val climateIdentifier: String,
    val stationName: String,
    val propertyLatitude: Double,
    val propertyLongitude: Double,
    val stationLatitude: Double,
    val stationLongitude: Double,
    val hasHourlyData: Boolean,
    val resolvedAddress: String?,
    val fetchedAt: Long,
)
