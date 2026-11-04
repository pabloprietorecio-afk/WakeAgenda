package com.wakeagenda.app.calendar

import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventRepeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class ExternalEventRequestTest {
    private val madrid = ZoneId.of("Europe/Madrid")
    private val today = LocalDate.of(2026, 10, 31)

    private fun millis(at: LocalDateTime, zone: ZoneId = madrid) = at.atZone(zone).toInstant().toEpochMilli()

    private fun draft(
        title: String? = "Subasta",
        description: String? = null,
        location: String? = null,
        begin: Long? = null,
        end: Long? = null,
        allDay: Boolean = false,
        rrule: String? = null,
        attendees: List<String> = emptyList(),
        zone: ZoneId = madrid,
    ) = ExternalEventRequest.draft(title, description, location, begin, end, allDay, rrule, attendees, zone, today)

    @Test
    fun timedEventKeepsDayStartAndEndInLocalTime() {
        val d = draft(
            begin = millis(LocalDateTime.of(2026, 11, 5, 16, 49, 30)),
            end = millis(LocalDateTime.of(2026, 11, 5, 17, 49, 30)),
        )
        assertEquals(LocalDate.of(2026, 11, 5), d.date)
        assertEquals(LocalTime.of(16, 49), d.start)
        assertEquals(LocalTime.of(17, 49), d.end)
        assertFalse(d.allDay)
    }

    @Test
    fun missingOrEarlierEndLastsOneHour() {
        val begin = millis(LocalDateTime.of(2026, 11, 5, 10, 0))
        assertEquals(LocalTime.of(11, 0), draft(begin = begin).end)
        assertEquals(LocalTime.of(11, 0), draft(begin = begin, end = begin).end)
        assertEquals(LocalTime.of(11, 0), draft(begin = begin, end = begin - 60_000).end)
    }

    @Test
    fun eventsLongerThanADayKeepTheirRealEndDateAndTime() {
        // Ahora WakeAgenda admite eventos de varios días (p. ej. una reserva de hotel): se conserva el fin real.
        val begin = millis(LocalDateTime.of(2026, 11, 5, 10, 0))
        val end = millis(LocalDateTime.of(2026, 11, 8, 12, 0))
        val d = draft(begin = begin, end = end)
        assertEquals(LocalDate.of(2026, 11, 8), d.endDate)
        assertEquals(LocalTime.of(12, 0), d.end)
        // La duración de un solo día sigue limitada para los cálculos que la usan.
        assertEquals(ExternalEventRequest.MAX_MINUTES, ExternalEventRequest.durationMinutes(begin, end))
    }

    @Test
    fun multiDayAllDayKeepsItsLastDay() {
        val begin = LocalDate.of(2027, 8, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val end = LocalDate.of(2027, 8, 4).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val d = draft(begin = begin, end = end, allDay = true)
        assertEquals(LocalDate.of(2027, 8, 1), d.date)
        assertEquals(LocalDate.of(2027, 8, 3), d.endDate)
    }

    @Test
    fun allDayAtUtcMidnightKeepsItsDateEvenWestOfUtc() {
        val utcMidnight = LocalDate.of(2026, 11, 5).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val newYork = draft(begin = utcMidnight, allDay = true, zone = ZoneId.of("America/New_York"))
        assertEquals(LocalDate.of(2026, 11, 5), newYork.date)
        assertEquals(LocalTime.of(CalendarImport.ALL_DAY_HOUR, 0), newYork.start)
        assertEquals(LocalTime.of(CalendarImport.ALL_DAY_HOUR + 1, 0), newYork.end)
        assertTrue(newYork.allDay)
    }

    @Test
    fun allDayAtLocalMidnightKeepsItsDate() {
        val localMidnight = millis(LocalDate.of(2026, 11, 5).atStartOfDay())
        assertEquals(LocalDate.of(2026, 11, 5), draft(begin = localMidnight, allDay = true).date)
    }

    @Test
    fun withoutBeginTheFormKeepsItsDefaults() {
        val d = draft(begin = null, allDay = true)
        assertNull(d.date)
        assertNull(d.start)
        assertNull(d.end)
        assertFalse(d.allDay)
        assertNull(draft(begin = 0L).date)
        assertNull(draft(begin = -5L).date)
    }

    @Test
    fun simpleRepeatIsKeptAndComplexOneIsReported() {
        val begin = millis(LocalDateTime.of(2026, 11, 3, 18, 0)) // martes
        val weekly = draft(begin = begin, rrule = "FREQ=WEEKLY;INTERVAL=2;COUNT=3")
        assertEquals(EventRepeat.WEEKLY, weekly.repeat)
        assertEquals(2, weekly.repeatEvery)
        assertEquals(LocalDate.of(2026, 12, 1), weekly.repeatUntil)
        assertFalse(weekly.repeatDropped)

        val twoDays = draft(begin = begin, rrule = "FREQ=WEEKLY;BYDAY=TU,TH")
        assertEquals(EventRepeat.NONE, twoDays.repeat)
        assertTrue(twoDays.repeatDropped)

        assertFalse(draft(begin = begin, rrule = "  ").repeatDropped)
    }

    @Test
    fun textsAreCleanedAndCapped() {
        val d = draft(
            title = "  Cierre\nde   subasta \t",
            location = "Calle Mayor 1\nMadrid",
            description = "Línea 1\r\nLínea 2",
        )
        assertEquals("Cierre de subasta", d.title)
        assertEquals("Calle Mayor 1 Madrid", d.location)
        assertEquals("Línea 1\nLínea 2", d.description)
        assertEquals(ExternalEventRequest.MAX_TITLE, draft(title = "x".repeat(500)).title.length)
        assertEquals("", draft(title = null).title)
    }

    @Test
    fun attendeesAreSplitAndFiltered() {
        val d = draft(attendees = listOf("ana@example.com, luis@example.com", "no-es-correo", "ana@example.com"))
        assertEquals(listOf("ana@example.com", "luis@example.com"), d.attendees)
    }

    @Test
    fun categoryIsGuessedFromTheTitle() {
        assertEquals(EventCategory.TRAVEL, draft(title = "Vuelo a Roma").category)
        assertEquals(EventCategory.PERSONAL, draft(title = "Subasta de pintura").category)
    }
}
