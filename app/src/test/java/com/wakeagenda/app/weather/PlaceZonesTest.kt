package com.wakeagenda.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class PlaceZonesTest {
    private fun zone(country: String, lat: Double, lon: Double) = PlaceZones.zoneFor(country, lat, lon)?.id

    @Test
    fun spainSeparatesTheCanaryIslands() {
        assertEquals("Atlantic/Canary", zone("ES", 28.4636, -16.2518)) // Santa Cruz de Tenerife
        assertEquals("Atlantic/Canary", zone("es", 28.1235, -15.4363)) // Las Palmas de Gran Canaria
        assertEquals("Europe/Madrid", zone("ES", 40.4168, -3.7038)) // Madrid
        assertEquals("Europe/Madrid", zone("ES", 39.5696, 2.6502)) // Palma
        assertEquals("Europe/Madrid", zone("ES", 43.3623, -8.4115)) // A Coruña
    }

    @Test
    fun portugalSeparatesMadeiraAndTheAzores() {
        assertEquals("Europe/Lisbon", zone("PT", 41.1579, -8.6291))
        assertEquals("Atlantic/Madeira", zone("PT", 32.6669, -16.9241))
        assertEquals("Atlantic/Azores", zone("PT", 37.7412, -25.6756))
    }

    @Test
    fun countriesWithOneZoneAndSharedZones() {
        assertEquals("Europe/Paris", zone("FR", 43.2965, 5.3698))
        assertEquals("Asia/Tokyo", zone("JP", 43.0618, 141.3545))
        // Noruega comparte zona con Alemania en zone1970.tab: misma hora desde 1970.
        assertEquals("Europe/Berlin", zone("NO", 59.9139, 10.7522))
    }

    @Test
    fun bigCountriesUseTheNearestZone() {
        assertEquals("America/New_York", zone("US", 40.7128, -74.0060))
        assertEquals("America/Los_Angeles", zone("US", 34.0522, -118.2437))
        assertEquals("America/Chicago", zone("US", 41.8781, -87.6298))
    }

    @Test
    fun unknownCountryGivesNull() {
        assertNull(zone("", 28.46, -16.25))
        assertNull(zone("XX", 28.46, -16.25))
        assertNull(zone("ESP", 28.46, -16.25))
    }

    @Test
    fun madridAndCanaryHaveDifferentTime() {
        val now = Instant.parse("2026-11-09T03:30:00Z")
        assertFalse(PlaceZones.sameTimeNow(ZoneId.of("Europe/Madrid"), ZoneId.of("Atlantic/Canary"), now))
        assertTrue(PlaceZones.sameTimeNow(ZoneId.of("Europe/Madrid"), ZoneId.of("Europe/Paris"), now))
    }

    @Test
    fun parsesIso6709WithAndWithoutSeconds() {
        val (lat, lon) = PlaceZones.parseIso6709("+4024-00341")!!
        assertEquals(40.4, lat, 0.001)
        assertEquals(-3.6833, lon, 0.001)
        val (lat2, lon2) = PlaceZones.parseIso6709("+404251-0740023")!!
        assertEquals(40.7142, lat2, 0.001)
        assertEquals(-74.0064, lon2, 0.001)
        assertNull(PlaceZones.parseIso6709("nada"))
    }
}
