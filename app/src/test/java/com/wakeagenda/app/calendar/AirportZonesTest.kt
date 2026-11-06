package com.wakeagenda.app.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class AirportZonesTest {
    private val canary = ZoneId.of("Atlantic/Canary")
    private val madrid = ZoneId.of("Europe/Madrid")

    @Test
    fun canaryAirportsAndIslandsGoInCanaryTime() {
        assertEquals(canary, AirportZones.zoneFor("TFN", "Tenerife"))
        assertEquals(canary, AirportZones.zoneFor("lpa", null))
        assertEquals(canary, AirportZones.zoneFor(null, "Gran Canaria"))
        assertEquals(canary, AirportZones.zoneFor(null, "  Lanzarote "))
    }

    @Test
    fun spanishCitiesGoInMadridTimeEvenWithAccents() {
        assertEquals(madrid, AirportZones.zoneFor("MAD", null))
        assertEquals(madrid, AirportZones.zoneFor(null, "Málaga"))
        assertEquals(madrid, AirportZones.zoneFor(null, "A Coruña"))
    }

    @Test
    fun theCodeWinsOverTheName() {
        assertEquals(canary, AirportZones.zoneFor("TFS", "Madrid"))
    }

    @Test
    fun unknownPlacesGiveNull() {
        assertNull(AirportZones.zoneFor(null, "Ciudad Inventada"))
        assertNull(AirportZones.zoneFor(null, "  "))
        assertNull(AirportZones.zoneFor(null, null))
    }

    @Test
    fun tenerifeToMadridArrivesAt2005MadridTime() {
        // Sale 16:20 de Tenerife (UTC+0) y dura 2 h 45 min: llega a las 19:05 de Canarias = 20:05 de Madrid.
        val departure = ZonedDateTime.of(2026, 11, 8, 16, 20, 0, 0, AirportZones.zoneFor("TFN", "Tenerife"))
        val arrival = departure.plusMinutes(165).withZoneSameInstant(AirportZones.zoneFor(null, "Madrid"))
        assertEquals("20:05", "%02d:%02d".format(arrival.hour, arrival.minute))
    }
}
