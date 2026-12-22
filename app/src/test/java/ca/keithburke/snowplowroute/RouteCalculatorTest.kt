package ca.keithburke.snowplowroute

import ca.keithburke.snowplowroute.domain.RouteCalculator
import ca.keithburke.snowplowroute.domain.StopCharge
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteCalculatorTest {
    @Test
    fun lineTotalMultipliesPlowAndSaltCounts() {
        val total = RouteCalculator.lineTotal(
            plowCost = 40.0,
            plowCount = 2,
            saltCost = 15.0,
            saltCount = 1,
        )
        assertEquals(95.0, total, 0.0001)
    }

    @Test
    fun dayTotalSumsOnlyCompletedStops() {
        val total = RouteCalculator.dayTotalFromCharges(
            listOf(
                StopCharge(completed = true, plowCost = 40.0, plowCount = 1, saltCost = 10.0, saltCount = 1),
                StopCharge(completed = false, plowCost = 50.0, plowCount = 2, saltCost = 20.0, saltCount = 2),
                StopCharge(completed = true, plowCost = 30.0, plowCount = 2, saltCost = 0.0, saltCount = 0),
            ),
        )
        assertEquals(110.0, total, 0.0001)
    }

    @Test
    fun countsAreClampedToZeroThroughSix() {
        assertEquals(0, RouteCalculator.clampCount(-3))
        assertEquals(6, RouteCalculator.clampCount(9))
        assertEquals(180.0, RouteCalculator.lineAmount(30.0, 9), 0.0001)
    }
}
