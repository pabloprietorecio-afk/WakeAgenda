package com.wakeagenda.app.i18n

import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.Recurrence
import com.wakeagenda.app.domain.model.RepeatMode
import com.wakeagenda.app.morning.NewsService
import com.wakeagenda.app.quiz.Scoring
import com.wakeagenda.app.ui.agenda.AgendaMode
import com.wakeagenda.app.ui.theme.ThemeMode
import com.wakeagenda.app.ui.util.longLabel
import com.wakeagenda.app.ui.util.monthYearLabel
import com.wakeagenda.app.ui.util.relativeLabel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/** Español, inglés, francés, alemán e italiano: el motor de textos, las fechas y las frases que dependen del idioma. */
class FiveLanguagesTest {

    @After fun reset() = LanguageManager.overrideForTests(null)

    private fun inLanguage(language: AppLanguage, block: () -> Unit) {
        LanguageManager.overrideForTests(language)
        block()
    }

    // Un sábado.
    private val saturday = LocalDate.of(2026, 5, 16)

    @Test
    fun theFiveLanguagesAreOffered() {
        assertEquals(listOf("es", "en", "fr", "de", "it"), AppLanguage.entries.map { it.tag })
        assertEquals(
            listOf("Español", "English", "Français", "Deutsch", "Italiano"),
            AppLanguage.entries.map { it.nativeName },
        )
        assertEquals(AppLanguage.FR, AppLanguage.fromSystemCode("fr"))
        assertEquals(AppLanguage.DE, AppLanguage.fromSystemCode("de"))
        assertEquals(AppLanguage.IT, AppLanguage.fromSystemCode("it"))
        assertNull(AppLanguage.fromSystemCode("pt"))
        assertNull(AppLanguage.fromSystemCode(null))
    }

    @Test
    fun trPicksTheTextOfTheActiveLanguage() {
        val expected = mapOf(
            AppLanguage.ES to "es", AppLanguage.EN to "en", AppLanguage.FR to "fr",
            AppLanguage.DE to "de", AppLanguage.IT to "it",
        )
        expected.forEach { (language, text) ->
            inLanguage(language) { assertEquals(text, tr("es", "en", "fr", "de", "it")) }
        }
    }

    @Test
    fun longDatesFollowEachLanguage() {
        val expected = mapOf(
            AppLanguage.ES to "Sábado, 16 de mayo",
            AppLanguage.EN to "Saturday, 16 May",
            AppLanguage.FR to "Samedi 16 mai",
            AppLanguage.DE to "Samstag, 16. Mai",
            AppLanguage.IT to "Sabato 16 maggio",
        )
        expected.forEach { (language, text) -> inLanguage(language) { assertEquals(text, saturday.longLabel()) } }
    }

    @Test
    fun monthAndRelativeDatesFollowEachLanguage() {
        val months = mapOf(
            AppLanguage.ES to "Mayo 2026", AppLanguage.EN to "May 2026", AppLanguage.FR to "Mai 2026",
            AppLanguage.DE to "Mai 2026", AppLanguage.IT to "Maggio 2026",
        )
        months.forEach { (language, text) -> inLanguage(language) { assertEquals(text, saturday.monthYearLabel()) } }

        val today = mapOf(
            AppLanguage.ES to "Hoy, 16 de mayo",
            AppLanguage.EN to "Today, 16 May",
            AppLanguage.FR to "Aujourd’hui, 16 mai",
            AppLanguage.DE to "Heute, 16. Mai",
            AppLanguage.IT to "Oggi, 16 maggio",
        )
        today.forEach { (language, text) -> inLanguage(language) { assertEquals(text, saturday.relativeLabel(today = saturday)) } }
    }

    @Test
    fun weeklyRepetitionIsPhrasedPerLanguage() {
        val expected = mapOf(
            AppLanguage.ES to "Se repite cada semana (los sábados)",
            AppLanguage.EN to "Repeats every week on Saturdays",
            AppLanguage.FR to "Se répète chaque semaine (les samedis)",
            AppLanguage.DE to "Wiederholt sich jede Woche (immer samstags)",
            AppLanguage.IT to "Si ripete ogni settimana (ogni sabato)",
        )
        expected.forEach { (language, text) ->
            inLanguage(language) { assertEquals(text, Recurrence.describe(EventRepeat.WEEKLY, 1, saturday)) }
        }
    }

    @Test
    fun yearlyRepetitionIsPhrasedPerLanguage() {
        val expected = mapOf(
            AppLanguage.FR to "Se répète chaque année, le 16 mai",
            AppLanguage.DE to "Wiederholt sich jedes Jahr am 16. Mai",
            AppLanguage.IT to "Si ripete ogni anno, il 16 maggio",
        )
        expected.forEach { (language, text) ->
            inLanguage(language) { assertEquals(text, Recurrence.describe(EventRepeat.YEARLY, 1, saturday)) }
        }
    }

    @Test
    fun levelTitlesExistInEveryLanguage() {
        val first = mapOf(
            AppLanguage.ES to "Dormilón", AppLanguage.EN to "Sleepyhead", AppLanguage.FR to "Marmotte",
            AppLanguage.DE to "Langschläfer", AppLanguage.IT to "Dormiglione",
        )
        val last = mapOf(
            AppLanguage.ES to "Leyenda", AppLanguage.EN to "Legend", AppLanguage.FR to "Légende",
            AppLanguage.DE to "Legende", AppLanguage.IT to "Leggenda",
        )
        AppLanguage.entries.forEach { language ->
            inLanguage(language) {
                assertEquals(first[language], Scoring.levelFor(0).title)
                assertEquals(last[language], Scoring.levelFor(Scoring.xpForLevel(10)).title)
            }
        }
    }

    @Test
    fun enumLabelsAreFilledAndDistinctInEveryLanguage() {
        val groups: List<Pair<String, List<String>>> = AppLanguage.entries.flatMap { language ->
            LanguageManager.overrideForTests(language)
            listOf(
                "ThemeMode/$language" to ThemeMode.entries.map { it.label },
                "RepeatMode/$language" to RepeatMode.entries.map { it.label },
                "EventCategory/$language" to EventCategory.entries.map { it.label },
                "EventRepeat/$language" to EventRepeat.entries.map { it.label },
                "AgendaMode/$language" to AgendaMode.entries.map { it.label },
                "QuestionCategory/$language" to QuestionCategory.entries.map { it.label },
            )
        }
        groups.forEach { (name, labels) ->
            assertTrue("$name tiene etiquetas vacías: $labels", labels.none { it.isBlank() })
            assertEquals("$name tiene etiquetas repetidas: $labels", labels.size, labels.toSet().size)
        }
    }

    @Test
    fun headlinesAreReadInTheLanguageTheyAreWrittenIn() {
        inLanguage(AppLanguage.EN) { assertEquals(Locale.UK, NewsService.headlinesLocale()) }
        mapOf(AppLanguage.ES to "es", AppLanguage.FR to "fr", AppLanguage.DE to "de", AppLanguage.IT to "it")
            .forEach { (language, code) ->
                inLanguage(language) { assertEquals(code, NewsService.headlinesLocale().language) }
            }
    }

    @Test
    fun everyLanguageHasItsOwnNewsSources() {
        // Sin depender del país: en francés, alemán e italiano hay una fuente en su idioma.
        listOf(AppLanguage.EN, AppLanguage.FR, AppLanguage.DE, AppLanguage.IT).forEach { language ->
            inLanguage(language) { assertTrue("$language sin fuentes", NewsService.feedsFor("XX")!!.isNotEmpty()) }
        }
        val urls = listOf(AppLanguage.FR, AppLanguage.DE, AppLanguage.IT).map { language ->
            LanguageManager.overrideForTests(language)
            NewsService.feedsFor("XX")!!.map { it.url }
        }
        assertEquals("las fuentes no se repiten entre idiomas", urls.flatten().size, urls.flatten().toSet().size)
        assertTrue(urls.flatten().all { it.startsWith("https://") })
    }

    @Test
    fun spanishNewsStillDependOnTheCountry() {
        inLanguage(AppLanguage.ES) {
            assertTrue(NewsService.feedsFor("ES")!!.isNotEmpty())
            assertNull(NewsService.feedsFor("FR"))
        }
    }

    @Test
    fun quotesAndMorningPhrasesExistInEveryLanguage() {
        AppLanguage.entries.forEach { language ->
            inLanguage(language) {
                assertEquals("$language: citas", 144, com.wakeagenda.app.ui.util.Quotes.all.size)
                assertTrue("$language: frases", com.wakeagenda.app.morning.MorningText.phraseCount >= 30)
                assertEquals("$language: citas repetidas", 144, com.wakeagenda.app.ui.util.Quotes.all.toSet().size)
            }
        }
        // Lo que no se tradujo se vería en español en una interfaz en otro idioma.
        listOf(AppLanguage.FR, AppLanguage.DE, AppLanguage.IT).forEach { language ->
            inLanguage(language) {
                val all = com.wakeagenda.app.ui.util.Quotes.all
                assertTrue("$language: quedan citas en español", all.none { it.contains('¿') || it.contains('¡') || it.contains("Hoy ") })
            }
        }
    }

    @Test
    fun frenchGreetingKeepsTheNarrowSpaceBeforeExclamation() {
        inLanguage(AppLanguage.FR) { assertTrue(com.wakeagenda.app.morning.MorningText.greeting("", 9).endsWith("\u00A0!")) }
        inLanguage(AppLanguage.ES) { assertTrue(com.wakeagenda.app.morning.MorningText.greeting("", 9).startsWith("¡")) }
        inLanguage(AppLanguage.DE) { assertTrue(com.wakeagenda.app.morning.MorningText.greeting("", 9).endsWith("!")) }
    }
}
