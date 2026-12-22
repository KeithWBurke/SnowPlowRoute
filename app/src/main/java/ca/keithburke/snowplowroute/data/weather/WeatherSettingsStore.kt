package ca.keithburke.snowplowroute.data.weather

import android.content.Context
import ca.keithburke.snowplowroute.domain.ServiceArea
import ca.keithburke.snowplowroute.domain.SnowUnit

class WeatherSettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun unit(): SnowUnit =
        if (prefs.getString(KEY_UNIT, SnowUnit.CM.name) == SnowUnit.INCH.name) SnowUnit.INCH else SnowUnit.CM

    fun saveUnit(unit: SnowUnit) {
        prefs.edit().putString(KEY_UNIT, unit.name).apply()
    }

    fun serviceArea(): String = ServiceArea.normalize(prefs.getString(KEY_SERVICE_AREA, ServiceArea.DEFAULT_LABEL))

    fun saveServiceArea(location: String) {
        prefs.edit().putString(KEY_SERVICE_AREA, ServiceArea.normalize(location)).apply()
    }

    companion object {
        private const val PREFS = "snow_plow_weather"
        private const val KEY_UNIT = "snow_unit"
        private const val KEY_SERVICE_AREA = "service_area"
    }
}
