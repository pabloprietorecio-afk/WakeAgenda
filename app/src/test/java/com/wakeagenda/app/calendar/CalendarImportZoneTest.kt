package com.wakeagenda.app.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

/** La zona horaria de cada evento se trae del calendario del móvil y se conserva al volver a sincronizar. */
class CalendarImportZoneTest {
    private val madrid = ZoneId.of("Europe/Madrid")

    @Test
    fun timedEventKeepsItsCalendarZone() {
        val raw = RawInstance(3, "Vuelo Tenerife-Madrid", 1_794_154_800_000L, false, "Tenerife Norte", null, timeZone = "Atlantic/Canary")
        assertEquals("Atlantic/Canary", CalendarImport.toEvent(raw, madrid).timeZone)
    }

    @Test
    fun allDayBlankAndInvalidZonesAreDropped() {
        assertNull(CalendarImport.eventZone("UTC", allDay = true))
        assertNull(CalendarImport.eventZone("  ", allDay = false))
        assertNull(CalendarImport.eventZone(null, allDay = false))
        assertNull(CalendarImport.eventZone("No/Existe", allDay = false))
        assertEquals("Atlantic/Canary", CalendarImport.eventZone(" Atlantic/Canary ", allDay = false))
    }

    @Test
    fun mergeTakesTheZoneFromTheCalendar() {
        val raw = RawInstance(3, "Vuelo", 1_794_154_800_000L, false, null, null, timeZone = "Atlantic/Canary")
        val old = CalendarImport.toEvent(raw.copy(timeZone = null), madrid).copy(id = 9)
        val merged = CalendarImport.merge(listOf(old), listOf(CalendarImport.toEvent(raw, madrid))).single()
        assertEquals(9L, merged.id)
        assertEquals("Atlantic/Canary", merged.timeZone)
    }
}
