package com.wakeagenda.app.daily

import com.wakeagenda.app.alarm.BankLoader
import com.wakeagenda.app.alarm.QuestionCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DailyTest {

    private fun news(title: String, topic: NewsTopic) = DailyNews(title, "Resumen", topic, "Medio", "https://m.example/$title")

    @Test fun `lee el lote del servidor y descarta enlaces no http`() {
        val json = """
            {"version":1,"language":"es","date":"2026-11-26","news":[
              {"title":"A","summary":"S","topic":"sports","source":"El Mundo","url":"https://e.example/a"},
              {"title":"B","summary":"S","topic":"politics","source":"X","url":"javascript:alert(1)"}],
             "questions":[{"topic":"sports","line":"CURRENT\t¿Quién?\tAna\tLuis\tEva\tJuan\t2026-12-17\tAna\t2026-11"},
                          {"topic":"sports","line":"MATH\tno"}]}
        """.trimIndent()
        val batch = DailyParser.parse(json)!!
        assertEquals(LocalDate.of(2026, 11, 26), batch.date)
        assertEquals(1, batch.news.size)
        assertEquals(NewsTopic.SPORTS, batch.news[0].topic)
        assertEquals(1, batch.questionLines.size)
        assertNull(DailyParser.parse("no es json"))
    }

    @Test fun `las preguntas del lote entran en el banco como actualidad con caducidad`() {
        val bank = BankLoader.parse(sequenceOf("CURRENT\t¿Quién ganó?\tAna\tLuis\tEva\tJuan\t2026-12-17\tAna\t2026-11"))
        val item = bank.getValue(QuestionCategory.CURRENT).single()
        assertEquals(LocalDate.of(2026, 12, 17), item.expires)
        assertTrue(item.isValidOn(LocalDate.of(2026, 12, 17)))
        assertTrue(!item.isValidOn(LocalDate.of(2026, 12, 18)))
    }

    @Test fun `los temas que gustan suben, los silenciados no salen y hay variedad`() {
        val list = listOf(
            news("p1", NewsTopic.POLITICS), news("p2", NewsTopic.POLITICS), news("p3", NewsTopic.POLITICS), news("p4", NewsTopic.POLITICS),
            news("s1", NewsTopic.SPORTS), news("c1", NewsTopic.CULTURE),
        )
        val ranked = InterestRanking.rank(
            list,
            mapOf(NewsTopic.SPORTS to TopicChoice.LIKED, NewsTopic.CULTURE to TopicChoice.MUTED),
            emptyMap(),
            max = 6,
        )
        assertEquals("s1", ranked.first().title)
        assertTrue(ranked.none { it.topic == NewsTopic.CULTURE })
        assertEquals(3, ranked.count { it.topic == NewsTopic.POLITICS })
    }

    @Test fun `lo que abre a menudo sube aunque no lo haya marcado`() {
        val list = listOf(news("p1", NewsTopic.POLITICS), news("e1", NewsTopic.ECONOMY), news("t1", NewsTopic.SCIENCE_TECH))
        val ranked = InterestRanking.rank(list, emptyMap(), mapOf(NewsTopic.SCIENCE_TECH to 4f), max = 3)
        assertEquals("t1", ranked.first().title)
    }

    @Test fun `si lo ha silenciado todo se ensena igualmente algo`() {
        val list = listOf(news("p1", NewsTopic.POLITICS))
        assertEquals(1, InterestRanking.rank(list, mapOf(NewsTopic.POLITICS to TopicChoice.MUTED), emptyMap(), 5).size)
    }
}
