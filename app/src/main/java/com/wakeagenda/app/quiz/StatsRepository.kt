package com.wakeagenda.app.quiz

import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.data.local.AnswerDao
import com.wakeagenda.app.data.local.AnswerRecordEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StatsRepository @Inject constructor(private val dao: AnswerDao) {

    suspend fun record(category: QuestionCategory, correct: Boolean, source: AnswerSource): Int {
        val points = Scoring.points(source, correct)
        dao.insert(
            AnswerRecordEntity(
                timestamp = System.currentTimeMillis(),
                category = category.name,
                correct = correct,
                source = source.name,
                points = points,
            ),
        )
        return points
    }

    fun observeSummary(): Flow<StatsSummary> = dao.observeAll().map { rows ->
        Stats.summarize(
            rows.mapNotNull { row ->
                val category = runCatching { QuestionCategory.valueOf(row.category) }.getOrNull() ?: return@mapNotNull null
                val source = runCatching { AnswerSource.valueOf(row.source) }.getOrDefault(AnswerSource.TRIVIA)
                AnswerRecord(row.timestamp, category, row.correct, source, row.points)
            },
        )
    }
}
