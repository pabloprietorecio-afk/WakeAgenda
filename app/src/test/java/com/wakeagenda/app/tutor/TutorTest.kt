package com.wakeagenda.app.tutor

import com.wakeagenda.app.alarm.Question
import com.wakeagenda.app.alarm.QuestionCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class TutorTest {

    private fun q(
        text: String,
        correct: String,
        category: QuestionCategory = QuestionCategory.HISTORY,
        topic: String? = null,
        asOf: YearMonth? = null,
    ) = Question(category, text, listOf("Uno", correct, "Dos", "Tres"), 1, topic, asOf)

    @Test
    fun explicitTopicComesFirstThenQuotedTitlesThenTheAnswer() {
        val c = TutorTopics.candidates(q("¿Quién escribió «El Príncipe»?", "Nicolás Maquiavelo", topic = "Maquiavelo"))
        assertEquals(listOf("Maquiavelo", "El Príncipe", "Nicolás Maquiavelo"), c.map { it.title })
        assertEquals(listOf(false, false, true), c.map { it.aboutAnswer })
    }

    @Test
    fun numbersAndLowercaseAnswersAreNotTopics() {
        assertTrue(TutorTopics.candidates(q("¿Cuántos senadores?", "100")).isEmpty())
        assertTrue(TutorTopics.candidates(q("¿Qué es el veto?", "derecho a bloquear una decisión")).isEmpty())
        assertTrue(TutorTopics.candidates(q("¿En qué año?", "1978")).isEmpty())
    }

    @Test
    fun mathLogicAndLanguageHaveNoTutor() {
        for (cat in listOf(QuestionCategory.MATH, QuestionCategory.LOGIC, QuestionCategory.LANGUAGE)) {
            assertTrue(TutorTopics.candidates(q("¿Pregunta «Algo»?", "Madrid", cat, topic = "Madrid")).isEmpty())
        }
    }

    @Test
    fun duplicatedTopicsAreMergedIgnoringCase() {
        val c = TutorTopics.candidates(q("¿Quién pintó «Guernica»?", "Pablo Picasso", topic = "guernica"))
        assertEquals(listOf("guernica", "Pablo Picasso"), c.map { it.title })
    }

    @Test
    fun spoilerFreeTopicOnlyWhenNotJustTheAnswer() {
        assertFalse(TutorTopics.hasSpoilerFreeTopic(q("¿Quién descubrió la penicilina?", "Alexander Fleming")))
        assertTrue(TutorTopics.hasSpoilerFreeTopic(q("¿Quién descubrió la penicilina?", "Alexander Fleming", topic = "Penicilina")))
    }

    @Test
    fun displayTextShowsTheMonthOnlyForDatedQuestions() {
        val plain = q("¿Quién es el presidente?", "A")
        assertEquals("¿Quién es el presidente?", plain.displayText)
        val dated = q("¿Quién es el presidente de EE. UU.?", "A", asOf = YearMonth.of(2026, 10))
        assertEquals("¿Quién es el presidente de EE. UU.? (octubre 2026)", dated.displayText)
        // El identificador de historial no cambia con la fecha.
        assertEquals("¿Quién es el presidente de EE. UU.?", dated.text)
    }

    @Test
    fun parsesAWikipediaSummary() {
        val json = """{"type":"standard","title":"Montesquieu","description":"filósofo y jurista francés",
            "extract":"Charles-Louis de Secondat, barón de Montesquieu, fue un filósofo y jurista francés de la Ilustración.",
            "content_urls":{"desktop":{"page":"https://es.wikipedia.org/wiki/Montesquieu"}}}"""
        val info = TutorService.parseSummary(json)
        assertNotNull(info)
        assertEquals("Montesquieu", info!!.title)
        assertEquals("filósofo y jurista francés", info.description)
        assertEquals("https://es.wikipedia.org/wiki/Montesquieu", info.url)
        assertFalse(info.aboutAnswer)
    }

    @Test
    fun disambiguationPagesAndEmptyExtractsAreRejected() {
        assertNull(TutorService.parseSummary("""{"type":"disambiguation","title":"Júpiter","extract":"Júpiter puede referirse a varias cosas distintas aquí."}"""))
        assertNull(TutorService.parseSummary("""{"type":"standard","title":"Algo","extract":"Corto"}"""))
        assertNull(TutorService.parseSummary("""{"type":"standard","extract":"Un texto suficientemente largo para no ser descartado por corto."}"""))
    }

    @Test
    fun missingUrlFallsBackToTheArticleAddress() {
        val info = TutorService.parseSummary("""{"title":"Plan Marshall","extract":"El Plan Marshall fue un programa de ayuda económica de Estados Unidos."}""")!!
        assertEquals("https://es.wikipedia.org/wiki/Plan%20Marshall".replace("%20", "_"), info.url.replace("%20", "_"))
    }

    @Test
    fun parsesSearchResults() {
        val json = """{"query":{"search":[{"title":"Júpiter (planeta)"},{"title":"Júpiter (mitología)"},{"title":""}]}}"""
        assertEquals(listOf("Júpiter (planeta)", "Júpiter (mitología)"), TutorService.parseSearch(json))
        assertTrue(TutorService.parseSearch("""{"batchcomplete":true}""").isEmpty())
    }

    @Test
    fun shortenCutsAtASentenceBoundary() {
        val text = "Primera frase larga de ejemplo. ".repeat(30).trim()
        val cut = TutorService.shorten(text, 200)
        assertTrue(cut.length <= 200)
        assertTrue(cut.endsWith("."))
        assertEquals("Corto.", TutorService.shorten("Corto."))
    }

    @Test
    fun aFicheThatRevealsTheAnswerIsHeldBack() {
        val info = TutorInfo(
            "Napoleón", "emperador francés",
            "Napoleón Bonaparte nació en Ajaccio, en 1769, y fue emperador de los franceses.", "https://x", false,
        )
        assertTrue(TutorService.revealsAnswer(info, "1769"))
        assertTrue(TutorService.revealsAnswer(info, "Ajaccio"))
        assertFalse(TutorService.revealsAnswer(info, "1779"))
        // Palabra completa: «1769» no está dentro de «17690».
        val other = info.copy(extract = "Cifra 17690 en el texto.")
        assertFalse(TutorService.revealsAnswer(other, "1769"))
        // Respuestas cortas no se comprueban (aparecerían por casualidad).
        assertFalse(TutorService.revealsAnswer(info, "5"))
        // Sin tildes ni mayúsculas.
        assertTrue(TutorService.revealsAnswer(info.copy(extract = "Nació en CÓRCEGA."), "Corcega"))
    }

    @Test
    fun properNounsInTheQuestionAreSpoilerFreeTopics() {
        assertEquals(listOf("Arabia Saudí"), TutorTopics.properNouns("¿En qué continente está Arabia Saudí?"))
        assertEquals(listOf("Segunda Guerra Mundial"), TutorTopics.properNouns("¿En qué año terminó la Segunda Guerra Mundial?"))
        assertEquals(listOf("Reino de Aragón"), TutorTopics.properNouns("¿Quién gobernó el Reino de Aragón en 1300?"))
        assertTrue(TutorTopics.properNouns("¿Cuál es la capital más grande?").isEmpty())
        val c = TutorTopics.candidates(q("¿En qué continente está Arabia Saudí?", "Asia", QuestionCategory.GEOGRAPHY))
        assertEquals(listOf("Arabia Saudí", "Asia"), c.map { it.title })
        assertTrue(TutorTopics.hasSpoilerFreeTopic(q("¿En qué continente está Arabia Saudí?", "Asia", QuestionCategory.GEOGRAPHY)))
    }
}
