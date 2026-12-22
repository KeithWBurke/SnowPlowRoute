package ca.keithburke.snowplowroute.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

object DateFormats {
    val ISO: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun today(): String = LocalDate.now().format(ISO)

    fun parse(date: String): LocalDate = LocalDate.parse(date, ISO)

    fun format(date: LocalDate): String = date.format(ISO)

    fun shiftDays(date: String, days: Long): String = format(parse(date).plusDays(days))

    fun sameDateLastYear(date: String): String {
        val current = parse(date)
        val lastYear = current.year - 1
        val day = current.dayOfMonth.coerceAtMost(YearMonth.of(lastYear, current.month).lengthOfMonth())
        return format(LocalDate.of(lastYear, current.month, day))
    }

    fun monthDay(date: String): String {
        val parsed = parse(date)
        return String.format(Locale.US, "%02d-%02d", parsed.monthValue, parsed.dayOfMonth)
    }

    fun utcMillis(date: String): Long =
        parse(date).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

    fun fromUtcMillis(millis: Long): String =
        java.time.Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().format(ISO)

    fun displayMonth(yearMonth: YearMonth): String =
        yearMonth.month.name.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) } +
            " ${yearMonth.year}"
}
