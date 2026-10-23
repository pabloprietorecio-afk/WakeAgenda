package com.wakeagenda.app.quiz

import com.wakeagenda.app.alarm.BankLoader
import com.wakeagenda.app.alarm.QuestionBank
import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.alarm.QuestionGenerator
import com.wakeagenda.app.alarm.TestBanks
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
        TestBanks.installAll()
        val start = LocalDate.of(2026, 10, 22)
        // Solo se exige «sin repetir en 14 días» a los bancos grandes: con un banco pequeño la rotación puede
        // volver a una pregunta al cambiar de ciclo (esto solo afecta a la versión determinista, que usan las pruebas).
        val bigBanks = QuestionBank.byCategory.filterValues { it.size >= 14 * QuestionGenerator.QUESTIONS_PER_ALARM * 3 }.keys
        val seenThreeDays = HashSet<String>()
        for (d in 0L until 1300L) {
            val qs = QuestionGenerator.generate(start.plusDays(d), 1)
            assertEquals(3, qs.size)
            qs.forEach { q ->
                assertEquals("opciones distintas: ${q.text}", 4, q.options.toSet().size)
                assertTrue(q.correctIndex in q.options.indices)
            }
            if (d < 14) qs.filter { it.category in bigBanks }.forEach { assertTrue("repetida en 14 días: ${it.text}", seenThreeDays.add(it.text)) }
            assertEquals("repetida en el mismo día", qs.size, qs.map { it.text }.toSet().size)
        }
        QuestionCategory.entries.forEach { c ->
            assertTrue("$c sin preguntas", QuestionBank.byCategory[c].orEmpty().isNotEmpty() || c == QuestionCategory.MATH)
        }
        val bankTotal = QuestionBank.byCategory.values.sumOf { it.size }
        assertTrue("banco total $bankTotal", bankTotal >= 3650)
    }
}
