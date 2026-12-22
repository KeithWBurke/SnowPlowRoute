package ca.keithburke.snowplowroute

import ca.keithburke.snowplowroute.data.cloud.LocalCustomerSnapshot
import ca.keithburke.snowplowroute.data.cloud.LocalReportSnapshot
import ca.keithburke.snowplowroute.data.cloud.LocalRouteSnapshot
import ca.keithburke.snowplowroute.data.cloud.RemoteCustomer
import ca.keithburke.snowplowroute.data.cloud.RemoteDayReport
import ca.keithburke.snowplowroute.data.cloud.RemoteRouteEntry
import ca.keithburke.snowplowroute.data.cloud.SupabasePayloads
import ca.keithburke.snowplowroute.data.cloud.SyncMerge
import ca.keithburke.snowplowroute.data.db.CustomerEntity
import ca.keithburke.snowplowroute.data.db.DailyRouteStopEntity
import ca.keithburke.snowplowroute.data.db.DayReportEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseSyncTest {
    @Test
    fun customerPayloadRoundTripsThroughJson() {
        val json = SupabasePayloads.customersJson(
            userId = "user-1",
            customers = listOf(
                LocalCustomerSnapshot("c1", "Keith", "1 Main", "555", 40.0, 10.0, "Gate", 0),
            ),
            updatedAt = "2026-12-22T04:00:00Z",
        )
        val parsed = SupabasePayloads.parseCustomers(json)
        assertEquals(1, parsed.size)
        assertEquals("c1", parsed[0].id)
        assertEquals("Keith", parsed[0].name)
        assertEquals(40.0, parsed[0].plowCost, 0.0001)
        assertEquals("user-1", parsed[0].userId)
    }

    @Test
    fun routeAndReportPayloadsRoundTripThroughJson() {
        val routeJson = SupabasePayloads.routeEntriesJson(
            userId = "user-1",
            stops = listOf(
                LocalRouteSnapshot(
                    date = "2026-12-22",
                    customerId = "c1",
                    sortOrder = 2,
                    completed = true,
                    plowCount = 2,
                    saltCount = 1,
                    photoPath = "/local/photo.jpg",
                    customerName = "Keith",
                    plowCost = 40.0,
                    saltCost = 10.0,
                    notes = "Gate",
                ),
            ),
            updatedAt = "2026-12-22T04:00:00Z",
        )
        val routes = SupabasePayloads.parseRouteEntries(routeJson)
        assertEquals("2026-12-22:c1", routes[0].id)
        assertEquals(true, routes[0].completed)
        assertEquals(2, routes[0].plowCount)

        val reportJson = SupabasePayloads.dayReportsJson(
            userId = "user-1",
            reports = listOf(
                LocalReportSnapshot("2026-12-22", "Day total", 90.0, 1_766_380_800_000L, 3, 1),
            ),
        )
        val reports = SupabasePayloads.parseDayReports(reportJson)
        assertEquals("2026-12-22", reports[0].routeDate)
        assertEquals(90.0, reports[0].totalAmount, 0.0001)
        assertEquals(3, reports[0].totalPlows)
    }

    @Test
    fun authSessionParserReadsTokensAndUser() {
        val session = SupabasePayloads.parseSession(
            """
            {
              "access_token": "access",
              "refresh_token": "refresh",
              "expires_in": 3600,
              "user": { "id": "uid-9", "email": "keith@example.com" }
            }
            """.trimIndent(),
        )
        assertEquals("access", session.accessToken)
        assertEquals("refresh", session.refreshToken)
        assertEquals("uid-9", session.userId)
        assertEquals("keith@example.com", session.email)
        assertTrue(session.expiresAtEpochMs > System.currentTimeMillis())
    }

    @Test
    fun mergeKeepsLocalOnlyRowsAndRemoteUpdatesById() {
        val localCustomers = listOf(
            CustomerEntity("c1", "Local Name", "Old", "", 10.0, 0.0, ""),
            CustomerEntity("c2", "Only Local", "", "", 0.0, 0.0, ""),
        )
        val remoteCustomers = listOf(
            RemoteCustomer("c1", "user-1", "Remote Name", "New", "555", 45.0, 12.0, "Note", 0),
            RemoteCustomer("c3", "user-1", "Only Remote", "", "", 20.0, 0.0, "", 1),
        )
        val mergedCustomers = SyncMerge.mergeCustomers(localCustomers, remoteCustomers)
        assertEquals(setOf("c1", "c2", "c3"), mergedCustomers.map { it.id }.toSet())
        assertEquals("Remote Name", mergedCustomers.first { it.id == "c1" }.name)

        val localStops = listOf(
            DailyRouteStopEntity("2026-12-22", "c1", 0, false, 1, 0, "/photos/keep.jpg"),
        )
        val remoteStops = listOf(
            RemoteRouteEntry("2026-12-22:c1", "user-1", "2026-12-22", "c1", "Remote Name", 2, 1, 45.0, 12.0, "", 0, true),
        )
        val mergedStops = SyncMerge.mergeStops(localStops, remoteStops)
        assertEquals(1, mergedStops.size)
        assertEquals("/photos/keep.jpg", mergedStops[0].photoPath)
        assertEquals(true, mergedStops[0].completed)
        assertEquals(2, mergedStops[0].plowCount)

        val mergedReports = SyncMerge.mergeReports(
            local = listOf(DayReportEntity("2026-12-21", "Yesterday", 10.0, 1L)),
            remote = listOf(RemoteDayReport("2026-12-22", "user-1", "2026-12-22", 90.0, 3, 1, "Today", "2026-12-22T20:00:00Z")),
        )
        assertEquals(listOf("2026-12-21", "2026-12-22"), mergedReports.map { it.date })
        assertEquals(90.0, mergedReports.last().totalAmount, 0.0001)
    }
}
