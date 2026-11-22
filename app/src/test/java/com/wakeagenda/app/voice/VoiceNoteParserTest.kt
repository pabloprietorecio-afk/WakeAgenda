package com.wakeagenda.app.voice

import com.wakeagenda.app.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Regla de las notas por voz: si dice cuándo, a la agenda (o es un aviso); si no, a notas. «Nota» con fecha → gana la
 * fecha. Miércoles 18/11/2026 a las 10:05.
 */
class VoiceNoteParserTest {
    private val now = ZonedDateTime.of(2026, 11, 18, 10, 5, 0, 0, ZoneId.of("Europe/Madrid"))

    private fun es(text: String, fromNotes: Boolean = false) = VoiceNoteParser.decide(text, now, AppLanguage.ES, fromNotes)

    @Test fun `sin fecha va a notas`() {
        assertEquals(NoteDecision.Save("Comprar pilas"), es("apunta comprar pilas"))
        assertEquals(NoteDecision.Save("Comprar pilas"), es("Apúntame comprar pilas"))
        assertEquals(NoteDecision.Save("Llamar al fontanero"), es("nota: llamar al fontanero"))
        assertEquals(NoteDecision.Save("Llamar al fontanero"), es("nota llamar al fontanero"))
        assertEquals(NoteDecision.Save("Hay que renovar el pasaporte"), es("apunta que hay que renovar el pasaporte"))
        assertEquals(NoteDecision.Save("La talla de zapatos de Lucía"), es("añade a mis notas la talla de zapatos de Lucía"))
        assertEquals(NoteDecision.Save("Llamar a Luis"), es("apunta en notas llamar a Luis"))
        assertEquals(NoteDecision.Save("Leche y huevos"), es("pon una nota leche y huevos"))
        assertEquals(NoteDecision.Save("Mirar el tiempo del fin de semana"), es("apunta mirar el tiempo del fin de semana"))
        assertEquals(NoteDecision.Save("Comprar pan"), es("comprar pan en notas"))
    }

    @Test fun `con fecha gana la fecha y va a la agenda`() {
        // «Apunta…» con fecha: tal cual, como siempre.
        assertEquals(NoteDecision.Continue("apunta el viernes a las 10 reunión con Luis"), es("apunta el viernes a las 10 reunión con Luis"))
        assertEquals(NoteDecision.Continue("apunta mañana dentista"), es("apunta mañana dentista"))
        // «Nota…» con fecha: a la agenda, sin la palabra «nota» en el título.
        val d = es("nota para el viernes, llevar el coche al taller")
        assertTrue(d.toString(), d is NoteDecision.Continue)
        val phrase = (d as NoteDecision.Continue).spoken
        assertEquals("apunta el viernes, llevar el coche al taller", phrase)
        val event = VoiceEventParser.parse(phrase, now, AppLanguage.ES)!!
        assertEquals(java.time.LocalDate.of(2026, 11, 20), event.range.startDate)
        assertTrue(event.title, !event.title.lowercase().contains("nota"))
        // Con hora también es «cuándo».
        assertTrue(es("nota a las 5 llamar a mamá") is NoteDecision.Continue)
        assertTrue(es("apunta en 20 minutos sacar la ropa") is NoteDecision.Continue)
    }

    @Test fun `lo que no es una nota sigue su camino`() {
        listOf("pon la Cadena SER", "despiértame mañana a las 7", "avísame en 5 minutos", "¿qué tiempo hará mañana?",
            "avísame cuando salgan las notas", "cita con el dentista el 3 de diciembre").forEach {
            assertEquals(it, NoteDecision.Continue(it), es(it))
        }
    }

    @Test fun `abrir las notas`() {
        listOf("abre mis notas", "mis notas", "notas", "enséñame las notas", "¿qué notas tengo?").forEach {
            assertEquals(it, NoteDecision.OpenNotes, es(it))
        }
        assertEquals(NoteDecision.OpenNotes, VoiceNoteParser.decide("open my notes", now, AppLanguage.EN))
    }

    @Test fun `puntuacion dictada en la nota`() {
        assertEquals(NoteDecision.Save("Comprar pan.\nLlamar al fontanero, sin falta."), es("apunta comprar pan punto y aparte llamar al fontanero coma sin falta punto"))
        assertEquals(NoteDecision.Save("Lista: leche, huevos, pan"), es("nota lista dos puntos leche coma huevos coma pan"))
        assertEquals(NoteDecision.Save("Llamar al fontanero"), es("nota dos puntos llamar al fontanero"))
        assertEquals(NoteDecision.Save("Poner el coche a punto"), es("apunta poner el coche a punto"))
    }

    @Test fun `nueva nota sin texto`() {
        assertEquals(NoteDecision.Save(""), es("nueva nota"))
    }

    @Test fun `desde la pantalla de notas todo es nota salvo con fecha`() {
        assertEquals(NoteDecision.Save("Comprar pan"), es("comprar pan", fromNotes = true))
        val d = es("comprar pan el viernes", fromNotes = true)
        assertEquals(NoteDecision.Continue("apunta comprar pan el viernes"), d)
        assertTrue(VoiceEventParser.parse((d as NoteDecision.Continue).spoken, now, AppLanguage.ES) != null)
    }

    @Test fun `agenda sin fecha se queda en notas`() {
        assertEquals("Llamar a Luis", VoiceNoteParser.noteText("añade a la agenda llamar a Luis"))
        assertEquals("Revisar el coche", VoiceNoteParser.noteText("agenda revisar el coche"))
        assertTrue(!VoiceEventParser.mentionsWhen("añade a la agenda llamar a Luis", now, AppLanguage.ES))
    }

    @Test fun `otros idiomas`() {
        assertEquals(NoteDecision.Save("Buy batteries"), VoiceNoteParser.decide("note buy batteries", now, AppLanguage.EN))
        assertEquals(NoteDecision.Save("Call the plumber"), VoiceNoteParser.decide("take a note: call the plumber", now, AppLanguage.EN))
        assertEquals(NoteDecision.Save("Acheter des piles"), VoiceNoteParser.decide("prends une note : acheter des piles", now, AppLanguage.FR))
        assertEquals(NoteDecision.Save("Batterien kaufen"), VoiceNoteParser.decide("notiere Batterien kaufen", now, AppLanguage.DE))
        assertEquals(NoteDecision.Save("Comprare le pile"), VoiceNoteParser.decide("annota comprare le pile", now, AppLanguage.IT))
        assertEquals(NoteDecision.Save("電池を買う"), VoiceNoteParser.decide("電池を買うとメモして", now, AppLanguage.JA))
    }
}
