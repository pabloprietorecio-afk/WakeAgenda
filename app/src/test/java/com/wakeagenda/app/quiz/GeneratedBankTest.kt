package com.wakeagenda.app.quiz

import com.wakeagenda.app.alarm.BankLoader
import com.wakeagenda.app.alarm.QuestionBank
import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.alarm.QuestionGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Valida el archivo de preguntas generado y que el generador funciona con el banco completo. */
class GeneratedBankTest {

    private val file = File("src/main/assets/questions_es.tsv")

    @Test
    fun generatedFileHasEnoughWellFormedQuestions() {
        assumeTrue("aún no hay banco generado", file.exists())
        val rawLines = file.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        val parsed = BankLoader.parse(rawLines.asSequence())
        val parsedCount = parsed.values.sumOf { it.size }
        assertEquals("líneas descartadas por mal formadas", rawLines.size, parsedCount)
        assertTrue("solo hay $parsedCount preguntas generadas", parsedCount >= 3650)
        val texts = parsed.values.flatten().map { it.text }
        assertEquals("enunciados repetidos en el archivo", texts.size, texts.toSet().size)
        parsed.values.flatten().forEach {
            assertTrue("la correcta está entre las incorrectas: ${it.text}", it.correct !in it.wrong)
            assertTrue("pregunta demasiado larga: ${it.text}", it.text.length <= 160)
        }
    }

    @Test
    fun generatorWorksWithTheFullBank() {
        assumeTrue("aún no hay banco generado", file.exists())
        QuestionBank.install(BankLoader.parse(file.readLines().asSequence()))
        val start = LocalDate.of(2026, 10, 22)
        val seenThreeDays = HashSet<String>()
        for (d in 0L until 1300L) {
            val qs = QuestionGenerator.generate(start.plusDays(d), 1)
            assertEquals(3, qs.size)
            qs.forEach { q ->
                assertEquals("opciones distintas: ${q.text}", 4, q.options.toSet().size)
                assertTrue(q.correctIndex in q.options.indices)
            }
            if (d < 14) qs.forEach { assertTrue("repetida en 14 días: ${it.text}", seenThreeDays.add(it.text)) }
        }
        QuestionCategory.entries.forEach { c ->
            assertTrue("$c sin preguntas", QuestionBank.byCategory[c].orEmpty().isNotEmpty() || c == QuestionCategory.MATH)
        }
        val bankTotal = QuestionBank.byCategory.values.sumOf { it.size }
        assertTrue("banco total $bankTotal", bankTotal >= 3650)
    }
}
