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

/** Español, inglés, francés, alemán, italiano y japonés: el motor de textos, las fechas y las frases que dependen del idioma. */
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
        assertEquals(listOf("es", "en", "fr", "de", "it", "ja"), AppLanguage.entries.map { it.tag })
        assertEquals(
            listOf("Español", "English", "Français", "Deutsch", "Italiano", "日本語"),
            AppLanguage.entries.map { it.nativeName },
        )
        assertEquals(AppLanguage.FR, AppLanguage.fromSystemCode("fr"))
        assertEquals(AppLanguage.DE, AppLanguage.fromSystemCode("de"))
        assertEquals(AppLanguage.IT, AppLanguage.fromSystemCode("it"))
        assertEquals(AppLanguage.JA, AppLanguage.fromSystemCode("ja"))
        assertNull(AppLanguage.fromSystemCode("pt"))
        assertNull(AppLanguage.fromSystemCode(null))
    }

    @Test
    fun trPicksTheTextOfTheActiveLanguage() {
        val expected = mapOf(
            AppLanguage.ES to "es", AppLanguage.EN to "en", AppLanguage.FR to "fr",
            AppLanguage.DE to "de", AppLanguage.IT to "it", AppLanguage.JA to "ja",
        )
        expected.forEach { (language, text) ->
            inLanguage(language) { assertEquals(text, tr("es", "en", "fr", "de", "it", "ja")) }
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
            AppLanguage.JA to "5月16日 土曜日",
        )
        expected.forEach { (language, text) -> inLanguage(language) { assertEquals(text, saturday.longLabel()) } }
    }

    @Test
    fun monthAndRelativeDatesFollowEachLanguage() {
        val months = mapOf(
            AppLanguage.ES to "Mayo 2026", AppLanguage.EN to "May 2026", AppLanguage.FR to "Mai 2026",
            AppLanguage.DE to "Mai 2026", AppLanguage.IT to "Maggio 2026", AppLanguage.JA to "2026年5月",
        )
        months.forEach { (language, text) -> inLanguage(language) { assertEquals(text, saturday.monthYearLabel()) } }

        val today = mapOf(
            AppLanguage.ES to "Hoy, 16 de mayo",
            AppLanguage.EN to "Today, 16 May",
            AppLanguage.FR to "Aujourd’hui, 16 mai",
            AppLanguage.DE to "Heute, 16. Mai",
            AppLanguage.IT to "Oggi, 16 maggio",
            AppLanguage.JA to "今日, 5月16日",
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
            AppLanguage.DE to "Langschläfer", AppLanguage.IT to "Dormiglione", AppLanguage.JA to "ねぼすけ",
        )
        val last = mapOf(
            AppLanguage.ES to "Leyenda", AppLanguage.EN to "Legend", AppLanguage.FR to "Légende",
            AppLanguage.DE to "Legende", AppLanguage.IT to "Leggenda", AppLanguage.JA to "伝説",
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
        mapOf(AppLanguage.ES to "es", AppLanguage.FR to "fr", AppLanguage.DE to "de", AppLanguage.IT to "it", AppLanguage.JA to "ja")
            .forEach { (language, code) ->
                inLanguage(language) { assertEquals(code, NewsService.headlinesLocale().language) }
            }
    }

    @Test
    fun everyLanguageHasItsOwnNewsSources() {
        // Sin depender del país: en francés, alemán e italiano hay una fuente en su idioma.
        listOf(AppLanguage.EN, AppLanguage.FR, AppLanguage.DE, AppLanguage.IT, AppLanguage.JA).forEach { language ->
            inLanguage(language) { assertTrue("$language sin fuentes", NewsService.feedsFor("XX")!!.isNotEmpty()) }
        }
        val urls = listOf(AppLanguage.FR, AppLanguage.DE, AppLanguage.IT, AppLanguage.JA).map { language ->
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
        listOf(AppLanguage.FR, AppLanguage.DE, AppLanguage.IT, AppLanguage.JA).forEach { language ->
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
        // En japonés el nombre va delante, con «さん».
        inLanguage(AppLanguage.JA) { assertEquals("パブロさん、おはようございます！", com.wakeagenda.app.morning.MorningText.greeting("パブロ", 9)) }
    }

    @Test
    fun placeDescriptionsFromOpenStreetMapInFrenchGermanItalian() {
        fun describe() = com.wakeagenda.app.weather.PlaceInfoService.describeOsm(
            "La Ingrata", "cafe", "spanish", "Avenida de Europa", "20", "Pozuelo de Alarcón", "",
        )
        inLanguage(AppLanguage.FR) { assertEquals("La Ingrata est un café de cuisine espagnole. Adresse\u00A0: Avenida de Europa 20, Pozuelo de Alarcón.", describe()) }
        inLanguage(AppLanguage.DE) { assertEquals("La Ingrata ist ein Café mit spanischer Küche. Adresse: Avenida de Europa 20, Pozuelo de Alarcón.", describe()) }
        inLanguage(AppLanguage.IT) { assertEquals("La Ingrata è un caffè di cucina spagnola. Indirizzo: Avenida de Europa 20, Pozuelo de Alarcón.", describe()) }
        inLanguage(AppLanguage.JA) { assertEquals("La Ingrataはスペイン料理のカフェです。住所：Avenida de Europa 20, Pozuelo de Alarcón。", describe()) }
        // Las descripciones en español e inglés no cambian.
        inLanguage(AppLanguage.ES) { assertEquals("La Ingrata es una cafetería de cocina española ubicada en Avenida de Europa 20, Pozuelo de Alarcón.", describe()) }
        listOf(AppLanguage.FR, AppLanguage.DE, AppLanguage.IT).forEach { language ->
            inLanguage(language) {
                assertNull(com.wakeagenda.app.weather.PlaceInfoService.describeOsm("X", "unknown_type", "", "", "", "", ""))
            }
        }
    }

    @Test
    fun openingHoursAndFeaturesUseTheLanguageOfTheApp() {
        val raw = "Mo-Fr 08:00-20:00; Sa off"
        assertEquals("lun-ven 08:00-20:00 · sam fermé", com.wakeagenda.app.weather.OsmDescriptions.hours(raw, AppLanguage.FR))
        assertEquals("Mo-Fr 08:00-20:00 · Sa geschlossen", com.wakeagenda.app.weather.OsmDescriptions.hours(raw, AppLanguage.DE))
        assertEquals("lun-ven 08:00-20:00 · sab chiuso", com.wakeagenda.app.weather.OsmDescriptions.hours(raw, AppLanguage.IT))
        val extras = com.wakeagenda.app.weather.OsmExtras(openingHours = "Mo-Su 09:00-23:00", terrace = true, phone = "+34 910 000 000")
        val expected = mapOf(
            AppLanguage.FR to listOf("Dispose de\u00A0: terrasse.", "Horaires\u00A0: lun-dim 09:00-23:00.", "Téléphone\u00A0: +34 910 000 000."),
            AppLanguage.DE to listOf("Ausstattung: Terrasse.", "Öffnungszeiten: Mo-So 09:00-23:00.", "Telefon: +34 910 000 000."),
            AppLanguage.IT to listOf("Offre: terrazza.", "Orari: lun-dom 09:00-23:00.", "Telefono: +34 910 000 000."),
        )
        expected.forEach { (language, parts) ->
            inLanguage(language) {
                val text = com.wakeagenda.app.weather.PlaceInfoService.describeOsm("X", "restaurant", "", "", "", "", "", extras)!!
                parts.forEach { assertTrue("$language: falta «$it» en «$text»", text.contains(it)) }
            }
        }
    }

    @Test
    fun placeSearchTermsExistInEveryLanguage() {
        val kinds = com.wakeagenda.app.weather.PlaceKind.entries
        AppLanguage.entries.forEach { language ->
            inLanguage(language) {
                kinds.forEach { assertTrue("$language/$it", com.wakeagenda.app.weather.NearbyPlacesService.nominatimTerms(it).isNotEmpty()) }
            }
        }
        // Se busca con las palabras del idioma, no con las españolas.
        inLanguage(AppLanguage.FR) { assertEquals(listOf("musée"), com.wakeagenda.app.weather.NearbyPlacesService.nominatimTerms(com.wakeagenda.app.weather.PlaceKind.CULTURE)) }
        inLanguage(AppLanguage.DE) { assertEquals(listOf("Museum"), com.wakeagenda.app.weather.NearbyPlacesService.nominatimTerms(com.wakeagenda.app.weather.PlaceKind.CULTURE)) }
        inLanguage(AppLanguage.IT) { assertEquals(listOf("museo"), com.wakeagenda.app.weather.NearbyPlacesService.nominatimTerms(com.wakeagenda.app.weather.PlaceKind.CULTURE)) }
        inLanguage(AppLanguage.JA) { assertEquals(listOf("博物館", "美術館"), com.wakeagenda.app.weather.NearbyPlacesService.nominatimTerms(com.wakeagenda.app.weather.PlaceKind.CULTURE)) }
    }
}
