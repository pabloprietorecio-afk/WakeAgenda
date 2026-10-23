package com.wakeagenda.app.quiz

import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.alarm.QuestionGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QuizCoreTest {

    private fun rec(t: Long, c: QuestionCategory, ok: Boolean, src: AnswerSource = AnswerSource.TRIVIA) =
        AnswerRecord(t, c, ok, src, Scoring.points(src, ok))

    @Test
    fun alarmWrongAnswerCostsNothingButTriviaWrongSubtracts() {
        assertEquals(10, Scoring.points(AnswerSource.ALARM, true))
        assertEquals(0, Scoring.points(AnswerSource.ALARM, false))
        assertEquals(10, Scoring.points(AnswerSource.TRIVIA, true))
        assertEquals(-5, Scoring.points(AnswerSource.TRIVIA, false))
    }

    @Test
    fun levelsGrowQuadratically() {
        assertEquals(1, Scoring.levelFor(0).number)
        assertEquals(1, Scoring.levelFor(99).number)
        assertEquals(2, Scoring.levelFor(100).number)
        assertEquals(3, Scoring.levelFor(300).number)
        val l = Scoring.levelFor(150)
        assertEquals(100, l.xpForThis)
        assertEquals(300, l.xpForNext)
    }

    @Test
    fun categoryScoreGoesUpAndDownButNeverBelowZero() {
        val c = QuestionCategory.SCIENCE
        val s = Stats.summarize(
            listOf(rec(1, c, true), rec(2, c, true), rec(3, c, false), rec(4, c, false), rec(5, c, false), rec(6, c, false)),
        )
        val stat = s.byCategory.first { it.category == c }
        assertEquals(6, stat.answered)
        assertEquals(2, stat.correct)
        assertEquals(0, stat.score) // 10 + 10 - 5*4 = 0, y no baja de cero
        val s2 = Stats.summarize(listOf(rec(1, c, false), rec(2, c, true)))
        assertEquals(10, s2.byCategory.first { it.category == c }.score) // el primer fallo no deja -5
    }

    @Test
    fun xpOnlyCountsPositivePoints() {
        val s = Stats.summarize(
            listOf(
                rec(1, QuestionCategory.HISTORY, true),
                rec(2, QuestionCategory.HISTORY, false),
                rec(3, QuestionCategory.MATH, true, AnswerSource.ALARM),
            ),
        )
        assertEquals(20, s.xp)
        assertEquals(3, s.answered)
        assertEquals(2, s.correct)
    }

    @Test
    fun seenQuestionsExpireAfterAWeek() {
        val now = 10_000_000_000L
        val entries = listOf(
            SeenQuestions.encode("reciente", now - 1_000),
            SeenQuestions.encode("de hace 6 días", now - 6L * 24 * 3600 * 1000),
            SeenQuestions.encode("antigua", now - 8L * 24 * 3600 * 1000),
            "basura sin marca",
        )
        assertEquals(setOf("reciente", "de hace 6 días"), SeenQuestions.recent(entries, now))
        assertEquals(2, SeenQuestions.prune(entries, now).size)
    }

    @Test
    fun enunciatesWithBarsSurviveEncoding() {
        val e = SeenQuestions.encode("a | b", 5)
        assertEquals(setOf("a | b"), SeenQuestions.recent(listOf(e), 6))
    }

    @Test
    fun triviaPickAvoidsExcludedTextsWhileFreshOnesRemain() {
        val rnd = Random(7)
        val first = QuestionGenerator.random(QuestionCategory.GEOGRAPHY, rnd)
        val excluded = mutableSetOf(first.text)
        repeat(30) {
            val q = QuestionGenerator.random(QuestionCategory.GEOGRAPHY, rnd, excluded)
            assertFalse("repetida: ${q.text}", q.text in excluded)
            excluded += q.text
        }
    }

    @Test
    fun everyCategoryProducesWellFormedRandomQuestions() {
        com.wakeagenda.app.alarm.TestBanks.installAll()
        val rnd = Random(3)
        QuestionCategory.entries.forEach { cat ->
            repeat(60) {
                val q = QuestionGenerator.random(cat, rnd)
                assertEquals("opciones distintas: ${q.text} ${q.options}", 4, q.options.toSet().size)
                assertTrue(q.correctIndex in q.options.indices)
            }
        }
    }
}
