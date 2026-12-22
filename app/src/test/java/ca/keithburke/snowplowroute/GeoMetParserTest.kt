package ca.keithburke.snowplowroute

import ca.keithburke.snowplowroute.data.weather.GeoMetParser
import ca.keithburke.snowplowroute.domain.SnowfallMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMetParserTest {
    @Test
    fun climateDailyParsingExtractsThisYearLastYearAndClimatology() {
        val json = """
            {
              "type": "FeatureCollection",
              "features": [
                {"type":"Feature","properties":{"LOCAL_YEAR":2024,"LOCAL_MONTH":1,"LOCAL_DAY":15,"TOTAL_SNOW":2.0,"STATION_NAME":"TRENTON A","CLIMATE_IDENTIFIER":"6158875"}},
                {"type":"Feature","properties":{"LOCAL_YEAR":2025,"LOCAL_MONTH":1,"LOCAL_DAY":15,"TOTAL_SNOW":4.0,"STATION_NAME":"TRENTON A","CLIMATE_IDENTIFIER":"6158875"}},
                {"type":"Feature","properties":{"LOCAL_YEAR":2026,"LOCAL_MONTH":1,"LOCAL_DAY":15,"TOTAL_SNOW":6.0,"STATION_NAME":"TRENTON A","CLIMATE_IDENTIFIER":"6158875"}},
                {"type":"Feature","properties":{"LOCAL_YEAR":2023,"LOCAL_MONTH":1,"LOCAL_DAY":15,"TOTAL_SNOW":null,"TOTAL_SNOW_FLAG":"M","STATION_NAME":"TRENTON A","CLIMATE_IDENTIFIER":"6158875"}},
                {"type":"Feature","properties":{"LOCAL_YEAR":2022,"LOCAL_MONTH":1,"LOCAL_DAY":16,"TOTAL_SNOW":20.0,"STATION_NAME":"TRENTON A","CLIMATE_IDENTIFIER":"6158875"}}
              ]
            }
        """.trimIndent()
        val records = GeoMetParser.parseDaily(json)
        val (thisYear, lastYear, prior) = GeoMetParser.sameDateComparison(records, "2026-01-15")
        assertEquals(6.0, thisYear!!, 0.0001)
        assertEquals(4.0, lastYear!!, 0.0001)
        assertEquals(listOf(2.0, 4.0), prior)
        assertEquals(3.0, SnowfallMath.climatologyAverage(prior)!!, 0.0001)
        assertEquals("TRENTON A", records.first().stationName)
    }

    @Test
    fun missingSnowFlagIsTreatedAsUnpublished() {
        val json = """
            {"features":[{"properties":{"LOCAL_YEAR":2026,"LOCAL_MONTH":12,"LOCAL_DAY":21,"TOTAL_SNOW":null,"TOTAL_SNOW_FLAG":"M"}}]}
        """.trimIndent()
        val records = GeoMetParser.parseDaily(json)
        assertNull(records.first().totalSnowCm)
    }

    @Test
    fun climateHourlyParsingReadsTempPrecipAndHour() {
        val json = """
            {
              "features": [
                {"properties":{"LOCAL_HOUR":0,"TEMP":-3.0,"PRECIP_AMOUNT":1.2,"WEATHER_ENG_DESC":"Snow"}},
                {"properties":{"LOCAL_HOUR":14,"TEMP":-1.0,"PRECIP_AMOUNT":0.8,"WEATHER_ENG_DESC":"Snow Showers"}}
              ]
            }
        """.trimIndent()
        val samples = GeoMetParser.parseHourly(json)
        assertEquals(2, samples.size)
        assertEquals(0, samples[0].hour)
        assertEquals(-3.0, samples[0].tempC!!, 0.0001)
        assertEquals(1.2, samples[0].precipMm!!, 0.0001)
        val estimate = SnowfallMath.estimateHourlySnow(samples, dailySnowCm = 4.0)
        assertTrue(estimate.available)
        assertEquals(4.0, estimate.hourlyCm.sum(), 0.001)
        val points = SnowfallMath.hourlyPoints(estimate.hourlyCm)
        assertEquals(estimate.hourlyCm[0], points[0].hourlyCm, 0.0001)
        assertEquals(estimate.hourlyCm[14], points[14].hourlyCm, 0.0001)
        assertEquals(4.0, points.sumOf { it.hourlyCm }, 0.001)
    }

    @Test
    fun stationParserReadsNameAndCoordinates() {
        val json = """
            {
              "features": [
                {
                  "properties": {
                    "CLIMATE_IDENTIFIER": "6158875",
                    "STATION_NAME": "TRENTON A",
                    "DLY_LAST_DATE": "2026-12-19 00:00:00",
                    "HAS_HOURLY_DATA": "Y",
                    "COUNTRY": "CAN"
                  },
                  "geometry": {"type":"Point","coordinates":[-77.528, 44.119]}
                }
              ]
            }
        """.trimIndent()
        val stations = GeoMetParser.parseStations(json)
        assertEquals(1, stations.size)
        assertEquals("TRENTON A", stations[0].stationName)
        assertEquals("6158875", stations[0].climateIdentifier)
        assertTrue(stations[0].hasHourlyData)
        assertEquals(44.119, stations[0].latitude, 0.0001)
    }
}
