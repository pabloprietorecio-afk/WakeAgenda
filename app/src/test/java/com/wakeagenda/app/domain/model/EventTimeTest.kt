package com.wakeagenda.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class EventTimeTest {
    private val madrid = ZoneId.of("Europe/Madrid")
    private val label: (ZoneId) -> String = { EventTime.fallbackLabel(it) }

    // Domingo 8/11/2026, 16:20 en Tenerife (UTC+0) = 17:20 en Madrid (UTC+1).
    private val departure = ZonedDateTime.of(2026, 11, 8, 16, 20, 0, 0, ZoneId.of("Atlantic/Canary")).toInstant().toEpochMilli()
    private val flight = Event(title = "Vuelo Tenerife-Madrid", startMillis = departure, timeZone = "Atlantic/Canary")

    @Test
    fun eventInAnotherZoneShowsItsOwnLocalTime() {
        assertEquals("16:20 (Canary)", EventTime.start(flight, madrid, label))
        assertEquals("17:20" to "Madrid", EventTime.deviceEquivalent(flight, madrid, label))
    }

    @Test
    fun eventInTheDeviceZoneIsUnchanged() {
        val local = flight.copy(timeZone = null)
        assertEquals("17:20", EventTime.start(local, madrid, label))
        assertNull(EventTime.deviceEquivalent(local, madrid, label))
        assertEquals("17:20", EventTime.start(flight.copy(timeZone = "Europe/Madrid"), madrid, label))
    }

    @Test
    fun aZoneWithTheSameOffsetIsNotForeign() {
        // París y Madrid tienen la misma hora: no se marca.
        assertNull(EventTime.foreignZone(flight.copy(timeZone = "Europe/Paris"), madrid))
        assertEquals("17:20", EventTime.start(flight.copy(timeZone = "Europe/Paris"), madrid, label))
    }

    @Test
    fun allDayAndInvalidZonesAreIgnored() {
        assertNull(EventTime.foreignZone(flight.copy(allDay = true), madrid))
        assertNull(EventTime.foreignZone(flight.copy(timeZone = "No/Existe"), madrid))
        assertNull(EventTime.foreignZone(flight.copy(timeZone = "  "), madrid))
    }

    @Test
    fun theOffsetIsComparedAtTheEventTime() {
        // En julio Canarias va a UTC+1 y Madrid a UTC+2: sigue habiendo una hora menos.
        val july = ZonedDateTime.of(2026, 7, 10, 9, 0, 0, 0, ZoneId.of("Atlantic/Canary")).toInstant().toEpochMilli()
        assertEquals("09:00 (Canary)", EventTime.start(flight.copy(startMillis = july), madrid, label))
    }

    @Test
    fun fallbackLabelUsesTheCity() {
        assertEquals("Canary", EventTime.fallbackLabel(ZoneId.of("Atlantic/Canary")))
        assertEquals("New York", EventTime.fallbackLabel(ZoneId.of("America/New_York")))
    }
}
