package com.wakeagenda.app.domain

import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventArt
import com.wakeagenda.app.domain.model.EventArtPicker
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventSchedule
import com.wakeagenda.app.domain.model.ScheduleRow
import com.wakeagenda.app.domain.model.Season
import com.wakeagenda.app.domain.model.seasonOf
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class EventScheduleTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private val today = LocalDate.of(2026, 11, 12) // jueves

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0) =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()

    private fun ev(id: Long, title: String, start: Long, allDay: Boolean = false) =
        Event(id = id, title = title, startMillis = start, allDay = allDay)

    private val now = at(2026, 11, 12, 19, 57)

    // Los eventos de las capturas de Google Calendar.
    private val entrega = ev(1, "Entrega pedido 843296", at(2026, 11, 12, 17, 30))
    private val cumple = ev(2, "Cumple Maca", at(2026, 11, 13, 10))
    private val prueba = ev(3, "Prueba", at(2026, 11, 13, 15))
    private val cena = ev(4, "Reservation at Mercado Caión", at(2026, 11, 13, 21))
    private val desdeGoogle = ev(5, "Prueba desde goog", at(2026, 11, 14, 9), allDay = true)
    private val gracias = ev(6, "Acción gracias Ana Javi Pozuelo", at(2026, 11, 27, 13))
    private val diciembre = ev(7, "Evento de diciembre", at(2026, 12, 6, 12))

    @Test
    fun nothingToShowGivesNoRows() {
        assertEquals(emptyList<ScheduleRow>(), EventSchedule.build(emptyList(), zone, today, now))
    }

    @Test
    fun rowsFollowTheGoogleScheduleLayout() {
        val rows = EventSchedule.build(listOf(entrega, cumple, prueba, cena, desdeGoogle, gracias, diciembre), zone, today, now)
        val nov = YearMonth.of(2026, 11)
        val expected = listOf(
            ScheduleRow.Month(nov),
            ScheduleRow.Week(LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 15)),
            ScheduleRow.Day(LocalDate.of(2026, 11, 12), listOf(entrega), nowIndex = 1),
            ScheduleRow.Day(LocalDate.of(2026, 11, 13), listOf(cumple, prueba, cena)),
            ScheduleRow.Day(LocalDate.of(2026, 11, 14), listOf(desdeGoogle)),
            ScheduleRow.Week(LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 22)),
            ScheduleRow.Week(LocalDate.of(2026, 11, 23), LocalDate.of(2026, 11, 29)),
            ScheduleRow.Day(LocalDate.of(2026, 11, 27), listOf(gracias)),
            // La semana del 30 nov al 6 dic tiene su evento en diciembre: la cabecera del mes va antes que su rótulo.
            ScheduleRow.Month(YearMonth.of(2026, 12)),
            ScheduleRow.Week(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 6)),
            ScheduleRow.Day(LocalDate.of(2026, 12, 6), listOf(diciembre)),
        )
        assertEquals(expected, rows)
    }

    @Test
    fun theNowLineGoesBeforeTheFirstEventThatHasNotStarted() {
        val later = ev(8, "Más tarde", at(2026, 11, 12, 21))
        val allDay = ev(9, "Todo el día", at(2026, 11, 12, 9), allDay = true)
        val day = EventSchedule.build(listOf(entrega, later, allDay), zone, today, now)
            .filterIsInstance<ScheduleRow.Day>().single()
        // Los de todo el día van primero y siempre antes de la línea.
        assertEquals(listOf(allDay, entrega, later), day.events)
        assertEquals(2, day.nowIndex)
    }

    @Test
    fun beforeAnythingStartsTheLineGoesFirst() {
        val day = EventSchedule.build(listOf(entrega), zone, today, at(2026, 11, 12, 8))
            .filterIsInstance<ScheduleRow.Day>().single()
        assertEquals(0, day.nowIndex)
    }

    @Test
    fun manyEmptyWeeksBecomeOneLabel() {
        val far = ev(10, "Muy lejos", at(2027, 3, 3, 10)) // miércoles
        val rows = EventSchedule.build(listOf(entrega, far), zone, today, now)
        val weeks = rows.filterIsInstance<ScheduleRow.Week>()
        // Semana de hoy, el bloque vacío (16 nov – 28 feb) y la semana del evento.
        assertEquals(3, weeks.size)
        assertEquals(ScheduleRow.Week(LocalDate.of(2026, 11, 16), LocalDate.of(2027, 2, 28)), weeks[1])
        assertEquals(listOf(YearMonth.of(2026, 11), YearMonth.of(2027, 3)), rows.filterIsInstance<ScheduleRow.Month>().map { it.month })
    }

    @Test
    fun illustrationsFollowTheTitleThenTheCategory() {
        assertEquals(EventArt.DELIVERY, EventArtPicker.pick("Entrega pedido 843296", EventCategory.PERSONAL))
        assertEquals(EventArt.BIRTHDAY, EventArtPicker.pick("Cumple Maca", EventCategory.BIRTHDAY))
        assertEquals(EventArt.DINNER, EventArtPicker.pick("Reservation at Mercado Caión", EventCategory.PERSONAL))
        assertEquals(EventArt.FEAST, EventArtPicker.pick("Acción gracias Ana Javi Pozuelo", EventCategory.PERSONAL))
        assertEquals(EventArt.DINNER, EventArtPicker.pick("Cena con Iñaki", EventCategory.FAMILY))
        assertEquals(EventArt.DELIVERY, EventArtPicker.pick("Recoger paquete DHL", EventCategory.PERSONAL))
        assertEquals(EventArt.TRAVEL, EventArtPicker.pick("Flight to Tenerife", EventCategory.TRAVEL))
        assertEquals(EventArt.HEALTH, EventArtPicker.pick("Dentista", EventCategory.HEALTH))
        assertEquals(EventArt.WORK, EventArtPicker.pick("Reunión de equipo", EventCategory.WORK))
        assertEquals(EventArt.FEAST, EventArtPicker.pick("Ana y Javi", EventCategory.ANNIVERSARY))
        assertEquals(EventArt.DINNER, EventArtPicker.pick("レストラン予約", EventCategory.PERSONAL))
        // Sin palabras de ningún tema: el dibujo de su categoría (todos los eventos tienen uno).
        assertEquals(EventArt.PERSONAL, EventArtPicker.pick("Prueba", EventCategory.PERSONAL))
        assertEquals(EventArt.FAMILY, EventArtPicker.pick("Visita abuelos", EventCategory.FAMILY))
        assertEquals(EventArt.STUDY, EventArtPicker.pick("Tema 4", EventCategory.STUDIES))
    }

    @Test
    fun aWorkDeadlineIsNotAParcel() {
        assertEquals(EventArt.WORK, EventArtPicker.pick("Entrega del proyecto", EventCategory.WORK))
        assertEquals(EventArt.STUDY, EventArtPicker.pick("Entrega de la práctica", EventCategory.STUDIES))
    }

    @Test
    fun wordsInsideOtherWordsDoNotCount() {
        // «cena» no debe salir de «escena», ni «fiesta» de nada que no empiece así.
        assertEquals(EventArt.PERSONAL, EventArtPicker.pick("Ensayo escena final", EventCategory.PERSONAL))
        assertEquals(EventArt.PERSONAL, EventArtPicker.pick("Sacar dinero", EventCategory.PERSONAL))
        assertEquals(EventArt.PERSONAL, EventArtPicker.pick("Café con Noelia", EventCategory.PERSONAL))
        assertEquals(EventArt.HEALTH, EventArtPicker.pick("Operación de rodilla en el hospital", EventCategory.PERSONAL))
        assertEquals(EventArt.WORK, EventArtPicker.pick("Concertar reunión", EventCategory.PERSONAL))
    }

    @Test
    fun newThemesFromTheTitle() {
        // Festivos (los de los calendarios de festivos de Google, como en las capturas).
        assertEquals(EventArt.HOLIDAY, EventArtPicker.pick("Día de la Constitución Española", EventCategory.PERSONAL))
        assertEquals(EventArt.HOLIDAY, EventArtPicker.pick("La Inmaculada Concepción", EventCategory.PERSONAL))
        assertEquals(EventArt.HOLIDAY, EventArtPicker.pick("Fiesta Nacional de España", EventCategory.PERSONAL))
        assertEquals(EventArt.HOLIDAY, EventArtPicker.pick("Tag der Deutschen Einheit", EventCategory.PERSONAL))
        assertEquals(EventArt.HOLIDAY, EventArtPicker.pick("文化の日", EventCategory.PERSONAL))
        // Una cena de Navidad es una cena.
        assertEquals(EventArt.DINNER, EventArtPicker.pick("Cena Navidad", EventCategory.PERSONAL))
        // Taller de coche o moto, ITV.
        assertEquals(EventArt.CAR, EventArtPicker.pick("Taller avenida Europa 17", EventCategory.PERSONAL))
        assertEquals(EventArt.CAR, EventArtPicker.pick("ITV moto", EventCategory.PERSONAL))
        assertEquals(EventArt.CAR, EventArtPicker.pick("Cambio de aceite", EventCategory.PERSONAL))
        assertEquals(EventArt.PERSONAL, EventArtPicker.pick("Taller de cerámica", EventCategory.PERSONAL))
        // Cambio de hora.
        assertEquals(EventArt.TIME_CHANGE, EventArtPicker.pick("Cambio de hora", EventCategory.PERSONAL))
        assertEquals(EventArt.TIME_CHANGE, EventArtPicker.pick("Horario de verano", EventCategory.PERSONAL))
        assertEquals(EventArt.TIME_CHANGE, EventArtPicker.pick("Daylight Saving Time ends", EventCategory.PERSONAL))
        // Y el resto.
        assertEquals(EventArt.SPORT, EventArtPicker.pick("Pádel con Luis", EventCategory.PERSONAL))
        assertEquals(EventArt.SHOW, EventArtPicker.pick("Concierto Coldplay", EventCategory.PERSONAL))
        assertEquals(EventArt.SHOW, EventArtPicker.pick("Cine", EventCategory.FAMILY))
        assertEquals(EventArt.PET, EventArtPicker.pick("Veterinario Toby", EventCategory.PERSONAL))
        assertEquals(EventArt.PET, EventArtPicker.pick("Peluquería canina", EventCategory.PERSONAL))
        assertEquals(EventArt.BEAUTY, EventArtPicker.pick("Peluquería", EventCategory.PERSONAL))
        assertEquals(EventArt.SHOPPING, EventArtPicker.pick("Compra Mercadona", EventCategory.PERSONAL))
        assertEquals(EventArt.HOME, EventArtPicker.pick("Revisión caldera", EventCategory.PERSONAL))
        assertEquals(EventArt.ADMIN, EventArtPicker.pick("Cita previa Hacienda", EventCategory.PERSONAL))
        assertEquals(EventArt.STUDY, EventArtPicker.pick("Reunión de padres", EventCategory.PERSONAL))
        assertEquals(EventArt.HEALTH, EventArtPicker.pick("Análisis de sangre", EventCategory.PERSONAL))
        assertEquals(EventArt.TRAVEL, EventArtPicker.pick("Vuelo a Roma", EventCategory.PERSONAL))
    }

    @Test
    fun monthBannersFollowTheSeasons() {
        assertEquals(Season.AUTUMN, seasonOf(YearMonth.of(2026, 11)))
        assertEquals(Season.WINTER, seasonOf(YearMonth.of(2026, 12)))
        assertEquals(Season.WINTER, seasonOf(YearMonth.of(2027, 2)))
        assertEquals(Season.SPRING, seasonOf(YearMonth.of(2027, 4)))
        assertEquals(Season.SUMMER, seasonOf(YearMonth.of(2027, 7)))
    }

    @Test fun `dibujo de las notas segun su tema`() {
        assertEquals(EventArt.FAMILY, EventArtPicker.pickForNote("Avisar a mamá"))
        assertEquals(EventArt.SHOPPING, EventArtPicker.pickForNote("Comprar tomate y huevos"))
        assertEquals(EventArt.SHOPPING, EventArtPicker.pickForNote("Leche, huevos, pan"))
        assertEquals(EventArt.CONTACT, EventArtPicker.pickForNote("Llamar a Luis"))
        assertEquals(EventArt.HOME, EventArtPicker.pickForNote("Llamar al fontanero"))
        assertEquals(EventArt.IDEA, EventArtPicker.pickForNote("Idea: app de recetas"))
        assertEquals(EventArt.BIRTHDAY, EventArtPicker.pickForNote("Regalo cumpleaños Ana"))
        assertEquals(EventArt.ADMIN, EventArtPicker.pickForNote("Renovar el pasaporte"))
        assertEquals(EventArt.DINNER, EventArtPicker.pickForNote("Cena con mamá"))
        assertEquals(EventArt.FAMILY, EventArtPicker.pickForNote("Call mom"))
        // Sin palabra clave: el tema universal.
        assertEquals(EventArt.NOTE, EventArtPicker.pickForNote("Contraseña del wifi"))
        assertEquals(EventArt.NOTE, EventArtPicker.pickForNote("Cosas pendientes"))
        // En los eventos, la familia ya no depende solo de la categoría.
        assertEquals(EventArt.FAMILY, EventArtPicker.pick("Visita a los abuelos", EventCategory.PERSONAL))
        assertEquals(EventArt.BIRTHDAY, EventArtPicker.pick("Cumpleaños de Ana", EventCategory.PERSONAL))
    }
}
