package ca.keithburke.snowplowroute.data.cloud

import ca.keithburke.snowplowroute.data.db.CustomerEntity
import ca.keithburke.snowplowroute.data.db.DailyRouteStopEntity
import ca.keithburke.snowplowroute.data.db.DayReportEntity
import java.time.Instant

object SyncMerge {
    fun mergeCustomers(
        local: List<CustomerEntity>,
        remote: List<RemoteCustomer>,
    ): List<CustomerEntity> {
        val merged = local.associateBy { it.id }.toMutableMap()
        remote.forEach { row ->
            merged[row.id] = CustomerEntity(
                id = row.id,
                name = row.name,
                address = row.address,
                phone = row.phone,
                plowCost = row.plowCost,
                saltCost = row.saltCost,
                notes = row.notes,
            )
        }
        return merged.values.sortedBy { it.name.lowercase() }
    }

    fun mergeStops(
        local: List<DailyRouteStopEntity>,
        remote: List<RemoteRouteEntry>,
    ): List<DailyRouteStopEntity> {
        val merged = local.associateBy { it.date to it.customerId }.toMutableMap()
        remote.forEach { row ->
            if (row.routeDate.isBlank() || row.customerId.isBlank()) return@forEach
            val key = row.routeDate to row.customerId
            val existing = merged[key]
            merged[key] = DailyRouteStopEntity(
                date = row.routeDate,
                customerId = row.customerId,
                sortOrder = row.sortOrder,
                completed = row.completed,
                plowCount = row.plowCount,
                saltCount = row.saltCount,
                photoPath = existing?.photoPath,
            )
        }
        return merged.values.toList()
    }

    fun mergeReports(
        local: List<DayReportEntity>,
        remote: List<RemoteDayReport>,
    ): List<DayReportEntity> {
        val merged = local.associateBy { it.date }.toMutableMap()
        remote.forEach { row ->
            if (row.routeDate.isBlank()) return@forEach
            merged[row.routeDate] = DayReportEntity(
                date = row.routeDate,
                reportText = row.reportText,
                totalAmount = row.totalAmount,
                createdAt = parseCompletedAt(row.completedAt) ?: merged[row.routeDate]?.createdAt ?: 0L,
            )
        }
        return merged.values.sortedBy { it.date }
    }

    fun parseCompletedAt(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        return runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
            ?: value.toLongOrNull()
    }
}
