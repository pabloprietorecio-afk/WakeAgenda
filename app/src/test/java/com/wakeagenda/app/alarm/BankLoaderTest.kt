package com.wakeagenda.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BankLoaderTest {

    private fun line(vararg parts: String) = parts.joinToString("\t")

    @Test
    fun sixColumnsHaveNoExpiry() {
        val parsed = BankLoader.parse(sequenceOf(line("POLITICS", "¿Pregunta?", "A", "B", "C", "D")))
        val item = parsed.getValue(QuestionCategory.POLITICS).single()
        assertNull(item.expires)
        assertTrue(item.isValidOn(LocalDate.of(2099, 1, 1)))
    }

    @Test
    fun seventhColumnIsTheLastValidDay() {
        val parsed = BankLoader.parse(sequenceOf(line("CURRENT", "¿Pregunta?", "A", "B", "C", "D", "2026-11-04")))
        val item = parsed.getValue(QuestionCategory.CURRENT).single()
        assertEquals(LocalDate.of(2026, 11, 4), item.expires)
        assertTrue(item.isValidOn(LocalDate.of(2026, 11, 4)))
        assertFalse(item.isValidOn(LocalDate.of(2026, 11, 5)))
    }

    @Test
    fun malformedLinesAreSkipped() {
        val parsed = BankLoader.parse(
            sequenceOf(
                "# comentario",
                "",
                line("CURRENT", "Mala fecha", "A", "B", "C", "D", "mañana"),
                line("CURRENT", "Demasiadas columnas", "A", "B", "C", "D", "2026-11-04", "x"),
                line("CURRENT", "Opciones repetidas", "A", "a", "C", "D"),
                line("NOEXISTE", "Categoría desconocida", "A", "B", "C", "D"),
                line("CURRENT", "Buena", "A", "B", "C", "D"),
            ),
        )
        assertEquals(listOf("Buena"), parsed.getValue(QuestionCategory.CURRENT).map { it.text })
    }

    @Test
    fun mergeKeepsEveryBank() {
        val a = BankLoader.parse(sequenceOf(line("POLITICS", "Uno", "A", "B", "C", "D")))
        val b = BankLoader.parse(sequenceOf(line("POLITICS", "Dos", "A", "B", "C", "D"), line("CURRENT", "Tres", "A", "B", "C", "D")))
        val merged = BankLoader.merge(listOf(a, b))
        assertEquals(listOf("Uno", "Dos"), merged.getValue(QuestionCategory.POLITICS).map { it.text })
        assertEquals(1, merged.getValue(QuestionCategory.CURRENT).size)
    }
}
