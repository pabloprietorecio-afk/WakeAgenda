package com.wakeagenda.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wakeagenda.app.alarm.Question
import com.wakeagenda.app.alarm.QuestionBank
import com.wakeagenda.app.alarm.QuestionCategory
import com.wakeagenda.app.alarm.QuestionGenerator
import com.wakeagenda.app.alarm.QuestionPicker
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.tutor.TutorResult
import com.wakeagenda.app.tutor.TutorService
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

/** La pregunta del día del widget, con lo que haya respondido el usuario. */
data class DailyQuestion(
    val day: Long,
    val language: String,
    val category: QuestionCategory,
    /** Enunciado tal cual (identifica la pregunta en el historial y para el tutor). */
    val text: String,
    /** Enunciado como se pinta (con el mes de los datos caducables: «… (octubre 2026)»). */
    val display: String,
    val options: List<String>,
    val correctIndex: Int,
    val topic: String?,
    val asOf: YearMonth?,
    /** Opción elegida; -1 si aún no ha respondido. */
    val picked: Int,
    /** Lo que cuenta el tutor tras responder (de Wikipedia); null si aún no hay o no se encontró. */
    val tutor: String?,
) {
    val answered: Boolean get() = picked >= 0
    val right: Boolean get() = picked == correctIndex

    fun toQuestion(): Question = Question(category, text, options, correctIndex, topic, asOf)
}

/**
 * Una pregunta al día para el widget: del mismo banco que la alarma y el Trivial (con sus pesos: política, geopolítica
 * y actualidad salen más), sin las de cálculo ni lógica, que no tienen tutor. Se queda con tres opciones (la buena y dos
 * falsas) para que quepan en el widget, y prefiere enunciados y respuestas cortos. Cambia cada día y al cambiar de idioma.
 */
object QuestionOfTheDay {
    private const val PREFS = "wakeagenda_widget_question"
    private const val SEP = "\u001F"

    /** Enunciados y respuestas que caben bien en el widget de 4 × 2. */
    internal const val MAX_TEXT = 95
    internal const val MAX_OPTION = 22

    @Synchronized
    fun current(context: Context, today: LocalDate = LocalDate.now()): DailyQuestion {
        val language = LanguageManager.current(context).tag
        read(context)?.takeIf { it.day == today.toEpochDay() && it.language == language }?.let { return it }
        val history = context.widgetDeps().questionHistory()
        val question = pick(history.recentTexts(), today, Random(System.nanoTime()))
        val daily = DailyQuestion(
            day = today.toEpochDay(),
            language = language,
            category = question.category,
            text = question.text,
            display = question.displayText,
            options = question.options,
            correctIndex = question.correctIndex,
            topic = question.topic,
            asOf = question.asOf,
            picked = -1,
            tutor = null,
        )
        // Vista hoy en el widget: ni la alarma ni el Trivial la repiten en unos días.
        history.markSeen(question.text)
        write(context, daily)
        return daily
    }

    /** Guarda la respuesta [index] de la pregunta de hoy (solo la primera vez). null si no hay pregunta de hoy. */
    @Synchronized
    fun answer(context: Context, index: Int, today: LocalDate = LocalDate.now()): DailyQuestion? {
        val q = read(context)?.takeIf { it.day == today.toEpochDay() } ?: return null
        if (q.answered || index !in q.options.indices) return q
        return q.copy(picked = index).also { write(context, it) }
    }

    @Synchronized
    private fun saveTutor(context: Context, day: Long, text: String) {
        val q = read(context)?.takeIf { it.day == day } ?: return
        write(context, q.copy(tutor = text))
    }

    /** Busca qué cuenta el tutor de la pregunta de hoy (ya respondida) y lo guarda. true si encontró algo. */
    suspend fun fetchTutor(context: Context): Boolean {
        val q = read(context)?.takeIf { it.answered && it.tutor == null && it.day == LocalDate.now().toEpochDay() } ?: return false
        val result = runCatching { TutorService.explain(q.toQuestion(), answered = true) }.getOrNull()
        val info = (result as? TutorResult.Found)?.info ?: return false
        val text = TutorService.shorten(info.extract.trim(), 170).ifBlank { return false }
        saveTutor(context, q.day, text)
        return true
    }

    /**
     * Elige la pregunta: categoría con los pesos de la alarma (sin cálculo ni lógica), evitando las vistas hace poco.
     * Se prueban unas cuantas hasta dar con una que quepa; si ninguna, la última.
     */
    internal fun pick(recent: Set<String>, today: LocalDate, rnd: Random): Question {
        val available = QuestionPicker.availableCategories(QuestionBank.byCategory, today)
            .filter { it != QuestionCategory.MATH && it != QuestionCategory.LOGIC }
            .ifEmpty { listOf(QuestionCategory.GENERAL) }
        var last: Question? = null
        repeat(15) {
            val category = QuestionPicker.pickCategories(available, 1, rnd).firstOrNull() ?: QuestionCategory.GENERAL
            val q = threeOptions(QuestionGenerator.random(category, rnd, recent, today), rnd)
            if (fits(q)) return q
            last = q
        }
        return last ?: threeOptions(QuestionGenerator.random(QuestionCategory.GENERAL, rnd, recent, today), rnd)
    }

    /** La buena y dos falsas, en orden al azar. */
    internal fun threeOptions(q: Question, rnd: Random): Question {
        if (q.options.size <= 3) return q
        val correct = q.options[q.correctIndex]
        val wrong = q.options.filterIndexed { i, _ -> i != q.correctIndex }.shuffled(rnd).take(2)
        val options = (wrong + correct).shuffled(rnd)
        return q.copy(options = options, correctIndex = options.indexOf(correct))
    }

    internal fun fits(q: Question): Boolean =
        q.displayText.length <= MAX_TEXT && q.options.all { it.length <= MAX_OPTION }

    // --- Guardado ---

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun read(context: Context): DailyQuestion? = runCatching {
        val p = prefs(context)
        if (!p.contains("day")) return null
        val options = p.getString("options", "").orEmpty().split(SEP)
        DailyQuestion(
            day = p.getLong("day", 0L),
            language = p.getString("language", "").orEmpty(),
            category = QuestionCategory.valueOf(p.getString("category", QuestionCategory.GENERAL.name)!!),
            text = p.getString("text", "").orEmpty(),
            display = p.getString("display", "").orEmpty(),
            options = options,
            correctIndex = p.getInt("correct", 0).coerceIn(0, (options.size - 1).coerceAtLeast(0)),
            topic = p.getString("topic", null),
            asOf = p.getString("as_of", null)?.let { runCatching { YearMonth.parse(it) }.getOrNull() },
            picked = p.getInt("picked", -1),
            tutor = p.getString("tutor", null),
        ).takeIf { it.text.isNotBlank() && it.options.size >= 2 }
    }.getOrNull()

    private fun write(context: Context, q: DailyQuestion) {
        prefs(context).edit()
            .putLong("day", q.day)
            .putString("language", q.language)
            .putString("category", q.category.name)
            .putString("text", q.text)
            .putString("display", q.display)
            .putString("options", q.options.joinToString(SEP))
            .putInt("correct", q.correctIndex)
            .putString("topic", q.topic)
            .putString("as_of", q.asOf?.toString())
            .putInt("picked", q.picked)
            .putString("tutor", q.tutor)
            .apply()
    }
}

/** Toque en una respuesta del widget «Pregunta del día». */
class AnswerQuestionAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val index = parameters[KEY_INDEX] ?: return
        val q = QuestionOfTheDay.answer(context, index) ?: return
        WakeWidgets.updateAllNow(context)
        // El tutor se busca aparte, con red: puede tardar más de lo que dura este toque.
        if (q.answered && q.tutor == null) TutorWorker.enqueue(context)
    }

    companion object {
        val KEY_INDEX = ActionParameters.Key<Int>("answer_index")
    }
}

/** Busca en Wikipedia lo que cuenta el tutor de la pregunta del día y repinta el widget. */
class TutorWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (runCatching { QuestionOfTheDay.fetchTutor(applicationContext) }.getOrDefault(false)) {
            runCatching { WakeWidgets.updateAllNow(applicationContext) }
        }
        return Result.success()
    }

    companion object {
        fun enqueue(context: Context) {
            runCatching {
                val request = OneTimeWorkRequestBuilder<TutorWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork("widget_tutor", ExistingWorkPolicy.REPLACE, request)
            }
        }
    }
}
