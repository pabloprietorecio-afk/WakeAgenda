package com.wakeagenda.app.quiz

import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.alarm.TestBanks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Valida los bancos curados de política, geopolítica y actualidad (assets/questions_politica_es.tsv y questions_actualidad_es.tsv). */
class CuratedBankTest {

    private fun rawLines(name: String): List<String> =
        File("src/main/assets/$name").also { assumeTrue("falta $name", it.exists()) }
            .readLines().filter { it.isNotBlank() && !it.startsWith("#") }

    private fun check(name: String, allowed: Set<QuestionCategory>, minimum: Int) {
        val raw = rawLines(name)
        val parsed = TestBanks.load(name)
        val items = parsed.values.flatten()
        assertEquals("líneas mal formadas en $name", raw.size, items.size)
        assertTrue("$name solo tiene ${items.size} preguntas", items.size >= minimum)
        assertTrue("categorías no permitidas en $name: ${parsed.keys}", allowed.containsAll(parsed.keys))
        assertEquals("enunciados repetidos en $name", items.size, items.map { it.text }.toSet().size)
        items.forEach { item ->
            val where = "$name: ${item.text}"
            assertTrue("enunciado demasiado largo en $where", item.text.length <= 160)
            assertTrue("opción demasiado larga en $where", (item.wrong + item.correct).all { it.length <= 80 })
            assertTrue("la correcta está entre las falsas en $where", item.correct !in item.wrong)
            assertEquals("opciones repetidas en $where", 4, (item.wrong + item.correct).map { it.lowercase() }.toSet().size)
            item.expires?.let {
                assertTrue("fecha límite absurda en $where", it.isAfter(LocalDate.of(2026, 1, 1)) && it.isBefore(LocalDate.of(2032, 1, 1)))
                // Lo que caduca debe enseñar el mes en que se comprobó: «(octubre 2026)».
                assertTrue("falta la columna «vigente a» en $where", item.asOf != null)
            }
            item.asOf?.let {
                assertTrue("vigencia fuera de rango en $where", it >= java.time.YearMonth.of(2026, 1) && it <= java.time.YearMonth.of(2032, 1))
                assertTrue("enunciado con fecha demasiado largo en $where", item.text.length + 16 <= 175)
            }
            item.topic?.let {
                assertTrue("tema vacío o enorme en $where", it.isNotBlank() && it.length <= 100 && '|' !in it)
            }
        }
        // Casi todas llevan tema para el tutor; las que no, es porque no hay nada que explicar.
        val withTopic = items.count { it.topic != null }
        assertTrue("$name: solo $withTopic de ${items.size} tienen tema", withTopic * 100 >= items.size * 90)
    }

    @Test
    fun politicsAndGeopoliticsBankIsWellFormed() =
        check("questions_politica_es.tsv", setOf(QuestionCategory.POLITICS, QuestionCategory.GEOPOLITICS), 250)

    @Test
    fun currentAffairsBankIsWellFormed() = check("questions_actualidad_es.tsv", setOf(QuestionCategory.CURRENT), 50)

    @Test
    fun everyNewCategoryHasEnoughQuestions() {
        TestBanks.installAll()
        val banks = com.wakeagenda.app.alarm.QuestionBank.byCategory
        listOf(QuestionCategory.POLITICS to 80, QuestionCategory.GEOPOLITICS to 120, QuestionCategory.CURRENT to 50).forEach { (c, n) ->
            assertTrue("$c tiene solo ${banks[c].orEmpty().size}", banks[c].orEmpty().size >= n)
        }
    }
}
