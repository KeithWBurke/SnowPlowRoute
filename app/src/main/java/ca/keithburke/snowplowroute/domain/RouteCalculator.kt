package ca.keithburke.snowplowroute.domain

object RouteCalculator {
    const val MIN_COUNT = 0
    const val MAX_COUNT = 6

    fun clampCount(value: Int): Int = value.coerceIn(MIN_COUNT, MAX_COUNT)

    fun lineAmount(unitCost: Double, count: Int): Double = unitCost * clampCount(count)

    fun lineTotal(
        plowCost: Double,
        plowCount: Int,
        saltCost: Double,
        saltCount: Int,
    ): Double = lineAmount(plowCost, plowCount) + lineAmount(saltCost, saltCount)

    fun dayTotal(stops: List<RouteStopUi>): Double =
        stops.filter { it.stop.completed }.sumOf { it.lineTotal }

    fun dayTotalFromCharges(
        charges: List<StopCharge>,
    ): Double = charges.filter { it.completed }.sumOf {
        lineTotal(it.plowCost, it.plowCount, it.saltCost, it.saltCount)
    }
}

data class StopCharge(
    val completed: Boolean,
    val plowCost: Double,
    val plowCount: Int,
    val saltCost: Double,
    val saltCount: Int,
)
