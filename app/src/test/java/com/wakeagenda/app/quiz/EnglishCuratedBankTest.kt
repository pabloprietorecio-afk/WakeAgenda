package com.wakeagenda.app.quiz

import com.wakeagenda.app.alarm.BankLoader
import com.wakeagenda.app.alarm.Question
import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.alarm.TestBanks
import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.tutor.TutorService
import com.wakeagenda.app.tutor.TutorTopics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Los bancos curados en inglés deben ser el reflejo línea a línea de los españoles: mismas categorías, fechas límite y vigencias. */
class EnglishCuratedBankTest {

    private fun lines(name: String): List<String> =
        File("src/main/assets/$name").also { assumeTrue("falta $name", it.exists()) }
            .readLines().filter { it.isNotBlank() && !it.startsWith("#") }

    private fun parity(es: String, en: String) {
        val a = lines(es).map { it.split('\t') }
        val b = lines(en).map { it.split('\t') }
        assertEquals("distinto número de preguntas en $en", a.size, b.size)
        assertEquals("$en: líneas mal formadas", b.size, TestBanks.load(en).values.sumOf { it.size })
        a.zip(b).forEachIndexed { i, (x, y) ->
            val where = "$en línea ${i + 1}: ${y.getOrNull(1)}"
            assertEquals("categoría distinta en $where", x[0], y[0])
            assertEquals("fecha límite distinta en $where", x.getOrElse(6) { "" }, y.getOrElse(6) { "" })
            assertEquals("vigencia distinta en $where", x.getOrElse(8) { "" }, y.getOrElse(8) { "" })
            assertEquals("tema ausente o sobrante en $where", x.getOrElse(7) { "" }.isNotBlank(), y.getOrElse(7) { "" }.isNotBlank())
            assertEquals("correcta repetida entre opciones en $where", 4, y.subList(2, 6).map { it.lowercase() }.toSet().size)
            assertTrue("enunciado demasiado largo en $where", y[1].length <= 160)
            assertTrue("opción demasiado larga en $where", y.subList(2, 6).all { it.length <= 80 })
            assertTrue("parece sin traducir en $where", !y[1].contains('¿'))
        }
    }

    @Test
    fun politicsEnglishMirrorsSpanish() = parity("questions_politica_es.tsv", "questions_politica_en.tsv")

    @Test
    fun currentAffairsEnglishMirrorsSpanish() = parity("questions_actualidad_es.tsv", "questions_actualidad_en.tsv")

    @Test
    fun englishFilesAreLoadedAtStartup() {
        assertTrue(BankLoader.ASSET_FILES_EN.containsAll(listOf("questions_politica_en.tsv", "questions_actualidad_en.tsv")))
    }

    @Test
    fun tutorUsesTheWikipediaOfTheAppLanguage() {
        assertEquals("es.wikipedia.org", TutorService.host(AppLanguage.ES))
        assertEquals("en.wikipedia.org", TutorService.host(AppLanguage.EN))
    }

    @Test
    fun englishCurlyQuotesAreTutorTopics() {
        val q = Question(QuestionCategory.ARTS, "Who wrote “Don Quixote”?", listOf("Cervantes", "Lope", "Quevedo", "Góngora"), 0)
        assertTrue(TutorTopics.candidates(q).any { it.title == "Don Quixote" && !it.aboutAnswer })
    }
}
