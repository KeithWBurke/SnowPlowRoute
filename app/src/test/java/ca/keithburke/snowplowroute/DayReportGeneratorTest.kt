package ca.keithburke.snowplowroute

import ca.keithburke.snowplowroute.domain.Customer
import ca.keithburke.snowplowroute.domain.DailyRouteStop
import ca.keithburke.snowplowroute.domain.DayReportGenerator
import ca.keithburke.snowplowroute.domain.RouteStopUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayReportGeneratorTest {
    @Test
    fun reportIncludesCompletedStopsAndDayTotal() {
        val stops = listOf(
            stop("a", "Alice", completed = true, plowCount = 1, saltCount = 1, order = 0),
            stop("b", "Bob", completed = false, plowCount = 2, saltCount = 2, order = 1),
            stop("c", "Cara", completed = true, plowCount = 2, saltCount = 0, order = 2),
        )
        val report = DayReportGenerator.generate("2026-01-15", stops)
        assertEquals(2, report.completedCount)
        assertEquals(130.0, report.totalAmount, 0.0001)
        assertTrue(report.text.contains("Date: 2026-01-15"))
        assertTrue(report.text.contains("Alice"))
        assertTrue(report.text.contains("Cara"))
        assertFalse(report.text.contains("Bob"))
        assertTrue(report.text.contains("DAY TOTAL: ${'$'}130.00"))
        assertTrue(report.text.contains("Plow: ${'$'}40.00 × 1 = ${'$'}40.00"))
        assertTrue(report.text.contains("Salt: ${'$'}10.00 × 1 = ${'$'}10.00"))
    }

    @Test
    fun emptyCompletedStopsStillWritesDayTotal() {
        val report = DayReportGenerator.generate(
            "2026-02-01",
            listOf(stop("a", "Alice", completed = false, plowCount = 1, saltCount = 0, order = 0)),
        )
        assertEquals(0.0, report.totalAmount, 0.0001)
        assertTrue(report.text.contains("No completed stops."))
        assertTrue(report.text.contains("DAY TOTAL: ${'$'}0.00"))
    }

    private fun stop(
        id: String,
        name: String,
        completed: Boolean,
        plowCount: Int,
        saltCount: Int,
        order: Int,
    ) = RouteStopUi(
        stop = DailyRouteStop(
            date = "2026-01-15",
            customerId = id,
            sortOrder = order,
            completed = completed,
            plowCount = plowCount,
            saltCount = saltCount,
        ),
        customer = Customer(
            id = id,
            name = name,
            address = "1 Main St",
            plowCost = 40.0,
            saltCost = 10.0,
        ),
    )
}
