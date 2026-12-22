package ca.keithburke.snowplowroute.domain

import java.util.Locale

data class GeneratedDayReport(
    val text: String,
    val totalAmount: Double,
    val completedCount: Int,
)

object DayReportGenerator {
    fun generate(date: String, stops: List<RouteStopUi>): GeneratedDayReport {
        val completed = stops.filter { it.stop.completed }.sortedBy { it.stop.sortOrder }
        val total = RouteCalculator.dayTotal(completed)
        val builder = StringBuilder()
        builder.appendLine("Snow Plow Route — Day Report")
        builder.appendLine("Date: $date")
        builder.appendLine()
        if (completed.isEmpty()) {
            builder.appendLine("No completed stops.")
            builder.appendLine()
        } else {
            builder.appendLine("Completed stops: ${completed.size}")
            builder.appendLine()
            completed.forEachIndexed { index, stop ->
                builder.appendLine("${index + 1}. ${stop.customerName}")
                if (stop.address.isNotBlank()) {
                    builder.appendLine("   ${stop.address}")
                }
                builder.appendLine(
                    "   Plow: ${money(stop.plowCost)} × ${stop.stop.plowCount} = ${money(stop.plowLine)}",
                )
                builder.appendLine(
                    "   Salt: ${money(stop.saltCost)} × ${stop.stop.saltCount} = ${money(stop.saltLine)}",
                )
                builder.appendLine("   Line Total: ${money(stop.lineTotal)}")
                builder.appendLine()
            }
        }
        builder.appendLine("DAY TOTAL: ${money(total)}")
        return GeneratedDayReport(
            text = builder.toString().trimEnd() + "\n",
            totalAmount = total,
            completedCount = completed.size,
        )
    }

    fun money(amount: Double): String = String.format(Locale.US, "$%.2f", amount)
}
