package ca.keithburke.snowplowroute.data

import android.util.Base64
import ca.keithburke.snowplowroute.data.backup.BackupCustomer
import ca.keithburke.snowplowroute.data.backup.BackupReport
import ca.keithburke.snowplowroute.data.backup.BackupSnapshot
import ca.keithburke.snowplowroute.data.backup.BackupStop
import ca.keithburke.snowplowroute.data.db.AppDatabase
import ca.keithburke.snowplowroute.data.db.CustomerEntity
import ca.keithburke.snowplowroute.data.db.DailyRouteStopEntity
import ca.keithburke.snowplowroute.data.db.DayReportEntity
import ca.keithburke.snowplowroute.data.photo.PhotoStorage
import ca.keithburke.snowplowroute.domain.Customer
import ca.keithburke.snowplowroute.domain.DailyRouteStop
import ca.keithburke.snowplowroute.domain.DayReport
import ca.keithburke.snowplowroute.domain.DayReportGenerator
import ca.keithburke.snowplowroute.domain.RouteCalculator
import ca.keithburke.snowplowroute.domain.RouteStopUi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

class SnowPlowRepository(
    private val database: AppDatabase,
    private val photoStorage: PhotoStorage,
) {
    private val customers = database.customerDao()
    private val stops = database.dailyRouteStopDao()
    private val reports = database.dayReportDao()

    fun observeCustomers(): Flow<List<Customer>> =
        customers.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeRoute(date: String): Flow<List<RouteStopUi>> =
        combine(stops.observeForDate(date), customers.observeAll()) { dayStops, allCustomers ->
            val byId = allCustomers.associateBy { it.id }
            dayStops.map { stop ->
                RouteStopUi(stop.toDomain(), byId[stop.customerId]?.toDomain())
            }
        }

    fun observeReport(date: String): Flow<DayReport?> =
        reports.observe(date).map { it?.toDomain() }

    suspend fun saveCustomer(customer: Customer) {
        customers.upsert(CustomerEntity.fromDomain(customer))
    }

    suspend fun createCustomer(
        name: String,
        address: String,
        phone: String,
        plowCost: Double,
        saltCost: Double,
        notes: String,
    ): Customer {
        val customer = Customer(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            address = address.trim(),
            phone = phone.trim(),
            plowCost = plowCost,
            saltCost = saltCost,
            notes = notes.trim(),
        )
        saveCustomer(customer)
        return customer
    }

    suspend fun deleteCustomer(id: String) {
        stops.photoPathsForCustomer(id).forEach { photoStorage.delete(it) }
        customers.deleteById(id)
    }

    suspend fun loadCustomersOntoRoute(date: String, customerIds: List<String>) {
        val existing = stops.getForDate(date)
        val existingIds = existing.map { it.customerId }.toSet()
        var nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        customerIds.distinct().filterNot { it in existingIds }.forEach { customerId ->
            if (customers.getById(customerId) != null) {
                stops.upsert(
                    DailyRouteStopEntity(
                        date = date,
                        customerId = customerId,
                        sortOrder = nextOrder++,
                        completed = false,
                        plowCount = 1,
                        saltCount = 0,
                        photoPath = null,
                    ),
                )
            }
        }
    }

    suspend fun updateStop(stop: DailyRouteStop) {
        stops.upsert(
            DailyRouteStopEntity.fromDomain(
                stop.copy(
                    plowCount = RouteCalculator.clampCount(stop.plowCount),
                    saltCount = RouteCalculator.clampCount(stop.saltCount),
                ),
            ),
        )
    }

    suspend fun moveStop(date: String, customerId: String, direction: Int) {
        val dayStops = stops.getForDate(date).sortedBy { it.sortOrder }.toMutableList()
        val index = dayStops.indexOfFirst { it.customerId == customerId }
        val target = index + direction
        if (index < 0 || target !in dayStops.indices) return
        val current = dayStops[index]
        dayStops[index] = dayStops[target]
        dayStops[target] = current
        dayStops.forEachIndexed { order, stop ->
            stops.upsert(stop.copy(sortOrder = order))
        }
    }

    suspend fun removeStop(date: String, customerId: String) {
        val existing = stops.get(date, customerId)
        photoStorage.delete(existing?.photoPath)
        stops.delete(date, customerId)
        stops.getForDate(date).sortedBy { it.sortOrder }.forEachIndexed { order, stop ->
            if (stop.sortOrder != order) stops.upsert(stop.copy(sortOrder = order))
        }
    }

    suspend fun attachPhoto(date: String, customerId: String, photoPath: String) {
        val existing = stops.get(date, customerId) ?: return
        if (existing.photoPath != photoPath) {
            photoStorage.delete(existing.photoPath)
        }
        stops.upsert(existing.copy(photoPath = photoPath))
    }

    suspend fun completeDay(date: String): DayReport {
        val route = routeSnapshot(date)
        val generated = DayReportGenerator.generate(date, route)
        val report = DayReport(
            date = date,
            reportText = generated.text,
            totalAmount = generated.totalAmount,
            createdAt = System.currentTimeMillis(),
        )
        reports.upsert(DayReportEntity.fromDomain(report))
        return report
    }

    suspend fun deletePhotosForDay(date: String) {
        stops.getForDate(date).forEach { photoStorage.delete(it.photoPath) }
        stops.clearPhotoPaths(date)
    }

    suspend fun clearDayChecks(date: String) {
        stops.clearChecks(date)
    }

    suspend fun exportBackupJson(): String {
        val snapshot = BackupSnapshot(
            customers = customers.getAll().map {
                BackupCustomer(it.id, it.name, it.address, it.phone, it.plowCost, it.saltCost, it.notes)
            },
            routes = stops.getAll().groupBy { it.date }.mapValues { (_, dayStops) ->
                dayStops.sortedBy { it.sortOrder }.map { stop ->
                    BackupStop(
                        customerId = stop.customerId,
                        sortOrder = stop.sortOrder,
                        completed = stop.completed,
                        plowCount = stop.plowCount,
                        saltCount = stop.saltCount,
                        photoDataUrl = photoStorage.readBytes(stop.photoPath)?.let { bytes ->
                            "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                        },
                    )
                }
            },
            reports = reports.getAll().map {
                BackupReport(it.date, it.reportText, it.totalAmount, it.createdAt)
            },
        )
        return ca.keithburke.snowplowroute.data.backup.BackupCodec.encode(snapshot)
    }

    suspend fun importBackup(snapshot: BackupSnapshot) {
        stops.getAll().forEach { photoStorage.delete(it.photoPath) }
        reports.deleteAll()
        stops.deleteAll()
        customers.deleteAll()

        customers.upsertAll(
            snapshot.customers.map {
                CustomerEntity(it.id, it.name, it.address, it.phone, it.plowCost, it.saltCost, it.notes)
            },
        )
        val knownIds = snapshot.customers.map { it.id }.toSet()
        snapshot.routes.forEach { (date, dayStops) ->
            dayStops.forEachIndexed { index, stop ->
                if (stop.customerId !in knownIds) return@forEachIndexed
                val photoPath = decodePhoto(stop.photoDataUrl, date, stop.customerId)
                stops.upsert(
                    DailyRouteStopEntity(
                        date = date,
                        customerId = stop.customerId,
                        sortOrder = stop.sortOrder.takeIf { it >= 0 } ?: index,
                        completed = stop.completed,
                        plowCount = RouteCalculator.clampCount(stop.plowCount),
                        saltCount = RouteCalculator.clampCount(stop.saltCount),
                        photoPath = photoPath,
                    ),
                )
            }
        }
        reports.upsertAll(
            snapshot.reports.map {
                DayReportEntity(it.date, it.reportText, it.totalAmount, it.createdAt)
            },
        )
    }

    suspend fun routeSnapshot(date: String): List<RouteStopUi> {
        val dayStops = stops.getForDate(date)
        return dayStops.map { stop ->
            RouteStopUi(stop.toDomain(), customers.getById(stop.customerId)?.toDomain())
        }
    }

    private fun decodePhoto(dataUrl: String?, date: String, customerId: String): String? {
        if (dataUrl.isNullOrBlank()) return null
        return try {
            val payload = dataUrl.substringAfter("base64,", dataUrl)
            val bytes = Base64.decode(payload, Base64.DEFAULT)
            if (bytes.isEmpty()) null else photoStorage.saveJpegBytes(bytes, date, customerId)
        } catch (_: Exception) {
            null
        }
    }
}
