package ca.keithburke.snowplowroute.domain

data class Customer(
    val id: String,
    val name: String,
    val address: String = "",
    val phone: String = "",
    val plowCost: Double = 0.0,
    val saltCost: Double = 0.0,
    val notes: String = "",
)

data class DailyRouteStop(
    val date: String,
    val customerId: String,
    val sortOrder: Int,
    val completed: Boolean = false,
    val plowCount: Int = 1,
    val saltCount: Int = 0,
    val photoPath: String? = null,
)

data class DayReport(
    val date: String,
    val reportText: String,
    val totalAmount: Double,
    val createdAt: Long,
)

data class RouteStopUi(
    val stop: DailyRouteStop,
    val customer: Customer?,
) {
    val customerName: String get() = customer?.name ?: "Unknown customer"
    val address: String get() = customer?.address.orEmpty()
    val phone: String get() = customer?.phone.orEmpty()
    val notes: String get() = customer?.notes.orEmpty()
    val plowCost: Double get() = customer?.plowCost ?: 0.0
    val saltCost: Double get() = customer?.saltCost ?: 0.0
    val plowLine: Double get() = RouteCalculator.lineAmount(plowCost, stop.plowCount)
    val saltLine: Double get() = RouteCalculator.lineAmount(saltCost, stop.saltCount)
    val lineTotal: Double get() = RouteCalculator.lineTotal(plowCost, stop.plowCount, saltCost, stop.saltCount)
}

data class CustomerFormState(
    val name: String = "",
    val address: String = "",
    val phone: String = "",
    val plowCost: String = "",
    val saltCost: String = "",
    val notes: String = "",
)

enum class AppTab { Customers, DailyRoute, Snowfall }

enum class SnowUnit { CM, INCH }

data class HourlySnowPoint(
    val hour: Int,
    val hourlyCm: Double,
    val cumulativeCm: Double,
)

data class SnowDayObservation(
    val locationKey: String,
    val date: String,
    val dailySnowCm: Double?,
    val hourlySnowCm: List<Double>,
    val hourlyAvailable: Boolean,
    val source: String,
    val stationName: String? = null,
    val climateIdentifier: String? = null,
)

data class SnowClimatology(
    val locationKey: String,
    val monthDay: String,
    val meanCm: Double,
    val minCm: Double?,
    val maxCm: Double?,
    val sampleYears: Int,
    val source: String,
)

data class SnowfallComparison(
    val selectedDate: String,
    val locationLabel: String,
    val stationName: String,
    val climateIdentifier: String,
    val thisYear: SnowDayObservation?,
    val lastYear: SnowDayObservation?,
    val climatology: SnowClimatology?,
    val hourlyCumulative: List<HourlySnowPoint>,
    val hourlyAvailable: Boolean,
    val hourlyNote: String?,
    val sourceLabel: String,
    val fromCache: Boolean,
)

data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
    val countryCode: String? = null,
    val label: String = "",
)

data class ClimateStation(
    val climateIdentifier: String,
    val stationName: String,
    val latitude: Double,
    val longitude: Double,
    val dailyLastDate: String?,
    val hasHourlyData: Boolean,
    val country: String? = "CAN",
)
