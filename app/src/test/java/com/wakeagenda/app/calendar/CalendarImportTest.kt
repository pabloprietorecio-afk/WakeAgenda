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
        val old = Event(id = 5, title = "Viejo", startMillis = 1000, location = "A", externalId = "cal:7:1000", reminderMinutes = 60, weatherUpdatedAt = 99)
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
        assertEquals(60, updated.reminderMinutes)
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
