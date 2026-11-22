package com.wakeagenda.app.voice

import com.wakeagenda.app.i18n.AppLanguage
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Banco de ~2.000 frases dichas como las diría una persona (resources/voice_corpus.txt), pasadas por los mismos
 * lectores y en el mismo orden que VoiceCommandActivity.handle(). Cada línea: «esperado ;; frase».
 *
 * La hora de referencia es fija: miércoles 18/11/2026 10:05 (así «mañana» = +1, «el viernes» = +2, «el sábado» = +3…).
 * Lo esperado es un prefijo de lo obtenido (con «*» como comodín):
 *   A 07:30 d+1 daily  alarma · R +20  aviso en 20 min · E d+2 17:00  evento · RADIO / TV / NEWS / WEATHER / NAV / PLACES…
 *   NONE  no lo entiende nadie en local (va al asistente IA o a Google) · AI  igual, o búsqueda web.
 *   NOTE | texto  nota sin fecha · OPENNOTES  abrir las notas.
 * Una «@» delante significa «desde la pantalla de Agenda» (todo es evento salvo una cuenta atrás).
 */
class VoiceCorpusTest {

    private val now: ZonedDateTime = ZonedDateTime.of(2026, 11, 18, 10, 5, 0, 0, ZoneId.of("Europe/Madrid"))
    private val stations = listOf("Cadena SER", "COPE", "Onda Cero", "RNE Radio 1", "Los 40", "Europa FM", "Kiss FM", "Rock FM", "Melodía FM", "Radio Nacional")
    private val language = AppLanguage.ES

    private fun day(date: LocalDate?): String = if (date == null) "d?" else "d+" + ChronoUnit.DAYS.between(now.toLocalDate(), date)

    private fun event(e: VoiceEvent): String {
        val r = e.range
        val time = if (r.allDay) "allday" else "%02d:%02d-%02d:%02d".format(r.start.hour, r.start.minute, r.end.hour, r.end.minute)
        val end = if (r.endDate != r.startDate) " ->" + day(r.endDate) else ""
        return "E ${day(r.startDate)} $time$end | ${e.title}" + if (e.location.isNotBlank()) " @ ${e.location}" else ""
    }

    private fun classify(heard: String, fromAgenda: Boolean): String {
        if (VoiceReminderParser.isHelpRequest(heard)) return "HELP"
        val spoken = when (val d = VoiceNoteParser.decide(heard, now, language)) {
            NoteDecision.OpenNotes -> return "OPENNOTES"
            is NoteDecision.Save -> return "NOTE | ${d.text}"
            is NoteDecision.Continue -> d.spoken
        }
        VoiceCommands.parse(spoken, now, language, stations)?.let { c ->
            return when (c) {
                is VoiceCommand.SetAlarm -> {
                    val repeat = when (c.repeat) {
                        AlarmRepeat.ONCE -> "once"
                        AlarmRepeat.DAILY -> "daily"
                        AlarmRepeat.WEEKDAYS -> "wd"
                        AlarmRepeat.WEEKENDS -> "we"
                        AlarmRepeat.CUSTOM -> "custom:" + (1..7).filter { (c.daysMask shr (it - 1)) and 1 == 1 }.joinToString("")
                        AlarmRepeat.EVERY -> "every:${c.everyDays}"
                    }
                    "A %02d:%02d %s %s | %s".format(c.hour, c.minute, day(c.date), repeat, c.label)
                }
                is VoiceCommand.ChangeAlarm -> "CHANGE:${c.op} " + if (c.all) "all" else "%02d:%02d".format(c.hour ?: -1, c.minute ?: -1)
                is VoiceCommand.PlayRadio -> "RADIO" + (c.station?.let { ":$it" } ?: "")
                VoiceCommand.StopRadio -> "STOPRADIO"
                is VoiceCommand.WatchTv -> "TV" + (c.channel?.let { ":$it" } ?: "")
                VoiceCommand.News -> "NEWS"
                is VoiceCommand.Podcast -> "PODCAST" + (c.query?.let { ":$it" } ?: "")
                VoiceCommand.StopPodcast -> "STOPPODCAST"
                VoiceCommand.Weather -> "WEATHER"
                VoiceCommand.Trivia -> "TRIVIA"
                is VoiceCommand.SearchPlaces -> "PLACES:${c.query}"
                is VoiceCommand.Navigate -> "NAV:${c.destination}"
                VoiceCommand.NavigateNextEvent -> "NAVNEXT"
                is VoiceCommand.OpenMapsApp -> "MAPS:${c.app}"
                is VoiceCommand.WebSearch -> "WEB:${c.query}"
            }
        }
        if (VoiceEventParser.isQuestion(spoken)) return "NONE"
        val asEvent = VoiceEventParser.wantsEvent(spoken, now, language) ||
            (fromAgenda && !VoiceReminderParser.isCountdown(spoken, language))
        if (asEvent) {
            VoiceEventParser.parse(spoken, now, language)?.let { return event(it) }
            if (!VoiceEventParser.mentionsWhen(spoken, now, language)) return "NOTE | " + VoiceNoteParser.noteText(spoken)
        }
        val reminder = VoiceReminderParser.parse(spoken, now, language)
        if (reminder == null) {
            VoiceEventParser.parse(spoken, now, language)?.let { return event(it) }
            return "NONE"
        }
        return "R +${ChronoUnit.MINUTES.between(now, reminder.at)} | ${reminder.label}"
    }

    private fun matches(expected: String, actual: String): Boolean = when {
        expected.startsWith("AI") -> actual == "NONE" || actual.startsWith("WEB")
        expected.contains("*") -> {
            val head = expected.substringBefore("*")
            actual.startsWith(head) && Regex(expected.split("*").joinToString(".*") { Regex.escape(it) }).containsMatchIn(actual)
        }
        else -> actual.startsWith(expected)
    }

    @Test
    fun `el banco de frases de voz se entiende entero`() {
        val lines = javaClass.getResourceAsStream("/voice_corpus.txt")!!.bufferedReader(Charsets.UTF_8).readLines()
        val failures = ArrayList<String>()
        var total = 0
        lines.forEachIndexed { i, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
            val cut = line.indexOf(" ;; ")
            require(cut > 0) { "Línea ${i + 1} mal formada: $line" }
            var expected = line.substring(0, cut).trim()
            val phrase = line.substring(cut + 4).trim()
            val fromAgenda = expected.startsWith("@")
            if (fromAgenda) expected = expected.substring(1).trim()
            total++
            val actual = try { classify(phrase, fromAgenda) } catch (e: Exception) { "CRASH ${e::class.simpleName}: ${e.message}" }
            if (!matches(expected, actual)) failures += "  línea ${i + 1}: «$phrase»\n      esperado: $expected\n      obtenido: $actual"
        }
        assertTrue("$total frases, ${failures.size} fallos:\n" + failures.take(40).joinToString("\n"), failures.isEmpty())
    }
}
