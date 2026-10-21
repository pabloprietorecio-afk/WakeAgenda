package com.wakeagenda.app.quiz

import com.wakeagenda.app.alarm.QuestionBank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionBankTest {

    @Test
    fun everyBankItemIsWellFormed() {
        QuestionBank.byCategory.forEach { (category, items) ->
            items.forEach { item ->
                val where = "$category: ${item.text}"
                assertTrue("enunciado vacío en $where", item.text.isNotBlank())
                assertEquals("deben ser 3 incorrectas en $where", 3, item.wrong.size)
                assertEquals("incorrectas repetidas en $where", 3, item.wrong.toSet().size)
                assertFalse("la correcta está entre las incorrectas en $where", item.correct in item.wrong)
                assertTrue("respuesta vacía en $where", item.correct.isNotBlank() && item.wrong.all { it.isNotBlank() })
            }
            assertEquals("enunciados repetidos en $category", items.size, items.map { it.text }.toSet().size)
        }
    }

    @Test
    fun bankIsBigEnough() {
        val total = QuestionBank.byCategory.values.sumOf { it.size }
        assertTrue("solo hay $total preguntas de banco", total >= 380)
        QuestionBank.byCategory.forEach { (c, items) -> assertTrue("$c tiene solo ${items.size}", items.size >= 30) }
    }
}
