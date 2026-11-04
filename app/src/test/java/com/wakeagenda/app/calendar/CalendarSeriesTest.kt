package com.wakeagenda.app.calendar

import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.lastDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class CalendarSeriesTest {
    private val madrid = ZoneId.of("Europe/Madrid")
    private val start = LocalDate.of(2026, 3, 9) // lunes

    private fun rule(text: String, date: LocalDate = start, allDay: Boolean = false) = CalendarImport.parseRule(text, date, madrid, allDay)

    @Test fun yearlyRuleIsKept() {
        val r = rule("FREQ=YEARLY;INTERVAL=1")!!
        assertEquals(EventRepeat.YEARLY, r.repeat)
        assertEquals(1, r.every)
        assertNull(r.untilEpochDay)
    }

    @Test fun intervalAndRedundantPartsAreAccepted() {
        assertEquals(2, rule("FREQ=WEEKLY;INTERVAL=2")!!.every)
        // Google añade a veces el día de la semana o del mes de la fecha de inicio: sigue siendo la misma regla.
        assertNotNull(rule("FREQ=WEEKLY;BYDAY=MO"))
        assertNotNull(rule("FREQ=MONTHLY;BYMONTHDAY=9"))
        assertNotNull(rule("FREQ=YEARLY;BYMONTH=3;BYMONTHDAY=9"))
        assertNotNull(rule("RRULE:FREQ=DAILY;WKST=MO"))
    }

    @Test fun rulesThatWouldLoseInformationAreNotImportedAsSeries() {
        assertNull(rule("FREQ=WEEKLY;BYDAY=MO,WE"))
        assertNull(rule("FREQ=WEEKLY;BYDAY=TU"))
        assertNull(rule("FREQ=MONTHLY;BYDAY=2TU"))
        assertNull(rule("FREQ=MONTHLY;BYMONTHDAY=15"))
        assertNull(rule("FREQ=YEARLY;BYMONTH=4"))
        assertNull(rule("FREQ=DAILY;BYDAY=MO,TU"))
        assertNull(rule("FREQ=HOURLY"))
        assertNull(rule("FREQ=MONTHLY;BYSETPOS=-1;BYDAY=MO"))
        assertNull(rule("FREQ=DAILY;INTERVAL=0"))
        assertNull(rule("nonsense"))
    }

    @Test fun countBecomesTheDateOfTheLastOccurrence() {
        // Tres lunes seguidos: 9, 16 y 23 de marzo.
        assertEquals(LocalDate.of(2026, 3, 23).toEpochDay(), rule("FREQ=WEEKLY;COUNT=3")!!.untilEpochDay)
        assertEquals(LocalDate.of(2028, 3, 9).toEpochDay(), rule("FREQ=YEARLY;COUNT=3")!!.untilEpochDay)
    }

    @Test fun untilIsReadInTheUsersZone() {
        // 23:59:59 locales del 31 de diciembre = 22:59:59 UTC del mismo día.
        assertEquals(LocalDate.of(2026, 12, 31).toEpochDay(), rule("FREQ=DAILY;UNTIL=20261231T225959Z")!!.untilEpochDay)
        assertEquals(LocalDate.of(2026, 12, 31).toEpochDay(), rule("FREQ=DAILY;UNTIL=20261231")!!.untilEpochDay)
    }

    @Test fun theEarlierOfUntilAndCountWins() {
        val r = rule("FREQ=DAILY;COUNT=100;UNTIL=20260312T000000Z")!!
        assertTrue(r.untilEpochDay!! <= LocalDate.of(2026, 3, 12).toEpochDay())
    }

    @Test fun appRulesSurviveTheRoundTripThroughTheDeviceFormat() {
        for (repeat in listOf(EventRepeat.DAILY, EventRepeat.WEEKLY, EventRepeat.MONTHLY, EventRepeat.YEARLY)) {
            for (until in listOf<Long?>(null, LocalDate.of(2027, 1, 1).toEpochDay(), LocalDate.of(2026, 10, 25).toEpochDay())) {
                val text = CalendarExport.rrule(repeat, 3, until, madrid)!!
                val back = rule(text)!!
                assertEquals(repeat, back.repeat)
                assertEquals(3, back.every)
                assertEquals(until, back.untilEpochDay)
            }
        }
    }

    @Test fun durationsInRfcFormats() {
        assertEquals(3_600_000L, CalendarImport.parseDurationMillis("P3600S"))
        assertEquals(3_600_000L, CalendarImport.parseDurationMillis("PT1H"))
        assertEquals(5_400_000L, CalendarImport.parseDurationMillis("PT1H30M"))
        assertEquals(86_400_000L, CalendarImport.parseDurationMillis("P1D"))
        assertEquals(7 * 86_400_000L, CalendarImport.parseDurationMillis("P1W"))
        assertEquals(0L, CalendarImport.parseDurationMillis(null))
        assertEquals(0L, CalendarImport.parseDurationMillis("basura"))
    }

    @Test fun yearlyAllDaySeriesKeepsItsRepetition() {
        val midnightUtc = LocalDate.of(1990, 5, 20).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val raw = RawSeries(11, "Cumpleaños Ana", midnightUtc, true, null, null, "FREQ=YEARLY;INTERVAL=1")
        val e = CalendarImport.seriesToEvent(raw, madrid)!!
        assertEquals(EventRepeat.YEARLY, e.repeat)
        assertEquals(1, e.repeatEvery)
        assertEquals("cal:11:series", e.externalId)
        val local = java.time.Instant.ofEpochMilli(e.startMillis).atZone(madrid)
        assertEquals(LocalDate.of(1990, 5, 20), local.toLocalDate())
        assertEquals(9, local.hour)
        assertEquals(emptyList<Int>(), e.reminders)
    }

    @Test fun timedSeriesKeepsDurationRemindersAndExcludedDays() {
        val begin = LocalDate.of(2026, 3, 9).atTime(10, 0).atZone(madrid).toInstant().toEpochMilli()
        val skipped = LocalDate.of(2026, 3, 16).atTime(10, 0).atZone(madrid).toInstant().toEpochMilli()
        val cancelled = LocalDate.of(2026, 3, 23).atTime(10, 0).atZone(madrid).toInstant().toEpochMilli()
        val raw = RawSeries(
            12, "Clase", begin, false, "Aula", "Notas", "FREQ=WEEKLY;INTERVAL=1", durationMillis = 5_400_000L,
            exdate = "20260316T090000Z", exceptionTimes = listOf(cancelled), reminderMinutes = listOf(30),
        )
        val e = CalendarImport.seriesToEvent(raw, madrid)!!
        assertEquals(begin + 5_400_000L, e.endMillis)
        assertEquals(listOf(30), e.reminders)
        assertEquals(
            setOf(LocalDate.of(2026, 3, 16).toEpochDay(), LocalDate.of(2026, 3, 23).toEpochDay()),
            e.excludedDays,
        )
        assertNotEquals(skipped, 0L)
    }

    @Test fun unsupportedSeriesFallBackToSingleOccurrences() {
        val raw = RawSeries(13, "Gimnasio", 1_800_000_000_000L, false, null, null, "FREQ=WEEKLY;BYDAY=MO,WE")
        assertNull(CalendarImport.seriesToEvent(raw, madrid))
    }

    @Test fun instanceKeepsItsEndTimeAndAllDayKeepsItsWholeDays() {
        val timed = RawInstance(1, "Reunión", 1_800_000_000_000L, false, null, null, endMillis = 1_800_000_000_000L + 2 * 3_600_000L)
        assertEquals(1_800_000_000_000L + 2 * 3_600_000L, CalendarImport.toEvent(timed, madrid).endMillis)
        assertEquals(false, CalendarImport.toEvent(timed, madrid).allDay)
        // Todo el día del 1 al 3 de agosto de 2027 (Android: medianoche UTC del 1 a medianoche UTC del 4).
        val begin = java.time.LocalDate.of(2027, 8, 1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val allDay = RawInstance(2, "Vacaciones", begin, true, null, null, endMillis = begin + 3 * 86_400_000L)
        val e = CalendarImport.toEvent(allDay, madrid)
        assertEquals(true, e.allDay)
        assertEquals(java.time.LocalDate.of(2027, 8, 4).atStartOfDay(madrid).toInstant().toEpochMilli(), e.endMillis)
        assertEquals(java.time.LocalDate.of(2027, 8, 3), e.lastDate(madrid))
    }

    @Test fun staleSeriesAndTheirOldLooseOccurrencesAreRemoved() {
        val series = Event(id = 1, title = "S", startMillis = 100, externalId = "cal:5:series", repeat = EventRepeat.YEARLY)
        val keptSeries = Event(id = 2, title = "K", startMillis = 100, externalId = "cal:6:series", repeat = EventRepeat.YEARLY)
        val oldOccurrence = Event(id = 3, title = "S", startMillis = 50, externalId = "cal:7:50") // pasada: fuera de la ventana
        val other = Event(id = 4, title = "O", startMillis = 60, externalId = "cal:8:60")
        val incoming = listOf(keptSeries)
        val stale = CalendarImport.staleIds(listOf(series, keptSeries, oldOccurrence, other), incoming, 1000, 2000, seriesDeviceIds = setOf(7L))
        assertEquals(setOf(1L, 3L), stale.toSet())
    }

    @Test fun remindersAreBudgetedByNextOccurrenceSoOldSeriesStillGetThem() {
        val now = LocalDate.of(2026, 10, 28).atTime(12, 0).atZone(madrid).toInstant().toEpochMilli()
        val yearly = Event(
            id = 1, title = "Cumple", startMillis = LocalDate.of(1990, 11, 2).atTime(9, 0).atZone(madrid).toInstant().toEpochMilli(),
            repeat = EventRepeat.YEARLY, externalId = "cal:1:series",
        )
        val single = Event(id = 2, title = "Cita", startMillis = now + 86_400_000L, externalId = "cal:2:1")
        val past = Event(id = 3, title = "Pasado", startMillis = now - 86_400_000L, externalId = "cal:3:1")
        val budget = CalendarImport.reminderBudget(listOf(single, past, yearly), now, max = 5, zone = madrid)
        // Por orden de la próxima ocurrencia: la cita de mañana y después el cumpleaños del 2 de noviembre.
        assertEquals(listOf(2L, 1L), budget.map { it.id })
        assertEquals(listOf(2L), CalendarImport.reminderBudget(listOf(single, past, yearly), now, max = 1, zone = madrid).map { it.id })
        // El cumpleaños, con inicio en 1990, entra en el presupuesto aunque su fecha original sea pasada.
        assertTrue(CalendarImport.reminderBudget(listOf(yearly), now, max = 1, zone = madrid).any { it.id == 1L })
    }

    @Test fun exdateRoundTripsToTheSameDays() {
        val startMillis = LocalDate.of(2026, 3, 9).atTime(23, 30).atZone(madrid).toInstant().toEpochMilli()
        val days = setOf(LocalDate.of(2026, 3, 16).toEpochDay(), LocalDate.of(2026, 10, 26).toEpochDay())
        val text = CalendarExport.exdate(days, startMillis, madrid)!!
        assertEquals(days, CalendarImport.parseExdates(text, madrid, false))
        assertNull(CalendarExport.exdate(emptySet(), startMillis, madrid))
    }

    @Test fun extendedFingerprintSeesEndRepeatAndExcludedDays() {
        val base = Event(id = 1, title = "A", startMillis = 1_000_000L, repeat = EventRepeat.YEARLY)
        val fp = CalendarExport.fingerprintV2(base)
        assertFalse(CalendarExport.isLegacy(fp))
        assertNotEquals(fp, CalendarExport.fingerprintV2(base.copy(endMillis = 1_000_000L + 2 * 3_600_000L)))
        assertNotEquals(fp, CalendarExport.fingerprintV2(base.copy(repeat = EventRepeat.MONTHLY)))
        assertNotEquals(fp, CalendarExport.fingerprintV2(base.copy(excludedDays = setOf(20_000L))))
        // La duración por defecto (sin fin indicado) y una hora explícita son lo mismo.
        assertEquals(fp, CalendarExport.fingerprintV2(base.copy(endMillis = 1_000_000L + 3_600_000L)))
        // Los días excluidos de un evento que no se repite no cuentan.
        val single = base.copy(repeat = EventRepeat.NONE)
        assertEquals(CalendarExport.fingerprintV2(single), CalendarExport.fingerprintV2(single.copy(excludedDays = setOf(5L))))
    }

    @Test fun legacyFingerprintsAreRecognisedAndComparedInTheirOwnFormat() {
        val e = Event(id = 1, title = "A", startMillis = 1000L)
        val legacy = CalendarExport.fingerprint(e)
        assertTrue(CalendarExport.isLegacy(legacy))
        assertEquals(legacy, CalendarExport.fingerprintLike(legacy, e))
        assertEquals(CalendarExport.fingerprintV2(e), CalendarExport.fingerprintLike(CalendarExport.fingerprintV2(e), e))
    }

    @Test fun presetRemindersAreKeptAndOnlyTheFirstCustomOneSurvives() {
        // 45 y 10 no son opciones fijas: de ellas se queda la primera del original (45), más las fijas (30 y 60).
        val raw = RawInstance(1, "X", 1_800_000_000_000L, false, null, null, reminderMinutes = listOf(45, 30, 10, 60))
        assertEquals(listOf(30, 45, 60), CalendarImport.remindersFor(raw))
        val order = RawInstance(2, "Y", 1_800_000_000_000L, false, null, null, reminderMinutes = listOf(10, 45))
        assertEquals(listOf(10), CalendarImport.remindersFor(order))
    }

    @Test fun aSingleCustomReminderIsKeptAsIs() {
        val raw = RawInstance(3, "Z", 1_800_000_000_000L, false, null, null, reminderMinutes = listOf(10))
        assertEquals(listOf(10), CalendarImport.remindersFor(raw))
    }

    @Test fun originalIntervalIsRespected() {
        val begin = LocalDate.of(2026, 11, 5).atTime(2, 0).atZone(madrid).toInstant().toEpochMilli()
        val end = LocalDate.of(2026, 11, 5).atTime(18, 0).atZone(madrid).toInstant().toEpochMilli()
        val e = CalendarImport.toEvent(RawInstance(4, "Largo", begin, false, null, null, endMillis = end), madrid)
        assertEquals(begin, e.startMillis)
        assertEquals(end, e.endMillis)
    }

    @Test fun customStepperStartsFromTheFirstCustomReminder() {
        assertEquals(10 to com.wakeagenda.app.domain.model.ReminderUnit.MINUTES, com.wakeagenda.app.ui.agenda.customStart(listOf(10, 60)))
        assertEquals(2 to com.wakeagenda.app.domain.model.ReminderUnit.HOURS, com.wakeagenda.app.ui.agenda.customStart(listOf(15, 120)))
        assertEquals(3 to com.wakeagenda.app.domain.model.ReminderUnit.DAYS, com.wakeagenda.app.ui.agenda.customStart(listOf(4320)))
        assertEquals(1 to com.wakeagenda.app.domain.model.ReminderUnit.MINUTES, com.wakeagenda.app.ui.agenda.customStart(listOf(15, 60)))
    }
}
