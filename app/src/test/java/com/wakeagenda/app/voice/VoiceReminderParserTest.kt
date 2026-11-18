package com.wakeagenda.app.voice

import com.wakeagenda.app.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class VoiceReminderParserTest {
    private val zone = ZoneId.of("Europe/Madrid")
    /** Miércoles 18/11/2026, 12:20:10. */
    private val now = ZonedDateTime.of(2026, 11, 18, 12, 20, 10, 0, zone)

    private fun es(text: String) = VoiceReminderParser.parse(text, now, AppLanguage.ES)
    private fun at(day: Int, h: Int, m: Int) = ZonedDateTime.of(2026, 11, day, h, m, 0, 0, zone)

    @Test fun `minutos relativos`() {
        val r = es("WakeAgenda, avísame en 15 minutos")!!
        assertEquals(15, r.minutes)
        assertEquals(now.plusMinutes(15), r.at)
        assertEquals("", r.label)
        assertEquals(5, es("avísame en 5 minutos")!!.minutes)
    }

    @Test fun `numeros en palabras y texto del aviso`() {
        val r = es("recuérdame en veinte minutos sacar la pizza del horno")!!
        assertEquals(20, r.minutes)
        assertEquals("Sacar la pizza del horno", r.label)
    }

    @Test fun `horas, medias y cuartos`() {
        val r = es("recuérdame dentro de una hora y media que saque la ropa")!!
        assertEquals(90, r.minutes)
        assertEquals("Saque la ropa", r.label)
        assertEquals(30, es("en media hora llamar a Pedro")!!.minutes)
        assertEquals("Llamar a Pedro", es("en media hora llamar a Pedro")!!.label)
        assertEquals(15, es("avísame en un cuarto de hora")!!.minutes)
        assertEquals(135, es("dentro de 2 horas y 15 minutos tomar la pastilla")!!.minutes)
    }

    @Test fun `temporizador sin texto`() {
        val r = es("pon un temporizador de 10 minutos")!!
        assertEquals(10, r.minutes)
        assertEquals("", r.label)
    }

    @Test fun `hora de reloj`() {
        val r = es("a las 18:30 llamar a mamá")!!
        assertEquals(at(18, 18, 30), r.at)
        assertEquals("Llamar a mamá", r.label)
        assertEquals(at(18, 18, 30), es("recuérdame a las seis y media de la tarde ir al gimnasio")!!.at)
        assertEquals(at(18, 18, 0), es("a las 18 horas reunión")!!.at)
        assertEquals(at(18, 13, 0), es("a la una comer")!!.at)
    }

    @Test fun `sin manana ni tarde se elige la proxima vez`() {
        // Son las 12:20: «a las 6» son las 18:00 de hoy, no las 6:00 de mañana.
        assertEquals(at(18, 18, 0), es("avísame a las 6")!!.at)
        assertEquals(at(18, 19, 45), es("a las 8 menos cuarto")!!.at)
    }

    @Test fun `manana`() {
        val r = es("mañana a las 9 dentista")!!
        assertEquals(at(19, 9, 0), r.at)
        assertEquals("Dentista", r.label)
        // «de la mañana» es la franja, no el día; a las 7:00 ya pasó hoy, así que es mañana.
        assertEquals(at(19, 7, 0), es("a las 7 de la mañana")!!.at)
    }

    @Test fun `frases sin hora no crean aviso`() {
        assertNull(es("llamar a 3 amigos"))
        assertNull(es("hola qué tal"))
        assertNull(es(""))
    }

    @Test fun `otros idiomas`() {
        val en = VoiceReminderParser.parse("remind me in 10 minutes to check the oven", now, AppLanguage.EN)!!
        assertEquals(10, en.minutes)
        assertEquals("Check the oven", en.label)
        assertEquals(at(18, 18, 30), VoiceReminderParser.parse("at 6:30 pm call John", now, AppLanguage.EN)!!.at)
        assertEquals(at(19, 9, 0), VoiceReminderParser.parse("tomorrow at 9 am dentist", now, AppLanguage.EN)!!.at)
        assertEquals("Sortir le linge", VoiceReminderParser.parse("rappelle-moi dans 15 minutes de sortir le linge", now, AppLanguage.FR)!!.label)
        assertEquals(at(18, 18, 30), VoiceReminderParser.parse("à 18h30 appeler maman", now, AppLanguage.FR)!!.at)
        assertEquals(20, VoiceReminderParser.parse("erinnere mich in 20 Minuten an den Kuchen", now, AppLanguage.DE)!!.minutes)
        assertEquals(5, VoiceReminderParser.parse("ricordami tra 5 minuti di spegnere il forno", now, AppLanguage.IT)!!.minutes)
        assertEquals(15, VoiceReminderParser.parse("15分後に教えて", now, AppLanguage.JA)!!.minutes)
        val ja = VoiceReminderParser.parse("午後3時に会議", now, AppLanguage.JA)!!
        assertEquals(at(18, 15, 0), ja.at)
        assertEquals("会議", ja.label)
        assertEquals(at(18, 18, 30), VoiceReminderParser.parse("18時30分に母に電話", now, AppLanguage.JA)!!.at)
    }

    @Test fun `todas las frases de ejemplo y de la lista se entienden`() {
        AppLanguage.entries.forEach { lang ->
            val phrases = VoicePhrases.examples(lang).take(1) + VoicePhrases.phrases(lang, VoiceCategory.REMINDERS)
            phrases.forEach { p ->
                assertNotNull("No entiende ($lang): $p", VoiceReminderParser.parse(p, now, lang))
                // Los ejemplos de avisos no deben tomarse por eventos de la agenda.
                assertFalse("Lo toma por evento ($lang): $p", VoiceEventParser.wantsEvent(p, now, lang))
            }
        }
    }

    @Test fun `que puedo pedir`() {
        listOf("¿Qué puedo pedir?", "qué puedo decir", "ayuda", "What can I say?", "help", "Que puis-je dire ?", "Was kann ich sagen?", "Cosa posso dire?", "何が言える？")
            .forEach { assertTrue(it, VoiceReminderParser.isHelpRequest(it)) }
        assertFalse(VoiceReminderParser.isHelpRequest("avísame en 5 minutos"))
    }

    @Test fun `numeros del texto en cifras`() {
        assertEquals("Comprar 2 barras de pan", es("recuérdame en cinco minutos comprar dos barras de pan")!!.label)
    }
}
