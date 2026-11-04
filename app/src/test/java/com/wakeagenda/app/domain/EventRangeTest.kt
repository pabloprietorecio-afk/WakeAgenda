package com.wakeagenda.app.domain

import com.wakeagenda.app.calendar.CalendarExport
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventRange
import com.wakeagenda.app.domain.model.EventRangeRules
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.EventStorage
import com.wakeagenda.app.domain.model.QuickRange
import com.wakeagenda.app.domain.model.Recurrence
import com.wakeagenda.app.domain.model.covers
import com.wakeagenda.app.domain.model.dayCount
import com.wakeagenda.app.domain.model.isBanner
import com.wakeagenda.app.domain.model.lastDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class EventRangeTest {
    private val madrid = ZoneId.of("Europe/Madrid")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0) = LocalDateTime.of(y, m, d, h, min)
    private fun millis(t: LocalDateTime) = t.atZone(madrid).toInstant().toEpochMilli()

    @Test fun newEventEndsOneHourLaterOnTheSameDay() {
        val r = EventRangeRules.newEvent(LocalDate.of(2027, 8, 1), LocalTime.of(14, 25))
        assertEquals(at(2027, 8, 1, 15), r.start)
        assertEquals(at(2027, 8, 1, 16), r.end)
        // A las 23:xx no salta al día siguiente.
        val late = EventRangeRules.newEvent(LocalDate.of(2027, 8, 1), LocalTime.of(23, 10))
        assertEquals(LocalDate.of(2027, 8, 1), late.endDate)
        assertTrue(late.end.isAfter(late.start))
    }

    @Test fun movingStartPastTheEndKeepsTheDuration() {
        val hotel = EventRange(at(2027, 8, 1, 15), at(2027, 8, 10, 12))
        // Caso 1/2: el inicio pasa a ser posterior al fin → el fin se recoloca con la misma duración.
        val moved = EventRangeRules.withStart(hotel, at(2027, 8, 12, 15), endLinked = false)
        assertEquals(at(2027, 8, 21, 12), moved.end)
        // Si el inicio sigue antes del fin, el fin elegido se respeta.
        val earlier = EventRangeRules.withStart(hotel, at(2027, 8, 2, 15), endLinked = false)
        assertEquals(at(2027, 8, 10, 12), earlier.end)
    }

    @Test fun untouchedEndFollowsTheStart() {
        val r = EventRange(at(2027, 3, 1, 10), at(2027, 3, 1, 11))
        val moved = EventRangeRules.withStart(r, at(2027, 3, 5, 18), endLinked = true)
        assertEquals(at(2027, 3, 5, 19), moved.end)
    }

    @Test fun endBeforeStartIsFixedSilently() {
        val r = EventRange(at(2027, 3, 1, 10), at(2027, 3, 1, 11))
        val fixed = EventRangeRules.withEnd(r, at(2027, 3, 1, 9))
        assertTrue(fixed.end.isAfter(fixed.start))
        assertEquals(at(2027, 3, 1, 11), fixed.end)
    }

    @Test fun allDayKeepsDatesAndTogglingBackGivesAnHour() {
        val r = EventRange(at(2027, 8, 1, 10), at(2027, 8, 1, 10))
        val allDay = EventRangeRules.withAllDay(r, true)
        assertTrue(allDay.allDay)
        assertEquals(LocalDate.of(2027, 8, 1), allDay.endDate)
        val timed = EventRangeRules.withAllDay(allDay, false)
        assertEquals(at(2027, 8, 1, 11), timed.end)
    }

    @Test fun quickRangesPickTheRightDays() {
        val wednesday = LocalDate.of(2026, 11, 4)
        val base = EventRange(at(2026, 11, 4, 10), at(2026, 11, 4, 11))
        val tomorrow = EventRangeRules.quick(QuickRange.TOMORROW, wednesday, base)
        assertEquals(at(2026, 11, 5, 10), tomorrow.start)
        assertEquals(at(2026, 11, 5, 11), tomorrow.end)
        val weekend = EventRangeRules.quick(QuickRange.WEEKEND, wednesday, base)
        assertTrue(weekend.allDay)
        assertEquals(LocalDate.of(2026, 11, 7), weekend.startDate)
        assertEquals(LocalDate.of(2026, 11, 8), weekend.endDate)
        val thisWeek = EventRangeRules.quick(QuickRange.THIS_WEEK, wednesday, base)
        assertEquals(wednesday, thisWeek.startDate)
        assertEquals(LocalDate.of(2026, 11, 8), thisWeek.endDate)
        val next = EventRangeRules.quick(QuickRange.NEXT_WEEK, wednesday, base)
        assertEquals(LocalDate.of(2026, 11, 9), next.startDate)
        assertEquals(LocalDate.of(2026, 11, 15), next.endDate)
        assertEquals(QuickRange.WEEKEND, EventRangeRules.matching(weekend, wednesday))
    }

    @Test fun hotelStayCoversEveryDayAsOneBanner() {
        val r = EventRange(at(2027, 8, 1, 15), at(2027, 8, 10, 12))
        val e = Event(title = "Hotel", startMillis = EventStorage.startMillis(r, madrid), endMillis = EventStorage.endMillis(r, madrid))
        assertEquals(10, e.dayCount(madrid))
        assertTrue(e.isBanner(madrid))
        assertTrue(e.covers(LocalDate.of(2027, 8, 5), madrid))
        assertFalse(e.covers(LocalDate.of(2027, 8, 11), madrid))
        // Aparece en un día intermedio aunque haya empezado antes de ese día.
        assertEquals(1, Recurrence.occurrencesOn(listOf(e), LocalDate.of(2027, 8, 6), madrid).size)
    }

    @Test fun allDayStorageRoundTrips() {
        val r = EventRange(at(2027, 8, 1, 9), at(2027, 8, 3, 10), allDay = true)
        val e = Event(title = "Vacaciones", startMillis = EventStorage.startMillis(r, madrid), endMillis = EventStorage.endMillis(r, madrid), allDay = true)
        assertEquals(LocalDate.of(2027, 8, 3), e.lastDate(madrid))
        val back = EventStorage.rangeOf(e, madrid)
        assertTrue(back.allDay)
        assertEquals(LocalDate.of(2027, 8, 1), back.startDate)
        assertEquals(LocalDate.of(2027, 8, 3), back.endDate)
    }

    @Test fun shortOvernightEventIsNotABanner() {
        val e = Event(title = "Guardia", startMillis = millis(at(2027, 3, 1, 22)), endMillis = millis(at(2027, 3, 2, 6)))
        assertFalse(e.isBanner(madrid))
        assertTrue(e.covers(LocalDate.of(2027, 3, 2), madrid))
        // Acabar justo a medianoche no ocupa el día siguiente.
        val toMidnight = Event(title = "Cena", startMillis = millis(at(2027, 3, 1, 23)), endMillis = millis(at(2027, 3, 2, 0)))
        assertEquals(1, toMidnight.dayCount(madrid))
    }

    @Test fun weeklyMultiDayOccurrenceKeepsItsWallClockEndAcrossDst() {
        // Del viernes 15:00 al domingo 12:00, cada semana; el 28/29 de marzo de 2027 cambia la hora en Madrid.
        val e = Event(
            title = "Finde", startMillis = millis(at(2027, 3, 19, 15)), endMillis = millis(at(2027, 3, 21, 12)),
            repeat = EventRepeat.WEEKLY,
        )
        val occ = Recurrence.occurrencesOn(listOf(e), LocalDate.of(2027, 3, 27), madrid).single()
        assertEquals(millis(at(2027, 3, 28, 12)), occ.endMillis)
        // Un día intermedio de una ocurrencia también la incluye.
        assertEquals(1, Recurrence.occurrencesOn(listOf(e), LocalDate.of(2027, 4, 3), madrid).size)
    }

    @Test fun allDayRemindersAreCountedFromMidnightOnTheDeviceCopy() {
        // «A la hora del evento» (9:00) → -540; «1 día antes» (9:00 del día anterior) → 900.
        assertEquals(listOf(-540, 900), CalendarExport.deviceReminders(listOf(0, 1440), allDay = true))
        assertEquals(listOf(0, 1440), CalendarExport.deviceReminders(listOf(0, 1440)))
    }
}
