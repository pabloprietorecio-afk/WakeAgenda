package com.wakeagenda.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class QuestionGeneratorTest {

    private val start = LocalDate.of(2026, 10, 20)

    @Before
    fun installBanks() = TestBanks.installAll()

    @Test
    fun alwaysThreeWellFormedQuestions() {
        for (dayOffset in 0L until 400L) {
            for (alarmId in listOf(1L, 2L, 17L)) {
                val questions = QuestionGenerator.generate(start.plusDays(dayOffset), alarmId)
                assertEquals(3, questions.size)
                questions.forEach { q ->
                    assertEquals("opciones distintas: ${q.text} ${q.options}", 4, q.options.toSet().size)
                    assertTrue(q.correctIndex in q.options.indices)
                    assertTrue(q.text.isNotBlank())
                }
            }
        }
    }

    @Test
    fun sameDayAndAlarmGivesSameQuestions() {
        assertEquals(QuestionGenerator.generate(start, 5), QuestionGenerator.generate(start, 5))
    }

    @Test
    fun questionsChangeFromDayToDay() {
        val sets = (0L until 14L).map { d -> QuestionGenerator.generate(start.plusDays(d), 1).map { it.text } }
        assertEquals("cada día debe ser distinto", 14, sets.toSet().size)
    }

    @Test
    fun noRepeatedQuestionWithinTheSameDay() {
        for (d in 0L until 200L) {
            val texts = QuestionGenerator.generate(start.plusDays(d), 1).map { it.text }
            assertEquals(texts.size, texts.toSet().size)
        }
    }

    @Test
    fun mathAnswersAreCorrect() {
        // Evalúa de forma independiente el enunciado y compara con la opción marcada como correcta.
        fun evaluate(text: String): Int {
            Regex("""^(\d+) ([+−×÷]) (\d+) =$""").matchEntire(text)?.let { m ->
                val a = m.groupValues[1].toInt(); val b = m.groupValues[3].toInt()
                return when (m.groupValues[2]) { "+" -> a + b; "−" -> a - b; "×" -> a * b; else -> a / b }
            }
            Regex("""^(\d+)% de (\d+) =$""").matchEntire(text)?.let { m ->
                val p = m.groupValues[1].toInt(); val n = m.groupValues[2].toInt()
                require(n * p % 100 == 0) { "porcentaje no exacto: $text" }
                return n * p / 100
            }
            Regex("""^(\d+)² =$""").matchEntire(text)?.let { return it.groupValues[1].toInt().let { n -> n * n } }
            Regex("""^(\d+) \+ (\d+) × (\d+) =$""").matchEntire(text)?.let { m ->
                return m.groupValues[1].toInt() + m.groupValues[2].toInt() * m.groupValues[3].toInt()
            }
            Regex("""^(\d+) × (\d+) − (\d+) =$""").matchEntire(text)?.let { m ->
                return m.groupValues[1].toInt() * m.groupValues[2].toInt() - m.groupValues[3].toInt()
            }
            error("formato inesperado: $text")
        }

        var checked = 0
        for (d in 0L until 600L) {
            for (alarmId in 1L..4L) {
                QuestionGenerator.generate(start.plusDays(d), alarmId).filter { it.category == QuestionCategory.MATH }.forEach { q ->
                    assertEquals(q.text, evaluate(q.text).toString(), q.options[q.correctIndex])
                    checked++
                }
            }
        }
        assertNotEquals("no se generó ninguna pregunta de cálculo", 0, checked)
    }

    @Test
    fun bankItemsAreWellFormed() {
        val allTexts = mutableListOf<String>()
        QuestionBank.byCategory.forEach { (category, items) ->
            items.forEach { item ->
                assertEquals("3 incorrectas en ${item.text}", 3, item.wrong.size)
                val all = item.wrong + item.correct
                assertEquals("opciones distintas en ${item.text}", 4, all.toSet().size)
                assertTrue("enunciado vacío en $category", item.text.isNotBlank())
                allTexts += item.text
            }
        }
        assertEquals("enunciados duplicados: " + allTexts.groupBy { it }.filter { it.value.size > 1 }.keys, allTexts.size, allTexts.toSet().size)
        assertTrue("el banco debe tener mucha variedad (${allTexts.size})", allTexts.size >= 200)
    }

    @Test
    fun everyCategoryAppearsOverTime() {
        val seen = mutableSetOf<QuestionCategory>()
        for (d in 0L until 120L) QuestionGenerator.generate(start.plusDays(d), 1).forEach { seen += it.category }
        assertEquals(QuestionCategory.entries.toSet(), seen)
    }

    @Test
    fun manyDifferentQuestionsInAMonth() {
        val texts = mutableSetOf<String>()
        for (d in 0L until 30L) QuestionGenerator.generate(start.plusDays(d), 1).forEach { texts += it.text }
        assertTrue("solo ${texts.size} preguntas distintas en 30 días", texts.size >= 70)
    }

    @Test
    fun randomChallengeIsDifferentEachTimeAndAvoidsSeen() {
        val seen = HashSet<String>()
        val sets = (0 until 30).map {
            val qs = QuestionGenerator.generateRandom(exclude = seen)
            assertEquals(3, qs.size)
            assertEquals(3, qs.map { it.text }.toSet().size)
            assertEquals(3, qs.map { it.category }.toSet().size)
            qs.forEach { q -> assertTrue("repetida: ${q.text}", seen.add(q.text)) }
            qs.map { it.text }
        }
        assertEquals(30, sets.toSet().size)
    }
}
