package com.wakeagenda.app.domain

import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.Recurrence
import com.wakeagenda.app.domain.model.atOccurrence
import com.wakeagenda.app.domain.model.covers
import com.wakeagenda.app.domain.model.dayCount
import com.wakeagenda.app.domain.model.hasImpossibleSpan
import com.wakeagenda.app.domain.model.startDate
import com.wakeagenda.app.domain.model.withSaneEnd
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cumpleaños anuales que llegaban de un calendario del móvil «durando» años: aparecían todos los días de la agenda
 * («+37 más», «Día 679 de 733»). Un evento que se repite no puede durar lo que tarda en repetirse.
 */
class ImpossibleSpanTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private fun at(date: LocalDate, hour: Int = 9) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    private fun midnight(date: LocalDate) = date.atStartOfDay(zone).toInstant().toEpochMilli()

    private val birthday = Event(
        title = "José Luque - Cumpleaños",
        startMillis = at(LocalDate.of(2024, 12, 27)),
        endMillis = midnight(LocalDate.of(2027, 1, 5)),
        allDay = true,
        repeat = EventRepeat.YEARLY,
    )

    @Test fun yearlyBirthdayLastingYearsIsOneDay() {
        assertTrue(birthday.hasImpossibleSpan)
        assertEquals(1, birthday.dayCount(zone))
        assertFalse(birthday.covers(LocalDate.of(2024, 12, 28), zone))
        assertEquals(0L, birthday.withSaneEnd().endMillis)
    }

    @Test fun itsOccurrencesAreOneDayToo() {
        val occurrence = birthday.atOccurrence(at(LocalDate.of(2026, 12, 27)), zone)
        assertEquals(1, occurrence.dayCount(zone))
        val shown = Recurrence.occurrencesBetween(birthday, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 31), zone)
        assertEquals(listOf(LocalDate.of(2026, 12, 27)), shown.map { it.startDate(zone) })
    }

    @Test fun birthdayFrom1906EndingOneYearLaterIsOneDay() {
        // Así llegan algunos cumpleaños de contactos: empiezan el año de nacimiento y «acaban» un año después.
        val contact = birthday.copy(
            startMillis = at(LocalDate.of(1906, 5, 10)),
            endMillis = midnight(LocalDate.of(1907, 5, 10)),
        )
        assertTrue(contact.hasImpossibleSpan)
        assertEquals(1, contact.dayCount(zone))
        val shown = Recurrence.occurrencesBetween(contact, LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31), zone)
        assertEquals(listOf(LocalDate.of(2026, 5, 10)), shown.map { it.startDate(zone) })
    }

    @Test fun contactBirthdayEndingOnNewYearIsOneDay() {
        // «Javier … - Cumpleaños»: del 27 de julio al 1 de enero siguiente (158 días), importado del móvil, dos veces.
        val javier = Event(
            title = "Javier Prieto Recio - Cumpleaños",
            category = EventCategory.BIRTHDAY,
            startMillis = at(LocalDate.of(2026, 7, 27)),
            endMillis = midnight(LocalDate.of(2027, 1, 1)),
            allDay = true,
            repeat = EventRepeat.YEARLY,
            externalId = "cal:42:series",
        )
        assertTrue(javier.hasImpossibleSpan)
        assertEquals(1, javier.dayCount(zone))
        assertFalse(javier.covers(LocalDate.of(2026, 11, 5), zone))
        // Aunque llegue como evento suelto (no como serie), sigue siendo de un día.
        val single = javier.copy(repeat = EventRepeat.NONE, externalId = "cal:42:1785139200000", endMillis = midnight(LocalDate.of(2026, 12, 29)))
        assertTrue(single.hasImpossibleSpan)
        assertEquals(1, single.dayCount(zone))
        // Uno de diciembre que «acaba» el 1 de enero también.
        val december = javier.copy(startMillis = at(LocalDate.of(2026, 12, 27)), endMillis = midnight(LocalDate.of(2027, 1, 1)))
        assertEquals(1, december.dayCount(zone))
    }

    @Test fun userMadeMultiDayEventsAreKept() {
        // Creados en WakeAgenda: una feria anual de una semana y un cumpleaños celebrado un fin de semana.
        val feria = Event(title = "Feria", startMillis = at(LocalDate.of(2026, 4, 20)), endMillis = midnight(LocalDate.of(2026, 4, 27)), allDay = true, repeat = EventRepeat.YEARLY)
        assertFalse(feria.hasImpossibleSpan)
        assertEquals(7, feria.dayCount(zone))
        val party = Event(title = "Cumpleaños de Ana", category = EventCategory.BIRTHDAY, startMillis = at(LocalDate.of(2026, 5, 9)), endMillis = midnight(LocalDate.of(2026, 5, 11)), allDay = true)
        assertFalse(party.hasImpossibleSpan)
        assertEquals(2, party.dayCount(zone))
        // Fiesta de cumpleaños importada que pasa de medianoche (22:00–02:00): no es un día entero, se respeta.
        val night = party.copy(allDay = false, externalId = "cal:7:1", startMillis = at(LocalDate.of(2026, 5, 9), 22), endMillis = at(LocalDate.of(2026, 5, 10), 2))
        assertFalse(night.hasImpossibleSpan)
    }

    @Test fun shortRepeatsAreUntouched() {
        val daily = Event(title = "Pastilla", startMillis = at(LocalDate.of(2026, 11, 5), 8), endMillis = at(LocalDate.of(2026, 11, 5), 8) + 30 * 60_000L, repeat = EventRepeat.DAILY)
        assertFalse(daily.hasImpossibleSpan)
        val dailyAllDay = Event(title = "Dieta", startMillis = at(LocalDate.of(2026, 11, 5)), endMillis = midnight(LocalDate.of(2026, 11, 6)), allDay = true, repeat = EventRepeat.DAILY)
        assertFalse(dailyAllDay.hasImpossibleSpan)
        val yearlyTrip = Event(title = "Vacaciones", startMillis = at(LocalDate.of(2026, 8, 1)), endMillis = midnight(LocalDate.of(2026, 9, 1)), allDay = true, repeat = EventRepeat.YEARLY)
        // Un mes entero (31 días) cabe; más ya no.
        assertFalse(yearlyTrip.hasImpossibleSpan)
        assertEquals(31, yearlyTrip.dayCount(zone))
    }

    @Test fun realMultiDayRepeatsAreKept() {
        val weekend = Event(
            title = "Escapada",
            startMillis = at(LocalDate.of(2026, 11, 6)),
            endMillis = midnight(LocalDate.of(2026, 11, 9)),
            allDay = true,
            repeat = EventRepeat.WEEKLY,
            repeatEvery = 2,
        )
        assertFalse(weekend.hasImpossibleSpan)
        assertEquals(3, weekend.dayCount(zone))
        assertFalse(birthday.copy(repeat = EventRepeat.NONE).hasImpossibleSpan)
    }
}
