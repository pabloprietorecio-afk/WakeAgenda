package com.wakeagenda.app.quiz

import com.wakeagenda.app.alarm.QuestionCategory

enum class AnswerSource { ALARM, TRIVIA }

/** Una respuesta registrada. [points] es con signo: en el Trivial un fallo resta. */
data class AnswerRecord(
    val timestamp: Long,
    val category: QuestionCategory,
    val correct: Boolean,
    val source: AnswerSource,
    val points: Int,
)

data class Level(val number: Int, val title: String, val xpForThis: Int, val xpForNext: Int)

/** Reglas de puntos y niveles. Puras para poder comprobarlas con tests. */
object Scoring {
    const val ALARM_CORRECT = 10
    const val TRIVIA_CORRECT = 10
    const val TRIVIA_WRONG = -5
    const val TRIVIA_ROUND_SIZE = 10

    /** Puntos de una respuesta. En la alarma un fallo no resta (lo importante es despertar). */
    fun points(source: AnswerSource, correct: Boolean): Int = when (source) {
        AnswerSource.ALARM -> if (correct) ALARM_CORRECT else 0
        AnswerSource.TRIVIA -> if (correct) TRIVIA_CORRECT else TRIVIA_WRONG
    }

    private val titles: List<String>
        get() = when (com.wakeagenda.app.i18n.LanguageManager.currentOrDefault()) {
            com.wakeagenda.app.i18n.AppLanguage.ES -> listOf(
                "Dormilón", "Madrugador", "Despierto", "Espabilado", "Curioso",
                "Listo", "Sabio", "Erudito", "Maestro", "Leyenda",
            )
            com.wakeagenda.app.i18n.AppLanguage.EN -> listOf(
                "Sleepyhead", "Early Bird", "Awake", "Sharp", "Curious",
                "Clever", "Wise", "Scholar", "Master", "Legend",
            )
            com.wakeagenda.app.i18n.AppLanguage.FR -> listOf(
                "Marmotte", "Lève-tôt", "Réveillé", "Vif", "Curieux",
                "Malin", "Sage", "Érudit", "Maître", "Légende",
            )
            com.wakeagenda.app.i18n.AppLanguage.DE -> listOf(
                "Langschläfer", "Frühaufsteher", "Wach", "Aufgeweckt", "Neugierig",
                "Clever", "Weise", "Gelehrter", "Meister", "Legende",
            )
            com.wakeagenda.app.i18n.AppLanguage.IT -> listOf(
                "Dormiglione", "Mattiniero", "Sveglio", "Vispo", "Curioso",
                "Furbo", "Saggio", "Erudito", "Maestro", "Leggenda",
            )
            com.wakeagenda.app.i18n.AppLanguage.JA -> listOf(
                "ねぼすけ", "早起き", "お目覚め", "冴えてる", "好奇心旺盛",
                "賢い", "物知り", "博識", "達人", "伝説",
            )
        }

    /** XP necesaria para llegar al nivel [n]: 50·n·(n−1) → nivel 2 = 100, nivel 3 = 300, nivel 4 = 600... */
    fun xpForLevel(n: Int): Int = 50 * n * (n - 1)

    fun levelFor(xp: Int): Level {
        var n = 1
        while (xpForLevel(n + 1) <= xp) n++
        return Level(n, titles[minOf(n, titles.size) - 1], xpForLevel(n), xpForLevel(n + 1))
    }
}

data class CategoryStat(
    val category: QuestionCategory,
    val answered: Int,
    val correct: Int,
    /** Puntos de la categoría: suben con los aciertos, bajan con los fallos del Trivial y nunca son negativos. */
    val score: Int,
) {
    val accuracy: Float get() = if (answered == 0) 0f else correct.toFloat() / answered
}

data class StatsSummary(
    val xp: Int,
    val level: Level,
    val answered: Int,
    val correct: Int,
    val byCategory: List<CategoryStat>,
) {
    val accuracy: Float get() = if (answered == 0) 0f else correct.toFloat() / answered
}

object Stats {
    fun summarize(records: List<AnswerRecord>): StatsSummary {
        val ordered = records.sortedBy { it.timestamp }
        // La XP solo sube (suma los puntos positivos); los fallos del Trivial no te hacen perder nivel.
        val xp = ordered.sumOf { maxOf(0, it.points) }
        val byCategory = QuestionCategory.entries.map { category ->
            val own = ordered.filter { it.category == category }
            var score = 0
            own.forEach { score = maxOf(0, score + it.points) }
            CategoryStat(category, own.size, own.count { it.correct }, score)
        }
        return StatsSummary(xp, Scoring.levelFor(xp), ordered.size, ordered.count { it.correct }, byCategory)
    }
}
