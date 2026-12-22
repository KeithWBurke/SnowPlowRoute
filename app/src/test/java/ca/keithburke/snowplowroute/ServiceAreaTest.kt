package ca.keithburke.snowplowroute

import ca.keithburke.snowplowroute.domain.ServiceArea
import ca.keithburke.snowplowroute.domain.SnowfallMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceAreaTest {
    @Test
    fun defaultServiceAreaIsTrentonOntario() {
        assertEquals("Trenton, ON", ServiceArea.DEFAULT_LABEL)
        assertEquals("Trenton, ON", ServiceArea.normalize(null))
        assertEquals("Trenton, ON", ServiceArea.normalize("  "))
        assertEquals("TRENTON A", ServiceArea.DEFAULT_STATION_NAME)
        assertTrue(ServiceArea.isDefaultArea("Trenton"))
        assertTrue(ServiceArea.isDefaultArea("Trenton, Ontario"))
    }

    @Test
    fun popularCitiesIncludeNearbyAndMajorCanadianCities() {
        val labels = ServiceArea.POPULAR_CITIES.map { it.label }
        listOf(
            "Trenton, ON",
            "Belleville, ON",
            "Brighton, ON",
            "Cobourg, ON",
            "Kingston, ON",
            "Peterborough, ON",
            "Oshawa, ON",
            "Ottawa, ON",
            "Toronto, ON",
            "Montreal, QC",
        ).forEach { city ->
            assertTrue("$city should be in the city picker", labels.contains(city))
        }
        assertEquals("Trenton, ON", labels.first())
    }

    @Test
    fun knownCitiesResolveWithoutAStreetAddress() {
        val belleville = ServiceArea.knownPoint("Belleville")
        assertNotNull(belleville)
        assertEquals("Belleville, ON", belleville!!.label)
        assertEquals("CA", belleville.countryCode)
        assertTrue(SnowfallMath.isInCanada(belleville.latitude, belleville.longitude))
        assertNull(ServiceArea.knownPoint("123 Front Street, Trenton"))
    }

    @Test
    fun customCanadianCityNamesArePreserved() {
        assertEquals("Lindsay, ON", ServiceArea.normalize("Lindsay, ON"))
        assertEquals("Lindsay, ON", ServiceArea.matchPopularCity("Lindsay, ON")?.label ?: ServiceArea.normalize("Lindsay, ON"))
        assertNull(ServiceArea.matchPopularCity("Lindsay, ON"))
    }

    @Test
    fun snowfallCacheKeysUseStationIdsRatherThanCustomerAddresses() {
        assertEquals("6158875", ServiceArea.stationCacheKey("6158875"))
        assertEquals("6158875", ServiceArea.stationCacheKey(" 6158875 "))
        assertEquals("trenton, on", ServiceArea.locationKey("Trenton"))
    }

    @Test
    fun cityFilterMatchesPartialNames() {
        val matches = ServiceArea.filterCities("king")
        assertEquals(listOf("Kingston, ON"), matches.map { it.label })
        assertTrue(ServiceArea.filterCities("").size >= 10)
    }
}
