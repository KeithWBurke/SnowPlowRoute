package ca.keithburke.snowplowroute.data.weather

import android.content.Context
import android.location.Geocoder
import ca.keithburke.snowplowroute.domain.GeoPoint
import ca.keithburke.snowplowroute.domain.ServiceArea
import java.util.Locale

fun interface LocationResolver {
    fun resolve(address: String): GeoPoint?
}

class AndroidLocationResolver(private val context: Context) : LocationResolver {
    override fun resolve(address: String): GeoPoint? {
        parseLatLon(address)?.let { return it }
        val geocoded = geocode(address)
        if (geocoded != null) return geocoded
        return ServiceArea.knownPoint(address)
    }

    private fun geocode(address: String): GeoPoint? {
        if (!Geocoder.isPresent()) return null
        return try {
            @Suppress("DEPRECATION")
            val results = Geocoder(context, Locale.CANADA).getFromLocationName(address, 5).orEmpty()
            val match = results.firstOrNull { it.countryCode.equals("CA", ignoreCase = true) }
                ?: results.firstOrNull()
                ?: return null
            GeoPoint(
                latitude = match.latitude,
                longitude = match.longitude,
                countryCode = match.countryCode,
                label = match.getAddressLine(0) ?: address,
            )
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val LAT_LON = Regex("""^\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*$""")

        fun parseLatLon(address: String): GeoPoint? {
            val match = LAT_LON.matchEntire(address) ?: return null
            val lat = match.groupValues[1].toDouble()
            val lon = match.groupValues[2].toDouble()
            return GeoPoint(lat, lon, label = address)
        }
    }
}
