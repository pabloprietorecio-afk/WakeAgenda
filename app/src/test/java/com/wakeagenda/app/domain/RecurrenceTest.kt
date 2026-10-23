package com.wakeagenda.app.domain

import com.wakeagenda.app.data.local.toDomain
import com.wakeagenda.app.data.local.toEntity
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.Recurrence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class RecurrenceTest {

    private val zone = ZoneId.of("Europe/Madrid")

    private fun event(
        date: LocalDate,
        repeat: EventRepeat,
        every: Int = 1,
        until: LocalDate? = null,
        hour: Int = 10,
    ) = Event(
        id = 1, title = "Cita",
        startMillis = LocalDateTime.of(date, java.time.LocalTime.of(hour, 0)).atZone(zone).toInstant().toEpochMilli(),
        repeat = repeat, repeatEvery = every, repeatUntilEpochDay = until?.toEpochDay(),
    )

    private fun dates(list: List<Event>) = list.map { java.time.Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() }

    @Test
    fun noRepeatBehavesLikeBefore() {
        val e = event(LocalDate.of(2026, 3, 10), EventRepeat.NONE)
        assertEquals(listOf(e), Recurrence.occurrencesBetween(e, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), zone))
        assertTrue(Recurrence.occurrencesBetween(e, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30), zone).isEmpty())
    }

    @Test
    fun everyThreeDays() {
        val e = event(LocalDate.of(2026, 1, 1), EventRepeat.DAILY, 3)
        val d = dates(Recurrence.occurrencesBetween(e, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 10), zone))
        assertEquals(listOf(1, 4, 7, 10).map { LocalDate.of(2026, 1, it) }, d)
    }

    @Test
    fun everyTwoWeeks() {
        val e = event(LocalDate.of(2026, 1, 5), EventRepeat.WEEKLY, 2)
        val d = dates(Recurrence.occurrencesBetween(e, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 1), zone))
        assertEquals(listOf(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 19)), d)
    }

    @Test
    fun dayThirtyOneOfEveryMonthUsesLastDayInShortMonths() {
        val e = event(LocalDate.of(2026, 1, 31), EventRepeat.MONTHLY)
        val d = dates(Recurrence.occurrencesBetween(e, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 4, 30), zone))
        assertEquals(
            listOf(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31), LocalDate.of(2026, 4, 30)),
            d,
        )
    }

    @Test
    fun yearlyOnLeapDay() {
        val e = event(LocalDate.of(2024, 2, 29), EventRepeat.YEARLY)
        val d = dates(Recurrence.occurrencesBetween(e, LocalDate.of(2025, 1, 1), LocalDate.of(2028, 12, 31), zone))
        assertEquals(
            listOf(LocalDate.of(2025, 2, 28), LocalDate.of(2026, 2, 28), LocalDate.of(2027, 2, 28), LocalDate.of(2028, 2, 29)),
            d,
        )
    }

    @Test
    fun endDateStopsTheSeries() {
        val e = event(LocalDate.of(2026, 1, 1), EventRepeat.DAILY, until = LocalDate.of(2026, 1, 5))
        assertEquals(5, Recurrence.occurrencesBetween(e, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31), zone).size)
        assertNull(Recurrence.nextOccurrence(e, LocalDate.of(2026, 1, 6).atStartOfDay(zone).toInstant().toEpochMilli(), zone))
    }

    @Test
    fun farFutureRangeIsFoundDirectly() {
        val e = event(LocalDate.of(2020, 1, 1), EventRepeat.DAILY)
        val list = Recurrence.occurrencesBetween(e, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 3), zone)
        assertEquals(3, list.size)
        assertEquals(LocalDate.of(2020, 1, 1).toEpochDay(), java.time.Instant.ofEpochMilli(list[0].seriesStartMillis).atZone(zone).toLocalDate().toEpochDay())
    }

    @Test
    fun nextOccurrenceSkipsPastOnes() {
        val e = event(LocalDate.of(2026, 1, 1), EventRepeat.WEEKLY)
        val after = LocalDate.of(2026, 1, 3).atStartOfDay(zone).toInstant().toEpochMilli()
        val next = Recurrence.nextOccurrence(e, after, zone)
        assertNotNull(next)
        assertEquals(LocalDate.of(2026, 1, 8), dates(listOf(next!!)).first())
        val none = event(LocalDate.of(2026, 1, 1), EventRepeat.NONE)
        assertNull(Recurrence.nextOccurrence(none, after, zone))
    }

    @Test
    fun wallClockTimeSurvivesDaylightSavingChange() {
        val e = event(LocalDate.of(2026, 3, 20), EventRepeat.WEEKLY)
        val list = Recurrence.occurrencesBetween(e, LocalDate.of(2026, 3, 20), LocalDate.of(2026, 4, 10), zone)
        assertEquals(4, list.size)
        list.forEach { assertEquals(10, java.time.Instant.ofEpochMilli(it.startMillis).atZone(zone).hour) }
    }

    @Test
    fun describesTheRepetitionInSpanish() {
        assertEquals("Se repite todos los días", Recurrence.describe(EventRepeat.DAILY, 1, LocalDate.of(2026, 1, 5)))
        assertEquals("Se repite cada 2 semanas (los lunes)", Recurrence.describe(EventRepeat.WEEKLY, 2, LocalDate.of(2026, 1, 5)))
        assertEquals("Se repite el día 15 de cada mes", Recurrence.describe(EventRepeat.MONTHLY, 1, LocalDate.of(2026, 1, 15)))
        assertTrue(Recurrence.describe(EventRepeat.MONTHLY, 1, LocalDate.of(2026, 1, 31))!!.contains("meses más cortos"))
        assertEquals("Se repite cada semana (los sábados)", Recurrence.describe(EventRepeat.WEEKLY, 1, LocalDate.of(2026, 1, 3)))
        assertNull(Recurrence.describe(EventRepeat.NONE, 1, LocalDate.of(2026, 1, 5)))
    }

    @Test
    fun repetitionSurvivesStorage() {
        val e = event(LocalDate.of(2026, 1, 5), EventRepeat.MONTHLY, 2, LocalDate.of(2027, 1, 1))
        val back = e.toEntity().toDomain()
        assertEquals(EventRepeat.MONTHLY, back.repeat)
        assertEquals(2, back.repeatEvery)
        assertEquals(e.repeatUntilEpochDay, back.repeatUntilEpochDay)
        assertEquals(EventRepeat.NONE, e.toEntity().copy(repeatUnit = "???").toDomain().repeat)
    }
}
