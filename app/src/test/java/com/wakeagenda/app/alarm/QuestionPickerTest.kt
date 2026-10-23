package com.wakeagenda.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class QuestionPickerTest {

    private val today = LocalDate.of(2026, 10, 23)

    @Before
    fun installBanks() = TestBanks.installAll()

    private fun item(text: String, expires: LocalDate? = null) = BankItem(text, "Sí", listOf("No", "Quizá", "Nunca"), expires)

    @Test
    fun familyIgnoresTheSpecificSubject() {
        assertEquals(
            QuestionPicker.family("¿Quién dirigió la película «Alien»?"),
            QuestionPicker.family("¿Quién dirigió la película «Casablanca»?"),
        )
        assertFalse(QuestionPicker.family("¿Cuál es la capital de Francia?") == QuestionPicker.family("¿Cuál es la moneda de Japón?"))
    }

    @Test
    fun expiredItemsAreNeverPicked() {
        val bank = listOf(
            item("Caducada uno", LocalDate.of(2026, 10, 22)),
            item("Caducada dos", LocalDate.of(2026, 1, 1)),
            item("Vigente hoy", LocalDate.of(2026, 10, 23)),
            item("Sin fecha"),
        )
        val rnd = Random(1)
        repeat(300) {
            val picked = QuestionPicker.pickItem(bank, emptySet(), emptySet(), today, rnd).text
            assertTrue("salió una caducada: $picked", picked == "Vigente hoy" || picked == "Sin fecha")
        }
    }

    @Test
    fun categoryWithOnlyExpiredQuestionsIsNotAvailable() {
        val banks = mapOf(
            QuestionCategory.CURRENT to listOf(item("Vieja", LocalDate.of(2026, 1, 1))),
            QuestionCategory.POLITICS to listOf(item("Atemporal")),
        )
        val available = QuestionPicker.availableCategories(banks, today)
        assertFalse(QuestionCategory.CURRENT in available)
        assertTrue(QuestionCategory.POLITICS in available)
        assertTrue("cálculo y lógica se generan siempre", QuestionCategory.MATH in available && QuestionCategory.LOGIC in available)
    }

    @Test
    fun pickedCategoriesAreDistinctAndPoliticsTopicsAppearOften() {
        val rnd = Random(42)
        val available = QuestionCategory.entries
        var topical = 0
        val draws = 3000
        repeat(draws) {
            val picked = QuestionPicker.pickCategories(available, 3, rnd)
            assertEquals(3, picked.toSet().size)
            topical += picked.count {
                it == QuestionCategory.POLITICS || it == QuestionCategory.GEOPOLITICS || it == QuestionCategory.CURRENT
            }
        }
        val share = topical.toDouble() / (draws * 3)
        // Con los pesos actuales deberían ser ~1/3 de las preguntas; muy por encima de 3/13 (23 %) que daría el azar uniforme.
        assertTrue("política+geopolítica+actualidad = $share", share in 0.28..0.40)
    }

    @Test
    fun hugeTemplatesDoNotCrushHandWrittenQuestions() {
        val bank = List(500) { item("¿Quién dirigió la película número $it?") } +
            List(20) { item("Pregunta propia ${'A' + it} ${it * 7} única") }
        val rnd = Random(5)
        var own = 0
        val draws = 4000
        repeat(draws) {
            if (QuestionPicker.pickItem(bank, emptySet(), emptySet(), today, rnd).text.startsWith("Pregunta propia")) own++
        }
        val share = own.toDouble() / draws
        // Por elemento serían el 3,8 %; por tipo de pregunta (peso √tamaño) salen cerca de la mitad.
        assertTrue("preguntas propias = $share", share in 0.35..0.60)
    }

    @Test
    fun avoidedFamiliesAreSkippedWhileOthersRemain() {
        val bank = List(50) { item("¿Cuál es la capital del país $it?") } + List(5) { item("Otra cosa distinta número $it aquí") }
        val avoid = setOf(QuestionPicker.family("¿Cuál es la capital del país 0?"))
        val rnd = Random(9)
        repeat(200) {
            assertFalse(QuestionPicker.pickItem(bank, emptySet(), avoid, today, rnd).text.startsWith("¿Cuál es la capital"))
        }
        // Si solo quedara ese tipo, se relaja la exigencia en vez de fallar.
        val onlyOne = List(5) { item("¿Cuál es la capital del país $it?") }
        assertTrue(QuestionPicker.pickItem(onlyOne, emptySet(), avoid, today, rnd).text.startsWith("¿Cuál es la capital"))
    }

    @Test
    fun excludedTextsAreAvoidedWhileFreshOnesRemain() {
        val bank = List(10) { item("Pregunta distinta número $it") }
        val exclude = bank.take(9).map { it.text }.toSet()
        val rnd = Random(3)
        repeat(100) { assertEquals(bank.last().text, QuestionPicker.pickItem(bank, exclude, emptySet(), today, rnd).text) }
    }

    @Test
    fun randomChallengeUsesThreeDifferentCategoriesAndTexts() {
        val rnd = Random(11)
        repeat(400) {
            val qs = QuestionGenerator.generateRandom(rnd, emptySet(), today)
            assertEquals(3, qs.size)
            assertEquals("categorías repetidas", 3, qs.map { it.category }.toSet().size)
            assertEquals("textos repetidos", 3, qs.map { it.text }.toSet().size)
            qs.forEach { q ->
                assertEquals("opciones distintas: ${q.text}", 4, q.options.toSet().size)
                assertTrue(q.correctIndex in q.options.indices)
            }
        }
    }

    @Test
    fun expiredCurrentAffairsNeverReachTheAlarm() {
        val expiring = TestBanks.load("questions_actualidad_es.tsv").values.flatten().filter { it.expires != null }.map { it.text }.toSet()
        assertTrue("el banco de actualidad debería tener preguntas con fecha", expiring.isNotEmpty())
        val farFuture = LocalDate.of(2035, 1, 1)
        val rnd = Random(21)
        var currentSeen = 0
        repeat(600) {
            QuestionGenerator.generateRandom(rnd, emptySet(), farFuture).forEach { q ->
                assertFalse("salió una pregunta caducada: ${q.text}", q.text in expiring)
                if (q.category == QuestionCategory.CURRENT) currentSeen++
            }
        }
        assertTrue("con fecha lejana debería seguir saliendo actualidad atemporal", currentSeen > 0)
    }

    @Test
    fun triviaKeepsWorkingFarInTheFuture() {
        val rnd = Random(2)
        // Una fecha tan lejana que solo quedan las preguntas sin caducidad; nunca debe lanzar.
        repeat(100) {
            QuestionCategory.entries.forEach { c ->
                val q = QuestionGenerator.random(c, rnd, emptySet(), LocalDate.of(2040, 1, 1))
                assertEquals(4, q.options.toSet().size)
            }
        }
    }
}
