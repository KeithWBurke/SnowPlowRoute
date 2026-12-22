package ca.keithburke.snowplowroute.data.weather

import android.content.Context
import ca.keithburke.snowplowroute.domain.SnowUnit

class WeatherSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun unit(): SnowUnit =
        if (prefs.getString(KEY_UNIT, SnowUnit.CM.name) == SnowUnit.INCH.name) SnowUnit.INCH else SnowUnit.CM

    fun saveUnit(unit: SnowUnit) {
        prefs.edit().putString(KEY_UNIT, unit.name).apply()
    }

    fun locationOverride(customerId: String): String =
        prefs.getString(overrideKey(customerId), "").orEmpty()

    fun saveLocationOverride(customerId: String, location: String) {
        val key = overrideKey(customerId)
        if (location.isBlank()) {
            prefs.edit().remove(key).apply()
        } else {
            prefs.edit().putString(key, location.trim()).apply()
        }
    }

    companion object {
        private const val PREFS = "snow_plow_weather"
        private const val KEY_UNIT = "snow_unit"
        private fun overrideKey(customerId: String) = "location_override_$customerId"
    }
}
