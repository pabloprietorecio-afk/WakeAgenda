package com.wakeagenda.app.domain

import com.wakeagenda.app.data.local.toDomain
import com.wakeagenda.app.data.local.toEntity
import com.wakeagenda.app.domain.model.DEFAULT_EVENT_DURATION_MILLIS
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventListing
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.endTimeMillis
import com.wakeagenda.app.domain.model.Recurrence
import com.wakeagenda.app.domain.model.ReminderOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class AgendaImprovementsTest {

    private val zone = ZoneId.of("Europe/Madrid")

    private fun millis(date: LocalDate, hour: Int = 10) =
        LocalDateTime.of(date, LocalTime.of(hour, 0)).atZone(zone).toInstant().toEpochMilli()

    private fun event(
        id: Long,
        date: LocalDate,
        repeat: EventRepeat = EventRepeat.NONE,
        category: EventCategory = EventCategory.PERSONAL,
        excluded: Set<Long> = emptySet(),
        end: Long = 0L,
    ) = Event(
        id = id, title = "E$id", startMillis = millis(date), category = category,
        repeat = repeat, excludedDays = excluded, endMillis = end,
    )

    private fun dates(list: List<Event>) = list.map { Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() }

    @Test
    fun defaultDurationIsOneHour() {
        val e = event(1, LocalDate.of(2026, 11, 2))
        assertEquals(60 * 60 * 1000L, DEFAULT_EVENT_DURATION_MILLIS)
        assertEquals(e.startMillis + DEFAULT_EVENT_DURATION_MILLIS, e.endTimeMillis)
    }

    @Test
    fun occurrencesKeepTheDuration() {
        val start = LocalDate.of(2026, 11, 2)
        val e = event(1, start, EventRepeat.DAILY, end = millis(start, 12))
        val occ = Recurrence.occurrencesBetween(e, start, start.plusDays(3), zone).last()
        assertEquals(2 * 60 * 60 * 1000L, occ.endTimeMillis - occ.startMillis)
    }

    @Test
    fun excludedDayDisappearsFromSeriesOnly() {
        val start = LocalDate.of(2026, 11, 2)
        val e = event(1, start, EventRepeat.DAILY, excluded = setOf(start.plusDays(2).toEpochDay()))
        val days = dates(Recurrence.occurrencesBetween(e, start, start.plusDays(4), zone))
        assertEquals(listOf(start, start.plusDays(1), start.plusDays(3), start.plusDays(4)), days)
    }

    @Test
    fun nextOccurrenceSkipsExcludedDays() {
        val start = LocalDate.of(2026, 11, 2)
        val e = event(1, start, EventRepeat.DAILY, excluded = setOf(start.toEpochDay(), start.plusDays(1).toEpochDay()))
        val next = Recurrence.nextOccurrence(e, millis(start, 0), zone)
        assertEquals(start.plusDays(2), dates(listOf(next!!)).single())
    }

    @Test
    fun remindersAndExclusionsSurviveTheEntityRoundTrip() {
        val e = event(7, LocalDate.of(2026, 11, 2), EventRepeat.WEEKLY, excluded = setOf(20000L, 20007L), end = millis(LocalDate.of(2026, 11, 2), 11))
            .copy(reminders = listOf(5, 1440))
        val back = e.toEntity().toDomain()
        assertEquals(listOf(5, 1440), back.reminders)
        assertEquals(setOf(20000L, 20007L), back.excludedDays)
        assertEquals(e.endMillis, back.endMillis)
    }

    @Test
    fun noRemindersRoundTripsAsEmpty() {
        val back = event(8, LocalDate.of(2026, 11, 2)).copy(reminders = emptyList()).toEntity().toDomain()
        assertTrue(back.reminders.isEmpty())
    }

    @Test
    fun customReminderCombinesHoursAndMinutes() {
        assertEquals(135, ReminderOptions.minutesOf(2, 15))
        assertEquals(30, ReminderOptions.minutesOf(0, 30))
        assertEquals(59, ReminderOptions.minutesOf(0, 99))
    }

    @Test
    fun listingIsSortedByDateAndHidesPastByDefault() {
        val now = millis(LocalDate.of(2026, 11, 10), 9)
        val past = event(1, LocalDate.of(2026, 11, 1))
        val b = event(2, LocalDate.of(2026, 11, 20))
        val a = event(3, LocalDate.of(2026, 11, 12))
        assertEquals(listOf(3L, 2L), EventListing.build(listOf(past, b, a), now, zone).map { it.id })
        assertEquals(listOf(1L, 3L, 2L), EventListing.build(listOf(past, b, a), now, zone, includePast = true).map { it.id })
    }

    @Test
    fun listingFiltersByCategory() {
        val now = millis(LocalDate.of(2026, 11, 10), 9)
        val work = event(1, LocalDate.of(2026, 11, 12), category = EventCategory.WORK)
        val home = event(2, LocalDate.of(2026, 11, 11))
        assertEquals(listOf(1L), EventListing.build(listOf(work, home), now, zone, EventCategory.WORK).map { it.id })
    }

    @Test
    fun listingShowsEachSeriesOnceAtItsNextOccurrence() {
        val now = millis(LocalDate.of(2026, 11, 10), 9)
        val series = event(1, LocalDate.of(2026, 11, 1), EventRepeat.WEEKLY)
        val list = EventListing.build(listOf(series), now, zone)
        assertEquals(1, list.size)
        assertEquals(LocalDate.of(2026, 11, 15), dates(list).single())
    }

    @Test
    fun finishedSeriesOnlyAppearsWithPast() {
        val now = millis(LocalDate.of(2026, 12, 1), 9)
        val ended = event(1, LocalDate.of(2026, 11, 1), EventRepeat.WEEKLY).copy(repeatUntilEpochDay = LocalDate.of(2026, 11, 20).toEpochDay())
        assertTrue(EventListing.build(listOf(ended), now, zone).isEmpty())
        assertEquals(1, EventListing.build(listOf(ended), now, zone, includePast = true).size)
        assertNull(Recurrence.nextOccurrence(ended, now, zone))
    }

    @Test
    fun customReminderUnitsConvertToMinutes() {
        assertEquals(3, ReminderOptions.minutesOf(3, com.wakeagenda.app.domain.model.ReminderUnit.MINUTES))
        assertEquals(120, ReminderOptions.minutesOf(2, com.wakeagenda.app.domain.model.ReminderUnit.HOURS))
        assertEquals(4320, ReminderOptions.minutesOf(3, com.wakeagenda.app.domain.model.ReminderUnit.DAYS))
        assertEquals(2 * 43_200, ReminderOptions.minutesOf(2, com.wakeagenda.app.domain.model.ReminderUnit.MONTHS))
        assertEquals(ReminderOptions.MAX_REMINDER_MINUTES, ReminderOptions.minutesOf(99, com.wakeagenda.app.domain.model.ReminderUnit.MONTHS))
    }

    @Test
    fun longRemindersAreLabelledInDaysAndMonths() {
        com.wakeagenda.app.i18n.LanguageManager.overrideForTests(com.wakeagenda.app.i18n.AppLanguage.ES)
        try {
            assertEquals("3 días antes", ReminderOptions.label(4320))
            assertEquals("2 meses antes", ReminderOptions.label(2 * 43_200))
            assertEquals("1 mes antes", ReminderOptions.label(43_200))
        } finally {
            com.wakeagenda.app.i18n.LanguageManager.overrideForTests(null)
        }
    }
}
