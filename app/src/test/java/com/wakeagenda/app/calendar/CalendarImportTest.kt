package com.wakeagenda.app.calendar

import com.wakeagenda.app.domain.model.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class CalendarImportTest {
    private val madrid = ZoneId.of("Europe/Madrid")

    @Test
    fun allDayEventKeepsItsDateInLocalZoneAtNine() {
        val midnightUtc = LocalDate.of(2026, 11, 3).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val raw = RawInstance(1, "Festivo", midnightUtc, true, null, null)
        val local = java.time.Instant.ofEpochMilli(CalendarImport.startMillis(raw, madrid)).atZone(madrid)
        assertEquals(LocalDate.of(2026, 11, 3), local.toLocalDate())
        assertEquals(9, local.hour)
    }

    @Test
    fun timedEventKeepsItsInstant() {
        val raw = RawInstance(2, "Reunión", 1_800_000_000_000L, false, "Oficina", "Notas")
        assertEquals(1_800_000_000_000L, CalendarImport.startMillis(raw, madrid))
    }

    @Test
    fun blankTitleGetsAPlaceholderAndExternalIdIsStable() {
        val raw = RawInstance(7, "  ", 1000L, false, null, null)
        val e = CalendarImport.toEvent(raw, madrid)
        assertEquals("(Sin título)", e.title)
        assertEquals("cal:7:1000", e.externalId)
        assertEquals("", e.location)
    }

    @Test
    fun reimportUpdatesInsteadOfDuplicatingAndKeepsUserData() {
        val old = Event(id = 5, title = "Viejo", startMillis = 1000, location = "A", externalId = "cal:7:1000", reminders = listOf(60), weatherUpdatedAt = 99)
        val incoming = listOf(
            Event(title = "Nuevo", startMillis = 1000, location = "A", externalId = "cal:7:1000"),
            Event(title = "Otro", startMillis = 2000, externalId = "cal:8:2000"),
            Event(title = "Otro repetido", startMillis = 2000, externalId = "cal:8:2000"),
        )
        val merged = CalendarImport.merge(listOf(old), incoming)
        assertEquals(2, merged.size)
        val updated = merged.first { it.externalId == "cal:7:1000" }
        assertEquals(5L, updated.id)
        assertEquals("Nuevo", updated.title)
        assertEquals(listOf(60), updated.reminders)
        assertEquals(99L, updated.weatherUpdatedAt)
        assertNotNull(merged.first { it.externalId == "cal:8:2000" })
        assertEquals(0L, merged.first { it.externalId == "cal:8:2000" }.id)
    }

    @Test
    fun changedTimeInvalidatesStoredWeather() {
        val old = Event(id = 5, title = "X", startMillis = 1000, externalId = "cal:1:1000", weatherUpdatedAt = 99)
        val moved = Event(title = "X", startMillis = 5000, externalId = "cal:1:1000")
        assertEquals(0L, CalendarImport.merge(listOf(old), listOf(moved)).single().weatherUpdatedAt)
    }

    @Test
    fun eventsGoneFromThePhoneCalendarAreRemovedOnlyInsideTheReadWindow() {
        val stays = Event(id = 1, title = "A", startMillis = 1500, externalId = "cal:1:1500")
        val gone = Event(id = 2, title = "B", startMillis = 1600, externalId = "cal:2:1600")
        val movedOldCopy = Event(id = 3, title = "C", startMillis = 1700, externalId = "cal:3:1700")
        val beforeWindow = Event(id = 4, title = "D", startMillis = 500, externalId = "cal:4:500")
        val afterWindow = Event(id = 5, title = "E", startMillis = 3000, externalId = "cal:5:3000")
        val manual = Event(id = 6, title = "F", startMillis = 1800)
        val incoming = listOf(
            Event(title = "A", startMillis = 1500, externalId = "cal:1:1500"),
            Event(title = "C", startMillis = 1900, externalId = "cal:3:1900"),
        )
        val stale = CalendarImport.staleIds(listOf(stays, gone, movedOldCopy, beforeWindow, afterWindow, manual), incoming, 1000, 2000)
        assertEquals(listOf(2L, 3L), stale)
    }

    @Test
    fun onlyTheNearestFutureEventsGetAReminder() {
        val events = listOf(
            Event(title = "pasado", startMillis = 500, externalId = "cal:1:500"),
            Event(title = "lejano", startMillis = 9000, externalId = "cal:2:9000"),
            Event(title = "cercano", startMillis = 2000, externalId = "cal:3:2000"),
            Event(title = "medio", startMillis = 5000, externalId = "cal:4:5000"),
        )
        val budget = CalendarImport.reminderBudget(events, nowMillis = 1000, max = 2)
        assertEquals(listOf("cal:3:2000", "cal:4:5000"), budget.map { it.externalId })
    }

    @Test
    fun unchangedEventStaysEqualAfterMergeSoItIsNotRewritten() {
        val old = Event(id = 5, title = "X", startMillis = 1000, location = "A", description = "n", externalId = "cal:1:1000")
        val same = Event(title = "X", startMillis = 1000, location = "A", description = "n", externalId = "cal:1:1000")
        assertEquals(old, CalendarImport.merge(listOf(old), listOf(same)).single())
    }

    @Test
    fun categoryIsGuessedFromTitleWords() {
        val f = CalendarImport::categoryFor
        org.junit.Assert.assertEquals(com.wakeagenda.app.domain.model.EventCategory.BIRTHDAY, f("Cumpleaños de Ana"))
        org.junit.Assert.assertEquals(com.wakeagenda.app.domain.model.EventCategory.HEALTH, f("Cita médica 10:30"))
        org.junit.Assert.assertEquals(com.wakeagenda.app.domain.model.EventCategory.HEALTH, f("Dentista"))
        org.junit.Assert.assertEquals(com.wakeagenda.app.domain.model.EventCategory.WORK, f("Reunión equipo"))
        org.junit.Assert.assertEquals(com.wakeagenda.app.domain.model.EventCategory.TRAVEL, f("Vuelo a Roma"))
        org.junit.Assert.assertEquals(com.wakeagenda.app.domain.model.EventCategory.STUDIES, f("Curso fármacos PAM"))
        org.junit.Assert.assertEquals(com.wakeagenda.app.domain.model.EventCategory.FAMILY, f("Comida con mamá"))
        org.junit.Assert.assertEquals(com.wakeagenda.app.domain.model.EventCategory.ANNIVERSARY, f("Aniversario de boda"))
        org.junit.Assert.assertEquals(com.wakeagenda.app.domain.model.EventCategory.PERSONAL, f("Aperitivo casa?"))
        org.junit.Assert.assertEquals(com.wakeagenda.app.domain.model.EventCategory.PERSONAL, f("Entrenamiento"))
    }
}
