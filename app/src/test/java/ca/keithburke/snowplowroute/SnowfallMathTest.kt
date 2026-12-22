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
    fun hourlyPointsKeepEachHourIndependentFromMidnightToElevenPm() {
        val hourly = MutableList(24) { 0.0 }
        hourly[0] = 1.0
        hourly[1] = 0.5
        hourly[14] = 2.0
        val points = SnowfallMath.hourlyPoints(hourly)
        assertEquals(24, points.size)
        assertEquals(0, points.first().hour)
        assertEquals(23, points.last().hour)
        assertEquals(1.0, points[0].hourlyCm, 0.0001)
        assertEquals(0.5, points[1].hourlyCm, 0.0001)
        assertEquals(0.0, points[13].hourlyCm, 0.0001)
        assertEquals(2.0, points[14].hourlyCm, 0.0001)
        assertEquals(0.0, points[23].hourlyCm, 0.0001)
        assertEquals("12:00 AM", SnowfallMath.hourLabel(points[0].hour))
        assertEquals("2:00 PM", SnowfallMath.hourLabel(points[14].hour))
        assertEquals("11:00 PM", SnowfallMath.hourLabel(points[23].hour))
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
        val points = SnowfallMath.hourlyPoints(estimate.hourlyCm)
        assertEquals(2.0, points[0].hourlyCm, 0.0001)
        assertEquals(0.0, points[1].hourlyCm, 0.0001)
        assertEquals(2.0, points[2].hourlyCm, 0.0001)
        assertEquals(4.0, points.sumOf { it.hourlyCm }, 0.0001)
    }

    @Test
    fun missingHourlyRecordsAreMarkedUnavailable() {
        val estimate = SnowfallMath.estimateHourlySnow(emptyList(), dailySnowCm = 6.0)
        assertFalse(estimate.available)
        assertEquals(SnowfallMath.HOURLY_UNAVAILABLE, estimate.note)
    }

    @Test
    fun hourlyChartScaleAlwaysShowsTicksIncludingZeroSnowDays() {
        val zeroCm = SnowfallMath.hourlyChartScale(0.0, SnowUnit.CM)
        assertEquals(2.0, zeroCm.maxDisplay, 0.0001)
        assertEquals(listOf(0.0, 0.5, 1.0, 1.5, 2.0), zeroCm.ticks)
        assertEquals("0 cm", SnowfallMath.formatAxisTick(0.0, SnowUnit.CM))
        assertEquals("2 cm", SnowfallMath.formatAxisTick(2.0, SnowUnit.CM))

        val zeroIn = SnowfallMath.hourlyChartScale(0.0, SnowUnit.INCH)
        assertEquals(1.0, zeroIn.maxDisplay, 0.0001)
        assertEquals(listOf(0.0, 0.25, 0.5, 0.75, 1.0), zeroIn.ticks)
        assertEquals("0", SnowfallMath.formatAxisTick(0.0, SnowUnit.INCH))
        assertEquals("0.5 in", SnowfallMath.formatAxisTick(0.5, SnowUnit.INCH))
        assertEquals("1.0 in", SnowfallMath.formatAxisTick(1.0, SnowUnit.INCH))
    }

    @Test
    fun hourlyChartScaleRoundsUpToEvenCentimetreTicks() {
        val scale = SnowfallMath.hourlyChartScale(3.2, SnowUnit.CM)
        assertEquals(4.0, scale.maxDisplay, 0.0001)
        assertEquals(listOf(0.0, 1.0, 2.0, 3.0, 4.0), scale.ticks)
        assertEquals("1 cm", SnowfallMath.formatAxisTick(1.0, SnowUnit.CM))
        assertEquals("4 cm", SnowfallMath.formatAxisTick(4.0, SnowUnit.CM))
    }
}
