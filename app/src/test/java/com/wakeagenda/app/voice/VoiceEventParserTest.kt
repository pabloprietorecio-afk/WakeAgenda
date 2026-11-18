package com.wakeagenda.app.voice

import com.wakeagenda.app.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

class VoiceEventParserTest {
    private val zone = ZoneId.of("Europe/Madrid")
    /** Miércoles 18/11/2026, 12:20. */
    private val now = ZonedDateTime.of(2026, 11, 18, 12, 20, 10, 0, zone)

    private fun es(text: String) = VoiceEventParser.parse(text, now, AppLanguage.ES)
    private fun wants(text: String, lang: AppLanguage = AppLanguage.ES) = VoiceEventParser.wantsEvent(text, now, lang)
    private fun dt(month: Int, day: Int, h: Int, m: Int) = LocalDateTime.of(2026, month, day, h, m)

    @Test fun `apunta con dia de la semana, hora y lugar`() {
        val e = es("apunta el viernes a las 10 reunión con Luis en la oficina")!!
        assertEquals("Reunión con Luis", e.title)
        assertEquals("La oficina", e.location)
        assertEquals(dt(11, 20, 10, 0), e.range.start)
        assertEquals(dt(11, 20, 11, 0), e.range.end)
        assertFalse(e.range.allDay)
    }

    @Test fun `fecha con intervalo`() {
        val e = es("cita con el dentista el 3 de diciembre de 17 a 18")!!
        assertEquals("Cita con el dentista", e.title)
        assertEquals(dt(12, 3, 17, 0), e.range.start)
        assertEquals(dt(12, 3, 18, 0), e.range.end)
    }

    @Test fun `intervalo con minutos y tarde`() {
        val e = es("anota mañana de 5 a 6 y media de la tarde clase de inglés")!!
        assertEquals("Clase de inglés", e.title)
        assertEquals(dt(11, 19, 17, 0), e.range.start)
        assertEquals(dt(11, 19, 18, 30), e.range.end)
    }

    @Test fun `todo el dia y sin hora`() {
        val e = es("apunta mañana todo el día excursión a la sierra")!!
        assertTrue(e.range.allDay)
        assertEquals(dt(11, 19, 9, 0).toLocalDate(), e.range.startDate)
        assertEquals("Excursión a la sierra", e.title)
        val f = es("el sábado cumpleaños de Marta")!!
        assertTrue(f.range.allDay)
        assertEquals(dt(11, 21, 9, 0).toLocalDate(), f.range.startDate)
        assertEquals("Cumpleaños de Marta", f.title)
    }

    @Test fun `hora de tarde por defecto con dia`() {
        // «el lunes a las 5» es a las 17:00, no a las 5 de la madrugada.
        assertEquals(dt(11, 23, 17, 0), es("el lunes a las 5 pádel")!!.range.start)
        assertEquals(dt(11, 23, 9, 30), es("el lunes a las 9:30 médico")!!.range.start)
    }

    @Test fun `fechas numericas y proximo`() {
        assertEquals(dt(12, 3, 10, 0), es("apunta el 3/12 a las 10 ITV del coche")!!.range.start)
        // Fecha ya pasada sin año: la del año que viene.
        assertEquals(LocalDateTime.of(2027, 1, 15, 9, 0).toLocalDate(), es("apunta el 15 de enero renovar el DNI")!!.range.startDate)
        assertEquals(dt(11, 25, 18, 0), es("el próximo miércoles a las 18:00 reunión")!!.range.start)
    }

    @Test fun `no confundir llamar a con un lugar`() {
        val e = es("apunta mañana a las 11 llamar a Pedro")!!
        assertEquals("Llamar a Pedro", e.title)
        assertEquals("", e.location)
    }

    @Test fun `aviso o evento`() {
        assertTrue(wants("apunta mañana a las 9 dentista"))
        assertTrue(wants("el viernes a las 10 reunión"))
        assertTrue(wants("reunión con Luis a las 17"))
        assertTrue(wants("recuérdame el viernes llamar a mamá"))
        assertFalse(wants("avísame en 15 minutos"))
        assertFalse(wants("recuérdame en media hora sacar la ropa"))
        assertFalse(wants("mañana a las 9 dentista"))
        assertFalse(wants("a las 18:30 llamar a mamá"))
        assertFalse(wants("recuérdame mañana la cita del médico"))
    }

    @Test fun `sin cuando no hay evento`() {
        assertNull(es("apunta comprar pan"))
    }

    @Test fun `otros idiomas`() {
        val en = VoiceEventParser.parse("add meeting with John on Friday from 10 to 11 at the office", now, AppLanguage.EN)!!
        assertEquals(dt(11, 20, 10, 0), en.range.start)
        assertEquals(dt(11, 20, 11, 0), en.range.end)
        assertEquals("Meeting with John", en.title)
        assertEquals("The office", en.location)
        assertEquals(dt(12, 3, 9, 0), VoiceEventParser.parse("dentist appointment on December 3rd at 9 am", now, AppLanguage.EN)!!.range.start)
        assertEquals(dt(11, 20, 15, 0), VoiceEventParser.parse("rendez-vous chez le médecin vendredi à 15h", now, AppLanguage.FR)!!.range.start)
        assertEquals(dt(11, 20, 10, 0), VoiceEventParser.parse("Termin am Freitag um 10 Uhr", now, AppLanguage.DE)!!.range.start)
        assertEquals(dt(11, 20, 10, 0), VoiceEventParser.parse("riunione venerdì alle 10", now, AppLanguage.IT)!!.range.start)
        val ja = VoiceEventParser.parse("金曜日の10時から11時まで会議", now, AppLanguage.JA)!!
        assertEquals(dt(11, 20, 10, 0), ja.range.start)
        assertEquals(dt(11, 20, 11, 0), ja.range.end)
        assertEquals("会議", ja.title)
    }

    @Test fun `las frases de evento de la lista se entienden como evento`() {
        AppLanguage.entries.forEach { lang ->
            VoicePhrases.eventExamples(lang).forEach { p ->
                assertTrue("No es evento ($lang): $p", VoiceEventParser.wantsEvent(p, now, lang))
                assertNotNull("No entiende ($lang): $p", VoiceEventParser.parse(p, now, lang))
            }
        }
    }

    @Test fun `numeros del titulo y del lugar en cifras`() {
        val e = es("apunta el viernes a las diez reunión con tres clientes en calle Alcalá cuarenta y cinco")!!
        assertEquals("Reunión con 3 clientes", e.title)
        assertEquals("Calle Alcalá 45", e.location)
    }

    @Test fun `dia del mes con o sin dia de la semana`() {
        // Hoy es miércoles 18/11/2026: «el jueves día 26» es el 26, no mañana.
        val a = es("apunta cita con el veterinario el jueves día veintiséis a las cinco de la tarde")!!
        assertEquals("Cita con el veterinario", a.title)
        assertEquals(dt(11, 26, 17, 0), a.range.start)
        val b = es("apunta cita con el veterinario el día 26 a las 17")!!
        assertEquals("Cita con el veterinario", b.title)
        assertEquals(dt(11, 26, 17, 0), b.range.start)
        assertEquals(dt(11, 26, 17, 0), es("cita con el veterinario el 26 a las 17")!!.range.start)
        assertEquals(dt(11, 26, 17, 0), es("cita con el veterinario el jueves 26 a las 17")!!.range.start)
        // Día ya pasado este mes: el del mes que viene.
        assertEquals(LocalDateTime.of(2026, 12, 3, 10, 0), es("apunta dentista el día 3 a las 10")!!.range.start)
        // Si no cuadra el día de la semana, manda el número.
        assertEquals(dt(11, 26, 10, 0), es("apunta dentista el lunes 26 a las 10")!!.range.start)
        // El día de la semana elige el mes si cuadra en los próximos: sábado 26 → diciembre.
        assertEquals(LocalDateTime.of(2026, 12, 26, 10, 0), es("apunta comida el sábado 26 a las 10")!!.range.start)
        // Fechas completas y cantidades siguen igual.
        assertEquals(LocalDateTime.of(2026, 12, 3, 10, 0), es("apunta dentista el 3 de diciembre a las 10")!!.range.start)
        assertEquals("Reunión con 3 clientes", es("apunta el viernes a las 10 reunión con 3 clientes")!!.title)
    }

    @Test fun `dentro de N y la semana que viene`() {
        // Hoy es miércoles 18/11/2026.
        assertEquals(dt(11, 26, 10, 0), es("apunta dentista dentro de dos jueves a las 10")!!.range.start)
        assertEquals(dt(11, 28, 10, 0), es("apunta dentista dentro de dos sábados a las 10")!!.range.start)
        assertEquals(dt(12, 2, 10, 0), es("apunta dentista dentro de 2 semanas a las 10")!!.range.start)
        assertEquals(dt(11, 21, 10, 0), es("apunta dentista en tres días a las 10")!!.range.start)
        val e = es("apunta dentista el jueves de la semana que viene a las 10")!!
        assertEquals("Dentista", e.title)
        assertEquals(dt(11, 26, 10, 0), e.range.start)
        assertEquals(dt(11, 26, 10, 0), es("apunta dentista el jueves que viene a las 10")!!.range.start)
        assertEquals(dt(11, 19, 10, 0), es("apunta dentista el jueves a las 10")!!.range.start)
    }
}
