package com.wakeagenda.app.i18n

import com.wakeagenda.app.alarm.QuestionBank
import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.alarm.QuestionGenerator
import com.wakeagenda.app.morning.MorningText
import com.wakeagenda.app.morning.NewsService
import com.wakeagenda.app.ui.util.Quotes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class EnglishContentTest {

    @Before fun english() = LanguageManager.overrideForTests(AppLanguage.EN)

    @After fun reset() = LanguageManager.overrideForTests(null)

    @Test
    fun englishBankIsWellFormed() {
        val bank = QuestionBank.byCategory
        assertTrue(bank.values.sumOf { it.size } >= 250)
        bank.forEach { (category, items) ->
            assertTrue("$category tiene solo ${items.size}", items.size >= 25)
            items.forEach { item ->
                assertEquals("3 incorrectas en ${item.text}", 3, item.wrong.size)
                assertEquals("opciones distintas en ${item.text}", 4, (item.wrong + item.correct).toSet().size)
                assertTrue(item.text.isNotBlank())
            }
            assertEquals("enunciados repetidos en $category", items.size, items.map { it.text }.toSet().size)
        }
    }

    @Test
    fun generatedQuestionsAreInEnglish() {
        for (d in 0L until 40L) {
            QuestionGenerator.generate(LocalDate.of(2026, 1, 1).plusDays(d), 1).forEach { q ->
                assertFalse("texto en español: ${q.text}", q.text.contains('¿'))
                assertEquals(4, q.options.size)
            }
        }
    }

    @Test
    fun quotesPhrasesAndLabelsAreEnglish() {
        assertEquals(144, Quotes.all.size)
        assertFalse(Quotes.all.any { it.contains('¿') || it.contains("Hoy ") })
        assertTrue(MorningText.phraseCount >= 30)
        assertEquals("Good morning, Ana!", MorningText.greeting("Ana", 8))
        assertEquals("sunny", MorningText.weatherAdjective(0))
        assertNotNull(NewsService.feedsFor("FR"))
        assertEquals("Math", QuestionCategory.MATH.label)
    }
}
