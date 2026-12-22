package ca.keithburke.snowplowroute

import ca.keithburke.snowplowroute.domain.HourlyWeatherSample
import ca.keithburke.snowplowroute.domain.SnowUnit
import ca.keithburke.snowplowroute.domain.SnowfallMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnowfallMathTest {
    @Test
    fun cmInchConversionRoundTrips() {
        assertEquals(1.0, SnowfallMath.cmToInches(2.54), 0.0001)
        assertEquals(2.54, SnowfallMath.inchesToCm(1.0), 0.0001)
        assertEquals(5.08, SnowfallMath.convert(5.08, SnowUnit.CM), 0.0001)
        assertEquals(2.0, SnowfallMath.convert(5.08, SnowUnit.INCH), 0.0001)
        assertEquals("2.5 cm", SnowfallMath.formatAmount(2.5, SnowUnit.CM))
        assertEquals("1.00 in", SnowfallMath.formatAmount(2.54, SnowUnit.INCH))
    }

    @Test
    fun cumulativeHourlyRunsFromMidnightThroughEachHour() {
        val hourly = MutableList(24) { 0.0 }
        hourly[0] = 1.0
        hourly[1] = 0.5
        hourly[14] = 2.0
        val points = SnowfallMath.cumulativeHourly(hourly)
        assertEquals(24, points.size)
        assertEquals(1.0, points[0].cumulativeCm, 0.0001)
        assertEquals(1.5, points[1].cumulativeCm, 0.0001)
        assertEquals(1.5, points[13].cumulativeCm, 0.0001)
        assertEquals(3.5, points[14].cumulativeCm, 0.0001)
        assertEquals(3.5, points[23].cumulativeCm, 0.0001)
        assertEquals(2.0, points[14].hourlyCm, 0.0001)
    }

    @Test
    fun climatologyAverageIgnoresNonFiniteValues() {
        val average = SnowfallMath.climatologyAverage(listOf(0.0, 2.0, 4.0, Double.NaN))
        assertEquals(2.0, average!!, 0.0001)
    }

    @Test
    fun hourlySnowUsesPrecipWhenColdThenNormalizesToDailyTotal() {
        val samples = listOf(
            HourlyWeatherSample(0, tempC = -2.0, precipMm = 1.0),
            HourlyWeatherSample(1, tempC = 3.0, precipMm = 4.0),
            HourlyWeatherSample(2, tempC = 0.5, precipMm = 1.0),
        )
        val estimate = SnowfallMath.estimateHourlySnow(samples, dailySnowCm = 4.0)
        assertTrue(estimate.available)
        assertEquals(2.0, estimate.hourlyCm[0], 0.0001)
        assertEquals(0.0, estimate.hourlyCm[1], 0.0001)
        assertEquals(2.0, estimate.hourlyCm[2], 0.0001)
        val cumulative = SnowfallMath.cumulativeHourly(estimate.hourlyCm)
        assertEquals(4.0, cumulative.last().cumulativeCm, 0.0001)
    }

    @Test
    fun missingHourlyRecordsAreMarkedUnavailable() {
        val estimate = SnowfallMath.estimateHourlySnow(emptyList(), dailySnowCm = 6.0)
        assertFalse(estimate.available)
        assertEquals(SnowfallMath.HOURLY_UNAVAILABLE, estimate.note)
    }
}
