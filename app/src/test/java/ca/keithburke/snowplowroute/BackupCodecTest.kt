package ca.keithburke.snowplowroute

import ca.keithburke.snowplowroute.data.backup.BackupCodec
import ca.keithburke.snowplowroute.data.backup.BackupCustomer
import ca.keithburke.snowplowroute.data.backup.BackupReport
import ca.keithburke.snowplowroute.data.backup.BackupSnapshot
import ca.keithburke.snowplowroute.data.backup.BackupStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    @Test
    fun exportImportRoundTripPreservesSnowPlowDataV2Fields() {
        val snapshot = BackupSnapshot(
            customers = listOf(
                BackupCustomer("c1", "Keith", "12 King St", "613-555-0100", 35.0, 12.5, "Side door"),
            ),
            routes = mapOf(
                "2026-01-15" to listOf(
                    BackupStop("c1", 0, true, 2, 1, "data:image/jpeg;base64,abc"),
                ),
            ),
            reports = listOf(
                BackupReport("2026-01-15", "DAY TOTAL: ${'$'}82.50", 82.5, 123456789L),
            ),
        )
        val encoded = BackupCodec.encode(snapshot)
        assertTrue(encoded.contains("snowPlowData_v2"))
        val decoded = BackupCodec.decode(encoded)
        assertEquals(snapshot.customers, decoded.customers)
        assertEquals(snapshot.routes["2026-01-15"]?.first()?.plowCount, decoded.routes["2026-01-15"]?.first()?.plowCount)
        assertEquals(true, decoded.routes["2026-01-15"]?.first()?.completed)
        assertEquals("data:image/jpeg;base64,abc", decoded.routes["2026-01-15"]?.first()?.photoDataUrl)
        assertEquals(82.5, decoded.reports.first().totalAmount, 0.0001)
        assertEquals("DAY TOTAL: ${'$'}82.50", decoded.reports.first().reportText)
    }

    @Test
    fun importAcceptsHtmlWrapperAndAlternateFieldNames() {
        val htmlBackup = """
            {
              "snowPlowData_v2": {
                "customers": [
                  {"id": 7, "name": "Pat", "address": "9 Queen", "phone": "555", "plowCost": "40", "saltCost": "10", "notes": "Gate"}
                ],
                "dailyRoutes": {
                  "2025-12-24": [
                    {"customerId": 7, "completed": true, "plows": 1, "salt": 2, "photo": "data:image/jpeg;base64,xyz"}
                  ]
                },
                "dayReports": {
                  "2025-12-24": {"text": "DAY TOTAL: ${'$'}60.00", "total": 60.0, "createdAt": 99}
                }
              }
            }
        """.trimIndent()
        val decoded = BackupCodec.decode(htmlBackup)
        assertEquals("7", decoded.customers.first().id)
        assertEquals("Pat", decoded.customers.first().name)
        assertEquals(40.0, decoded.customers.first().plowCost, 0.0001)
        val stop = decoded.routes.getValue("2025-12-24").first()
        assertEquals("7", stop.customerId)
        assertEquals(1, stop.plowCount)
        assertEquals(2, stop.saltCount)
        assertEquals("data:image/jpeg;base64,xyz", stop.photoDataUrl)
        assertEquals("DAY TOTAL: ${'$'}60.00", decoded.reports.first().reportText)
        assertEquals(60.0, decoded.reports.first().totalAmount, 0.0001)
    }
}
