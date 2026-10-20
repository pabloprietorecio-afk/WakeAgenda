package com.wakeagenda.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuestionGeneratorTest {

    private val start = LocalDate.of(2026, 10, 20)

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
        // Revisa que la opción marcada como correcta coincide con la operación del enunciado.
        val regex = Regex("""^(\d+) ([+−×]) (\d+) =$""")
        var checked = 0
        for (d in 0L until 300L) {
            QuestionGenerator.generate(start.plusDays(d), 3).filter { it.category == QuestionCategory.MATH }.forEach { q ->
                val m = regex.matchEntire(q.text) ?: error("formato inesperado: ${q.text}")
                val a = m.groupValues[1].toInt()
                val b = m.groupValues[3].toInt()
                val expected = when (m.groupValues[2]) {
                    "+" -> a + b
                    "−" -> a - b
                    else -> a * b
                }
                assertEquals(expected.toString(), q.options[q.correctIndex])
                checked++
            }
        }
        assertNotEquals("no se generó ninguna pregunta de cálculo", 0, checked)
    }
}
