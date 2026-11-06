package com.wakeagenda.app.agenda

import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DaySummaryItemsTest {

    private val zone = ZoneId.of("Europe/Madrid")

    // 6/11/2026 es viernes.
    private fun at(day: Int, hour: Int, minute: Int) = ZonedDateTime.of(2026, 11, day, hour, minute, 0, 0, zone)
    private fun ms(day: Int, hour: Int, minute: Int) = at(day, hour, minute).toInstant().toEpochMilli()

    private val now = at(6, 8, 0)

    @Test
    fun alarmLaterTodayIsShownAndEarlierOneIsNot() {
        val later = Alarm(id = 1, hour = 9, minute = 30, label = "Gimnasio")
        val earlier = Alarm(id = 2, hour = 7, minute = 0, label = "Despertar")
        val plan = DaySummaryItems.build(listOf(later, earlier), emptyList(), now)
        assertEquals(listOf("Gimnasio"), plan.items.map { it.title })
        assertTrue(plan.items.single().isAlarm)
        assertEquals(ms(6, 9, 30), plan.items.single().atMillis)
    }

    @Test
    fun disabledAlarmsAndAlarmsOfOtherDaysAreNotShown() {
        val disabled = Alarm(id = 1, hour = 10, minute = 0, enabled = false)
        val weekdaysOnly = Alarm(id = 2, hour = 10, minute = 0, repeatMode = RepeatMode.WEEKDAYS)
        val saturday = at(7, 8, 0)
        assertTrue(DaySummaryItems.build(listOf(disabled), emptyList(), now).items.isEmpty())
        assertTrue(DaySummaryItems.build(listOf(weekdaysOnly), emptyList(), saturday).items.isEmpty())
    }

    @Test
    fun eventsOfTodayThatHaveNotEndedAreShown() {
        val later = Event(id = 1, title = "Dentista", startMillis = ms(6, 10, 0), endMillis = ms(6, 11, 0))
        val ongoing = Event(id = 2, title = "Reunión", startMillis = ms(6, 7, 30), endMillis = ms(6, 8, 30))
        val ended = Event(id = 3, title = "Desayuno", startMillis = ms(6, 6, 0), endMillis = ms(6, 7, 0))
        val tomorrow = Event(id = 4, title = "Viaje", startMillis = ms(7, 10, 0))
        val plan = DaySummaryItems.build(emptyList(), listOf(later, ongoing, ended, tomorrow), now)
        assertEquals(listOf("Reunión", "Dentista"), plan.items.map { it.title })
        assertFalse(plan.items.any { it.isAlarm })
        // Para abrir la app justo en ese evento al tocarlo.
        assertEquals(listOf(2L, 1L), plan.items.map { it.eventId })
        assertEquals(ms(6, 10, 0), plan.items[1].occurrenceMillis)
    }

    @Test
    fun alarmsDoNotPointToAnEvent() {
        val plan = DaySummaryItems.build(listOf(Alarm(id = 7, hour = 9, minute = 30)), emptyList(), now)
        assertEquals(null, plan.items.single().eventId)
    }

    @Test
    fun allDayEventsGoFirstAndItemsAreSortedByTime() {
        val allDay = Event(
            id = 1, title = "Cumpleaños de Ana", startMillis = ms(6, 9, 0), endMillis = ms(7, 0, 0), allDay = true,
        )
        val event = Event(id = 2, title = "Dentista", startMillis = ms(6, 10, 0), endMillis = ms(6, 11, 0))
        val alarm = Alarm(id = 3, hour = 9, minute = 0, label = "Pastilla")
        val plan = DaySummaryItems.build(listOf(alarm), listOf(event, allDay), now)
        assertEquals(listOf("Cumpleaños de Ana", "Pastilla", "Dentista"), plan.items.map { it.title })
        assertTrue(plan.items.first().allDay)
    }

    @Test
    fun nextChangeIsWhenTheFirstItemGoesAwayOrMidnight() {
        val alarm = Alarm(id = 1, hour = 9, minute = 30)
        val event = Event(id = 2, title = "Dentista", startMillis = ms(6, 10, 0), endMillis = ms(6, 11, 0))
        assertEquals(ms(6, 9, 31), DaySummaryItems.build(listOf(alarm), listOf(event), now).nextChangeMillis)
        assertEquals(ms(7, 0, 0), DaySummaryItems.build(emptyList(), emptyList(), now).nextChangeMillis)
    }

    @Test
    fun keysChangeWhenTheTimeChanges() {
        val a = DaySummaryItems.build(listOf(Alarm(id = 1, hour = 9, minute = 30)), emptyList(), now).items.single()
        val b = DaySummaryItems.build(listOf(Alarm(id = 1, hour = 9, minute = 45)), emptyList(), now).items.single()
        assertTrue(a.key != b.key)
    }
}
