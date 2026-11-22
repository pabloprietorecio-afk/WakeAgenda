package com.wakeagenda.app.voice

import com.wakeagenda.app.i18n.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class VoiceCommandsTest {
    private val zone = ZoneId.of("Europe/Madrid")
    /** Miércoles 18/11/2026, 12:20. */
    private val now = ZonedDateTime.of(2026, 11, 18, 12, 20, 10, 0, zone)
    private val stations = listOf(
        "Cadena SER", "COPE", "Onda Cero", "Radio Nacional (RNE)", "esRadio", "Radio Marca", "LOS40", "LOS40 Classic",
        "Cadena 100", "Europa FM", "M80 Radio", "Radio 3 (RNE)", "France Inter", "franceinfo", "Deutschlandfunk",
        "Deutschlandfunk Kultur", "Rai Radio 1", "Rai Radio 2", "RTL", "RTL 102.5",
    )

    private fun es(text: String) = VoiceCommands.parse(text, now, AppLanguage.ES, stations)

    @Test fun `alarmas`() {
        assertEquals(VoiceCommand.SetAlarm(7, 0, LocalDate.of(2026, 11, 19), AlarmRepeat.ONCE, 0, ""), es("despiértame mañana a las 7"))
        assertEquals(VoiceCommand.SetAlarm(7, 30, null, AlarmRepeat.WEEKDAYS, 0, ""), es("pon una alarma de lunes a viernes a las 7:30"))
        assertEquals(VoiceCommand.SetAlarm(9, 0, null, AlarmRepeat.CUSTOM, 0b0100000, ""), es("despiértame todos los sábados a las 9"))
        assertEquals(
            VoiceCommand.SetAlarm(6, 45, null, AlarmRepeat.CUSTOM, 0b0000101, "Ir al gimnasio"),
            es("despiértame los lunes y miércoles a las 6:45 para ir al gimnasio"),
        )
        // Sin día: la próxima vez que lleguen las 7 (mañana), sin fecha fija.
        assertEquals(VoiceCommand.SetAlarm(7, 0, null, AlarmRepeat.ONCE, 0, ""), es("despiértame a las 7"))
        assertEquals(VoiceCommand.SetAlarm(20, 0, null, AlarmRepeat.ONCE, 0, ""), es("pon una alarma a las 8 de la tarde"))
        assertEquals(VoiceCommand.SetAlarm(12, 40, LocalDate.of(2026, 11, 18), AlarmRepeat.ONCE, 0, ""), es("despiértame en 20 minutos"))
        assertEquals(VoiceCommand.SetAlarm(8, 0, LocalDate.of(2026, 11, 20), AlarmRepeat.ONCE, 0, ""), es("despiértame el viernes a las 8"))
        assertEquals(VoiceCommand.SetAlarm(7, 0, null, AlarmRepeat.DAILY, 0, ""), es("despiértame todos los días a las 7"))
        assertEquals(VoiceCommand.SetAlarm(10, 0, null, AlarmRepeat.WEEKENDS, 0, ""), es("alarma los fines de semana a las 10"))
    }

    @Test fun `cambiar alarmas`() {
        assertEquals(VoiceCommand.ChangeAlarm(AlarmOp.DELETE, 7, 0, false), es("borra la alarma de las 7"))
        assertEquals(VoiceCommand.ChangeAlarm(AlarmOp.DISABLE, 8, 0, false), es("desactiva la alarma de las 8"))
        assertEquals(VoiceCommand.ChangeAlarm(AlarmOp.DISABLE, null, null, true), es("desactiva todas las alarmas"))
        assertEquals(VoiceCommand.ChangeAlarm(AlarmOp.ENABLE, 7, 30, false), es("activa la alarma de las 7:30"))
    }

    @Test fun `radio`() {
        assertEquals(VoiceCommand.PlayRadio("Cadena SER"), es("pon la Cadena SER"))
        assertEquals(VoiceCommand.PlayRadio("Cadena SER"), es("pon la SER"))
        assertEquals(VoiceCommand.PlayRadio("LOS40"), es("pon Los 40"))
        assertEquals(VoiceCommand.PlayRadio("LOS40 Classic"), es("pon Los 40 Classic"))
        assertEquals(VoiceCommand.PlayRadio("Radio Nacional (RNE)"), es("pon Radio Nacional"))
        assertEquals(VoiceCommand.PlayRadio("Radio Marca"), es("pon Radio Marca"))
        assertEquals(VoiceCommand.PlayRadio("M80 Radio"), es("pon M80"))
        assertEquals(VoiceCommand.PlayRadio(null), es("pon la radio"))
        assertEquals(VoiceCommand.StopRadio, es("para la radio"))
        assertEquals(VoiceCommand.StopRadio, es("apaga la radio"))
    }

    @Test fun `tv noticias tiempo y trivial`() {
        assertEquals(VoiceCommand.WatchTv("La 1"), es("pon La 1"))
        assertEquals(VoiceCommand.WatchTv("Antena 3"), es("pon Antena 3"))
        assertEquals(VoiceCommand.WatchTv("Cuatro"), es("pon Cuatro"))
        assertEquals(VoiceCommand.WatchTv(null), es("pon la tele"))
        assertEquals(VoiceCommand.News, es("pon las noticias"))
        assertEquals(VoiceCommand.Weather, es("¿qué tiempo hará mañana?"))
        assertEquals(VoiceCommand.Weather, es("¿necesito paraguas?"))
        assertEquals(VoiceCommand.Trivia, es("juega al Trivial"))
    }

    @Test fun `mapas`() {
        assertEquals(VoiceCommand.SearchPlaces("restaurante italiano cerca"), es("busca un restaurante italiano cerca"))
        assertEquals(VoiceCommand.Navigate("la Puerta del Sol"), es("¿cómo llego a la Puerta del Sol?"))
        assertEquals(VoiceCommand.Navigate("Calle Alcalá 45"), es("llévame a Calle Alcalá 45"))
        assertEquals(VoiceCommand.NavigateNextEvent, es("¿cómo llego a mi próxima cita?"))
        assertEquals(VoiceCommand.OpenMapsApp(MapsApp.WAZE), es("abre la aplicación Waze"))
        assertEquals(VoiceCommand.OpenMapsApp(MapsApp.GOOGLE_MAPS), es("abre la aplicación Google Maps"))
        assertEquals(VoiceCommand.OpenMapsApp(MapsApp.GOOGLE_MAPS), es("abre Google Maps"))
        assertEquals(VoiceCommand.Navigate("la Plaza Mayor"), es("ir a la Plaza Mayor"))
        assertEquals(VoiceCommand.Navigate("la calle Alcalá 45"), es("navegar a la calle Alcalá 45"))
        assertEquals(VoiceCommand.Navigate("Toledo"), es("vamos a Toledo"))
        // Con hora es un aviso, no una ruta.
        assertNull(es("ir al médico a las 5"))
    }

    @Test fun `numeros dictados en cifras`() {
        assertEquals(VoiceCommand.Navigate("la calle Alcalá 45"), es("ir a la calle Alcalá cuarenta y cinco"))
        assertEquals(VoiceCommand.Navigate("calle Mayor 12"), es("¿cómo llego a calle Mayor doce?"))
        assertEquals(VoiceCommand.SearchPlaces("farmacia 24 horas"), es("busca una farmacia veinticuatro horas"))
        assertEquals(VoiceCommand.SetAlarm(7, 0, null, AlarmRepeat.ONCE, 0, "Tomar 2 pastillas"), es("despiértame a las siete para tomar dos pastillas"))
        // La tele y la radio siguen entendiendo los nombres con número dicho en palabras.
        assertEquals(VoiceCommand.WatchTv("Antena 3"), es("pon antena tres"))
        assertEquals(VoiceCommand.PlayRadio("LOS40"), es("pon los cuarenta"))
    }

    @Test fun `programacion de la tele a Google`() {
        assertEquals(VoiceCommand.WebSearch("qué pelis echan hoy en la tele"), es("¿qué pelis echan hoy en la tele?"))
        assertEquals(VoiceCommand.WebSearch("cuándo echan el programa Horizonte"), es("¿cuándo echan el programa Horizonte?"))
    }

    @Test fun `avisos y eventos no son ordenes`() {
        listOf(
            "avísame en 5 minutos", "pon un temporizador de cuatro minutos", "recuérdame mañana a las 9 dentista",
            "a las 18:30 llamar a mamá", "apunta el viernes a las 10 reunión con Luis en la oficina",
            "cita con el dentista el 3 de diciembre de 17 a 18", "recuérdame en media hora sacar la ropa",
            "¿qué puedo pedir?",
        ).forEach { assertNull(it, es(it)) }
    }

    @Test fun `cada frase de la ayuda va a su categoria`() {
        AppLanguage.entries.forEach { lang ->
            VoicePhrases.help(lang).forEach { group ->
                group.phrases.map(VoicePhrases::plain).forEach { p ->
                    val cmd = VoiceCommands.parse(p, now, lang, stations)
                    val ok = when (group.category) {
                        VoiceCategory.ALARMS -> cmd is VoiceCommand.SetAlarm || cmd is VoiceCommand.ChangeAlarm
                        VoiceCategory.REMINDERS -> cmd == null && !VoiceEventParser.wantsEvent(p, now, lang) &&
                            VoiceReminderParser.parse(p, now, lang) != null
                        VoiceCategory.AGENDA -> cmd == null && VoiceEventParser.wantsEvent(p, now, lang) &&
                            VoiceEventParser.parse(p, now, lang) != null
                        VoiceCategory.MEDIA -> cmd is VoiceCommand.PlayRadio || cmd == VoiceCommand.StopRadio ||
                            cmd is VoiceCommand.WatchTv || cmd == VoiceCommand.News || cmd == VoiceCommand.Weather ||
                            cmd == VoiceCommand.Trivia || cmd is VoiceCommand.WebSearch ||
                            cmd is VoiceCommand.Podcast || cmd == VoiceCommand.StopPodcast
                        VoiceCategory.MAPS -> cmd is VoiceCommand.SearchPlaces || cmd is VoiceCommand.Navigate ||
                            cmd == VoiceCommand.NavigateNextEvent || cmd is VoiceCommand.OpenMapsApp
                        // Las notas se deciden antes que las órdenes: sin fecha se guardan («apunta comprar pilas»).
                        VoiceCategory.NOTES -> VoiceNoteParser.decide(p, now, lang).let { d ->
                            (d is NoteDecision.Save && d.text.isNotBlank()) || d == NoteDecision.OpenNotes
                        }
                    }
                    assertTrue("$lang ${group.category}: «$p» → $cmd", ok)
                }
            }
        }
    }

    @Test fun `podcasts`() {
        assertEquals(VoiceCommand.Podcast(null), es("pon un pódcast"))
        assertEquals(VoiceCommand.Podcast(null), es("quiero escuchar un podcast"))
        assertEquals(VoiceCommand.Podcast("historia"), es("busca el pódcast de historia"))
        assertEquals(VoiceCommand.Podcast("historia"), es("pon un podcast sobre historia"))
        assertEquals(VoiceCommand.Podcast("La Ventana"), es("pon el podcast La Ventana"))
        // «de la SER» es el tema del pódcast, no la emisora.
        assertEquals(VoiceCommand.Podcast("SER"), es("busca podcasts de la SER"))
        assertEquals(VoiceCommand.Podcast("noticias"), es("pon un podcast de noticias"))
        assertEquals(VoiceCommand.StopPodcast, es("para el pódcast"))
        assertEquals(VoiceCommand.Podcast("history"), VoiceCommands.parse("find podcasts about history", now, AppLanguage.EN, stations))
        assertEquals(VoiceCommand.Podcast("歴史"), VoiceCommands.parse("歴史のポッドキャストを探して", now, AppLanguage.JA, stations))
    }

    @Test fun `alarma cada N dias`() {
        val now = java.time.ZonedDateTime.of(2026, 11, 18, 21, 50, 0, 0, java.time.ZoneId.of("Europe/Madrid"))
        fun p(t: String, l: AppLanguage = AppLanguage.ES) = VoiceCommands.parse(t, now, l, emptyList())
        val tomorrow = java.time.LocalDate.of(2026, 11, 19)
        assertEquals(VoiceCommand.SetAlarm(7, 0, tomorrow, AlarmRepeat.EVERY, 0, "", 2), p("pon una alarma cada dos días a las siete"))
        assertEquals(VoiceCommand.SetAlarm(7, 0, tomorrow, AlarmRepeat.EVERY, 0, "", 2), p("alarma a las 7 días alternos"))
        assertEquals(VoiceCommand.SetAlarm(6, 30, tomorrow, AlarmRepeat.EVERY, 0, "", 2), p("despiértame un día sí y otro no a las 6 y media"))
        assertEquals(VoiceCommand.SetAlarm(21, 30, tomorrow, AlarmRepeat.EVERY, 0, "", 2), p("pon una alarma a las 21:30 cada 2 días"))
        assertEquals(
            VoiceCommand.SetAlarm(8, 0, java.time.LocalDate.of(2026, 11, 23), AlarmRepeat.EVERY, 0, "", 14),
            p("despiértame cada dos semanas a las 8 a partir del lunes"),
        )
        assertEquals(VoiceCommand.SetAlarm(7, 0, tomorrow, AlarmRepeat.EVERY, 0, "", 2), p("wake me up every other day at 7", AppLanguage.EN))
        // «Cada día» sigue siendo diaria.
        assertEquals(AlarmRepeat.DAILY, (p("despiértame cada día a las 7") as VoiceCommand.SetAlarm).repeat)
    }
}
