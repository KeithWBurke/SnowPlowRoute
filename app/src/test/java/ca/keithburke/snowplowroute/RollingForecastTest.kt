package ca.keithburke.snowplowroute

import ca.keithburke.snowplowroute.domain.AppTab
import ca.keithburke.snowplowroute.domain.DateFormats
import ca.keithburke.snowplowroute.domain.RollingForecast
import ca.keithburke.snowplowroute.domain.SnowUnit
import ca.keithburke.snowplowroute.domain.SnowfallMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class RollingForecastTest {
    @Test
    fun forecastTabSitsBesideSnowfall() {
        assertEquals(
            listOf(AppTab.Customers, AppTab.DailyRoute, AppTab.Snowfall, AppTab.Forecast),
            AppTab.entries,
        )
    }

    @Test
    fun morningSlotsStartWithThisAfternoon() {
        val slots = RollingForecast.upcomingSlots(LocalDateTime.of(2026, 12, 22, 9, 15))
        assertEquals(
            listOf(
                "This Afternoon",
                "This Evening",
                "Tomorrow Morning",
                "Tomorrow Afternoon",
                "Tomorrow Evening",
                "Thu Morning",
            ),
            slots.map { it.label },
        )
    }

    @Test
    fun afternoonSlotsStartWithThisEvening() {
        val slots = RollingForecast.upcomingSlots(LocalDateTime.of(2026, 12, 22, 14, 0))
        assertEquals(
            listOf(
                "This Evening",
                "Tomorrow Morning",
                "Tomorrow Afternoon",
                "Tomorrow Evening",
                "Thu Morning",
                "Thu Afternoon",
            ),
            slots.map { it.label },
        )
    }

    @Test
    fun eveningSlotsStartTomorrowMorning() {
        val slots = RollingForecast.upcomingSlots(LocalDateTime.of(2026, 12, 22, 20, 30))
        assertEquals(
            listOf(
                "Tomorrow Morning",
                "Tomorrow Afternoon",
                "Tomorrow Evening",
                "Thu Morning",
                "Thu Afternoon",
                "Thu Evening",
            ),
            slots.map { it.label },
        )
    }

    @Test
    fun overnightSlotsUseTodayMorningThroughTomorrowEvening() {
        val slots = RollingForecast.upcomingSlots(LocalDateTime.of(2026, 12, 22, 2, 10))
        assertEquals(
            listOf(
                "Today Morning",
                "Today Afternoon",
                "Today Evening",
                "Tomorrow Morning",
                "Tomorrow Afternoon",
                "Tomorrow Evening",
            ),
            slots.map { it.label },
        )
    }

    @Test
    fun temperatureFormattingFollowsSnowUnit() {
        assertEquals("-3°C", RollingForecast.formatTemperature(-3.2, SnowUnit.CM))
        assertEquals("27°F", RollingForecast.formatTemperature(-3.0, SnowUnit.INCH))
        assertEquals("32°F", RollingForecast.formatTemperature(0.0, SnowUnit.INCH))
    }

    @Test
    fun lastYearDateUsesTheSameCalendarDayOneYearEarlier() {
        assertEquals("2025-12-20", DateFormats.sameDateLastYear("2026-12-20"))
        assertEquals("2023-02-28", DateFormats.sameDateLastYear("2024-02-29"))
    }

    @Test
    fun compactDatePickerLabelUsesWeekdayMonthDayAndYear() {
        assertEquals("Tue, Dec 22, 2026", DateFormats.displayDate("2026-12-22"))
        assertEquals("2026-12-21", DateFormats.shiftDays("2026-12-22", -1))
        assertEquals("2026-12-23", DateFormats.shiftDays("2026-12-22", 1))
    }

    @Test
    fun dailyTotalScalesRealHourlyBarsAndNeverFlatDividesZeroHours() {
        val hourly = MutableList(24) { 0.0 }
        hourly[3] = 0.4
        hourly[4] = 0.8
        hourly[5] = 1.2
        val scaled = SnowfallMath.scaleHourlyToDaily(hourly, dailySnowCm = 3.0)
        assertTrue(scaled.available)
        assertEquals(0.0, scaled.hourlyCm[0], 0.0001)
        assertEquals(0.0, scaled.hourlyCm[10], 0.0001)
        assertEquals(3.0, scaled.hourlyCm.sum(), 0.001)
        assertTrue(scaled.hourlyCm[5] > scaled.hourlyCm[3])
        assertFalse(scaled.hourlyCm.filter { it > 0.0 }.distinct().size == 1 && scaled.hourlyCm.count { it > 0.0 } > 1)
    }
}
