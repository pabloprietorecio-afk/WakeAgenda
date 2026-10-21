package com.wakeagenda.app.quiz

import com.wakeagenda.app.tv.TvProgram
import com.wakeagenda.app.tv.TvSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class TvSelectionTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private fun sec(h: Int, m: Int = 0, day: Int = 21) = LocalDateTime.of(2026, 10, day, h, m).atZone(zone).toEpochSecond()
    private fun p(channel: String, h: Int, durMin: Int, title: String, genre: String?, day: Int = 21, desc: String = "") =
        TvProgram(channel, sec(h, 0, day), sec(h, 0, day) + durMin * 60, title, desc, genre)

    @Test
    fun parsesOnlyKnownChannelsAndValidEvents() {
        val json = """[
          {"name":"La1.TV","events":[{"hi":100,"hf":200,"t":"Peli","d":"x","g":"FILM"},{"hi":300,"hf":250,"t":"Mal","d":""},{"hi":1,"hf":2,"t":"","d":""}]},
          {"name":"Squirrel.TV","events":[{"hi":100,"hf":200,"t":"Otra","d":""}]}
        ]"""
        val list = TvSelection.parse(json)
        assertEquals(1, list.size)
        assertEquals("La 1", list[0].channel)
        assertEquals("FILM", list[0].genre)
    }

    @Test
    fun picksFilmsInPrimeTimeFirstAndSkipsNewsKidsAndFinished() {
        val now = sec(19, 0)
        val programs = listOf(
            p("La 1", 21, 30, "Telediario 2", "NEWS"),
            p("Cuatro", 22, 120, "Gran película", "FILM"),
            p("Telecinco", 22, 90, "Una serie", "SERIES"),
            p("La 2", 16, 60, "Ya emitido", "FILM"),
            p("Be Mad", 23, 100, "Peli de madrugada", "FILM"),
            p("FDF", 20, 60, "Dibujos", "KIDS"),
            p("La 1", 21, 60, "Love Shopping", "ENTERTAINMENT"),
            p("La 2", 20, 10, "Cortito", "FILM"),
            p("La 1", 21, 60, "Gran película", "FILM"),
        )
        val picks = TvSelection.pick(programs, now, zone)
        assertEquals(listOf("Gran película", "Una serie", "Peli de madrugada"), picks.map { it.title })
    }

    @Test
    fun skipsProgramsThatStartedLongAgoButKeepsJustStarted() {
        val now = sec(21, 10)
        val picks = TvSelection.pick(
            listOf(p("La 1", 21, 120, "Casi al empezar", "FILM"), p("La 2", 20, 180, "Empezó hace rato", "FILM")),
            now, zone,
        )
        assertEquals(listOf("Casi al empezar"), picks.map { it.title })
    }

    @Test
    fun nightProgramsUntilThreeAreTodayAndNextDayIsNot() {
        val now = sec(22, 0)
        val picks = TvSelection.pick(
            listOf(p("La 1", 2, 90, "Madrugada", "FILM", day = 22), p("La 1", 9, 90, "Mañana", "FILM", day = 22)),
            now, zone,
        )
        assertEquals(listOf("Madrugada"), picks.map { it.title })
        assertTrue(TvSelection.genreLabel("FILM") == "Película")
    }
}
