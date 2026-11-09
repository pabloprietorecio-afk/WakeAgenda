package com.wakeagenda.app.alarm

import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.random.Random

enum class QuestionCategory(private val es: String, private val en: String, private val fr: String, private val de: String, private val ita: String, private val ja: String) {
    GENERAL("Cultura general", "General knowledge", "Culture générale", "Allgemeinwissen", "Cultura generale", "一般教養"),
    GEOGRAPHY("Geografía", "Geography", "Géographie", "Geografie", "Geografia", "地理"),
    HISTORY("Historia", "History", "Histoire", "Geschichte", "Storia", "歴史"),
    POLITICS("Política", "Politics", "Politique", "Politik", "Politica", "政治"),
    GEOPOLITICS("Geopolítica", "Geopolitics", "Géopolitique", "Geopolitik", "Geopolitica", "地政学"),
    CURRENT("Actualidad", "Current affairs", "Actualité", "Aktuelles", "Attualità", "時事"),
    SCIENCE("Ciencia", "Science", "Sciences", "Wissenschaft", "Scienza", "科学"),
    ARTS("Arte y literatura", "Art and literature", "Art et littérature", "Kunst und Literatur", "Arte e letteratura", "芸術と文学"),
    LANGUAGE("Lengua", "Language", "Langue", "Sprache", "Lingua", "言葉"),
    SPORTS("Deportes", "Sports", "Sport", "Sport", "Sport", "スポーツ"),
    TRIVIA("Curiosidades", "Fun facts", "Anecdotes", "Wissenswertes", "Curiosità", "雑学"),
    MATH("Cálculo", "Math", "Calcul", "Rechnen", "Calcolo", "計算"),
    LOGIC("Lógica", "Logic", "Logique", "Logik", "Logica", "論理"),
    ;

    val label: String get() = tr(es, en, fr, de, ita, ja)
}

/**
 * [topic] es el título del artículo de Wikipedia (es) de quien/qué trata la pregunta, si se conoce: el tutor lo usa
 * para explicarlo. [asOf] marca los datos que pueden cambiar con el tiempo («presidente de EE. UU., octubre 2026»).
 * Los identificadores de historial y exclusión usan [text]; lo que se pinta en pantalla es [displayText].
 */
data class Question(
    val category: QuestionCategory,
    val text: String,
    val options: List<String>,
    val correctIndex: Int,
    val topic: String? = null,
    val asOf: YearMonth? = null,
) {
    /** Enunciado tal como se muestra: los datos caducables llevan al final el mes en que se comprobaron. */
    val displayText: String get() = if (asOf == null) text else "$text (${asOfLabel(asOf)})"

    companion object {
        fun asOfLabel(month: YearMonth): String =
            month.format(DateTimeFormatter.ofPattern("LLLL yyyy", appLocale()))
    }
}

/**
 * Genera 3 preguntas distintas cada día. Es determinista por (fecha, alarma): al volver a sonar
 * tras una suspensión se muestran las mismas preguntas, y cada día cambian.
 *
 * Las preguntas de banco (ver QuestionBank) se recorren con una permutación por ciclo, de modo que
 * no se repiten hasta agotar el banco; las de cálculo y lógica se generan al vuelo.
 *
 * (En la app el reto real es [generateRandom], que usa [QuestionPicker]: categorías con pesos y variedad de
 * tipos de pregunta. Esta versión determinista se mantiene para las pruebas.)
 */
object QuestionGenerator {

    const val QUESTIONS_PER_ALARM = 3

    fun generate(date: LocalDate, alarmId: Long): List<Question> {
        val day = date.toEpochDay()
        val seed = day * 1009L + alarmId
        // Camino determinista (solo pruebas): usa solo preguntas sin caducidad, para que la rotación no dependa de la fecha.
        val banks = QuestionBank.byCategory.mapValues { (_, items) -> items.filter { it.expires == null } }
        val available = QuestionPicker.availableCategories(banks, date)
        val categories = available.shuffled(Random(seed)).take(QUESTIONS_PER_ALARM)
        return categories.mapIndexed { slot, category ->
            val rnd = Random(seed * 31 + slot)
            when (category) {
                QuestionCategory.MATH -> mathQuestion(rnd)
                QuestionCategory.LOGIC -> logicQuestion(day, slot, rnd)
                else -> fromBank(category, banks.getValue(category), day, slot, rnd)
            }
        }
    }

    /**
     * Tres preguntas al azar de tres categorías distintas (sorteadas con pesos: política, geopolítica y actualidad
     * salen más), evitando las vistas hace poco ([exclude]), repeticiones entre ellas y dos del mismo tipo
     * de pregunta. Cada vez que suena la alarma sale un reto nuevo.
     */
    fun generateRandom(
        rnd: Random = Random.Default,
        exclude: Set<String> = emptySet(),
        today: LocalDate = LocalDate.now(),
    ): List<Question> {
        val used = exclude.toMutableSet()
        val families = HashSet<String>()
        val available = QuestionPicker.availableCategories(QuestionBank.byCategory, today)
        return QuestionPicker.pickCategories(available, QUESTIONS_PER_ALARM, rnd).map { category ->
            random(category, rnd, used, today, families).also {
                used += it.text
                families += QuestionPicker.family(it.text)
            }
        }
    }

    /**
     * Una pregunta al azar de [category] para el Trivial. Evita los enunciados de [exclude] (vistos hace
     * poco) siempre que queden otros; las de cálculo y lógica son generadas, así que casi nunca coinciden.
     */
    fun random(
        category: QuestionCategory,
        rnd: Random,
        exclude: Set<String> = emptySet(),
        today: LocalDate = LocalDate.now(),
        avoidFamilies: Set<String> = emptySet(),
    ): Question {
        // Una categoría sin preguntas vigentes (p. ej. actualidad caducada, o un archivo que no cargó) cae a cultura general.
        if (category != QuestionCategory.MATH && category != QuestionCategory.LOGIC &&
            QuestionBank.byCategory[category].orEmpty().none { it.isValidOn(today) }
        ) return random(QuestionCategory.GENERAL, rnd, exclude, today, avoidFamilies)
        var last: Question? = null
        repeat(8) {
            val q = when (category) {
                QuestionCategory.MATH -> mathQuestion(rnd)
                QuestionCategory.LOGIC -> when (rnd.nextInt(6)) {
                    0 -> sequenceQuestion(rnd)
                    1 -> letterSequenceQuestion(rnd)
                    2 -> dayShiftQuestion(rnd)
                    3 -> clockQuestion(rnd)
                    else -> bankPick(category, QuestionBank.allLogic, exclude, avoidFamilies, today, rnd)
                }
                else -> bankPick(category, QuestionBank.byCategory.getValue(category), exclude, avoidFamilies, today, rnd)
            }
            if (q.text !in exclude) return q
            last = q
        }
        return last!!
    }

    private fun bankPick(
        category: QuestionCategory,
        bank: List<BankItem>,
        exclude: Set<String>,
        avoidFamilies: Set<String>,
        today: LocalDate,
        rnd: Random,
    ): Question {
        val item = QuestionPicker.pickItem(bank, exclude, avoidFamilies, today, rnd)
        return buildQuestion(category, item.text, item.correct, item.wrong, rnd, item.topic, item.asOf)
    }

    // --- Matemáticas ---------------------------------------------------------------------

    /** Enunciado y resultado de una operación aleatoria (formatos que el test sabe evaluar). */
    internal fun mathItem(rnd: Random): Pair<String, Int> = when (rnd.nextInt(8)) {
        0 -> { val a = rnd.nextInt(6, 61); val b = rnd.nextInt(6, 41); "$a + $b =" to a + b }
        1 -> { val a = rnd.nextInt(20, 100); val b = rnd.nextInt(5, a); "$a − $b =" to a - b }
        2 -> { val a = rnd.nextInt(3, 13); val b = rnd.nextInt(3, 13); "$a × $b =" to a * b }
        3 -> { val b = rnd.nextInt(2, 13); val r = rnd.nextInt(2, 13); "${b * r} ÷ $b =" to r }
        4 -> {
            val percent = listOf(10, 20, 25, 50).random(rnd)
            val base = when (percent) {
                25 -> rnd.nextInt(1, 21) * 4
                20 -> rnd.nextInt(1, 21) * 5
                else -> rnd.nextInt(1, 21) * 10
            }
            tr(
                "$percent% de $base =",
                "$percent% of $base =",
                "$percent\u00A0% de $base =",
                "$percent\u00A0% von $base =",
                "$percent% di $base =",
                "${base} の ${percent}% =",
            ) to base * percent / 100
        }
        5 -> { val n = rnd.nextInt(2, 16); "${n}² =" to n * n }
        6 -> { val a = rnd.nextInt(2, 20); val b = rnd.nextInt(2, 10); val c = rnd.nextInt(2, 10); "$a + $b × $c =" to a + b * c }
        else -> { val a = rnd.nextInt(2, 10); val b = rnd.nextInt(2, 10); val c = rnd.nextInt(1, a * b); "$a × $b − $c =" to a * b - c }
    }

    private fun mathQuestion(rnd: Random): Question {
        val (text, answer) = mathItem(rnd)
        val distractors = listOf(-10, -3, -2, -1, 1, 2, 3, 10)
            .shuffled(rnd)
            .map { answer + it }
            .filter { it >= 0 && it != answer }
            .distinct()
            .take(3)
        return buildQuestion(QuestionCategory.MATH, text, answer.toString(), distractors.map { it.toString() }, rnd)
    }

    // --- Lógica procedural: secuencias, letras, días y horas ----------------------------------

    private val weekDays: List<String>
        get() = tr(
            "lunes|martes|miércoles|jueves|viernes|sábado|domingo",
            "Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday",
            "lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche",
            "Montag|Dienstag|Mittwoch|Donnerstag|Freitag|Samstag|Sonntag",
            "lunedì|martedì|mercoledì|giovedì|venerdì|sabato|domenica",
            "月曜日|火曜日|水曜日|木曜日|金曜日|土曜日|日曜日",
        ).split('|')

    private fun logicQuestion(day: Long, slot: Int, rnd: Random): Question = when (rnd.nextInt(6)) {
        0 -> sequenceQuestion(rnd)
        1 -> letterSequenceQuestion(rnd)
        2 -> dayShiftQuestion(rnd)
        3 -> clockQuestion(rnd)
        else -> fromBank(QuestionCategory.LOGIC, QuestionBank.allLogic, day, slot, rnd)
    }

    private fun letterSequenceQuestion(rnd: Random): Question {
        val alphabet = tr(
            "ABCDEFGHIJKLMNÑOPQRSTUVWXYZ",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZ",
        )
        val step = rnd.nextInt(1, 4)
        val start = rnd.nextInt(0, alphabet.length - step * 5)
        val letters = List(5) { alphabet[start + step * it].toString() }
        val answer = letters[4]
        val index = start + step * 4
        val distractors = listOf(index - 1, index + 1, index + 2, index - 2)
            .filter { it in alphabet.indices }
            .map { alphabet[it].toString() }
            .filter { it != answer }
            .distinct()
            .shuffled(rnd)
            .take(3)
        return buildQuestion(
            QuestionCategory.LOGIC,
            tr(
                "¿Qué letra sigue?",
                "Which letter comes next?",
                "Quelle lettre vient ensuite\u00A0?",
                "Welcher Buchstabe kommt als Nächstes?",
                "Quale lettera viene dopo?",
                "次に来る文字はどれ？",
            ) + "\n${letters.take(4).joinToString(", ")}, …",
            answer, distractors, rnd,
        )
    }

    private fun dayShiftQuestion(rnd: Random): Question {
        val today = rnd.nextInt(7)
        val n = rnd.nextInt(2, 13).let { if (it == 7) 9 else it }
        val future = rnd.nextBoolean()
        val answerIndex = Math.floorMod(if (future) today + n else today - n, 7)
        val text = if (future) tr(
            "Si hoy es ${weekDays[today]}, ¿qué día será dentro de $n días?",
            "If today is ${weekDays[today]}, what day will it be in $n days?",
            "Si aujourd’hui c’est ${weekDays[today]}, quel jour sera-t-on dans $n jours\u00A0?",
            "Wenn heute ${weekDays[today]} ist, welcher Tag ist in $n Tagen?",
            "Se oggi è ${weekDays[today]}, che giorno sarà tra $n giorni?",
            "今日が${weekDays[today]}なら、${n} 日後は何曜日？",
        )
        else tr(
            "Si hoy es ${weekDays[today]}, ¿qué día fue hace $n días?",
            "If today is ${weekDays[today]}, what day was it $n days ago?",
            "Si aujourd’hui c’est ${weekDays[today]}, quel jour était-ce il y a $n jours\u00A0?",
            "Wenn heute ${weekDays[today]} ist, welcher Tag war vor $n Tagen?",
            "Se oggi è ${weekDays[today]}, che giorno era $n giorni fa?",
            "今日が${weekDays[today]}なら、${n} 日前は何曜日だった？",
        )
        val others = weekDays.indices.filter { it != answerIndex }.shuffled(rnd).take(3).map { weekDays[it].replaceFirstChar(Char::titlecase) }
        return buildQuestion(QuestionCategory.LOGIC, text, weekDays[answerIndex].replaceFirstChar(Char::titlecase), others, rnd)
    }

    private fun clockQuestion(rnd: Random): Question {
        val startMinutes = rnd.nextInt(6, 21) * 60 + rnd.nextInt(0, 12) * 5
        val delta = listOf(15, 20, 25, 30, 35, 40, 45, 50, 75, 90, 105, 120).random(rnd)
        fun fmt(total: Int) = "%02d:%02d".format((total / 60) % 24, total % 60)
        val answer = fmt(startMinutes + delta)
        val distractors = listOf(-10, 10, 15, -15, 60, -60, 5, -5)
            .shuffled(rnd)
            .map { fmt(startMinutes + delta + it) }
            .filter { it != answer }
            .distinct()
            .take(3)
        return buildQuestion(
            QuestionCategory.LOGIC,
            tr(
                "Son las ${fmt(startMinutes)}. ¿Qué hora será dentro de $delta minutos?",
                "It is ${fmt(startMinutes)}. What time will it be in $delta minutes?",
                "Il est ${fmt(startMinutes)}. Quelle heure sera-t-il dans $delta minutes\u00A0?",
                "Es ist ${fmt(startMinutes)}. Wie spät ist es in $delta Minuten?",
                "Sono le ${fmt(startMinutes)}. Che ore saranno tra $delta minuti?",
                "今は ${fmt(startMinutes)} です。${delta} 分後は何時？",
            ),
            answer, distractors, rnd,
        )
    }

    // --- Secuencias numéricas ------------------------------------------------------------

    private fun sequenceQuestion(rnd: Random): Question {
        val terms: List<Int>
        if (rnd.nextBoolean()) {
            val start = rnd.nextInt(1, 21)
            val step = rnd.nextInt(2, 8)
            terms = List(5) { start + step * it }
        } else {
            val start = rnd.nextInt(1, 5)
            val factor = rnd.nextInt(2, 4)
            terms = List(5) { i -> var v = start; repeat(i) { v *= factor }; v }
        }
        val shown = terms.take(4).joinToString(", ")
        val answer = terms[4]
        val step = terms[1] - terms[0]
        val distractors = listOf(answer + 1, answer - 1, answer + step, answer - step, answer + 2)
            .filter { it > 0 && it != answer }
            .distinct()
            .shuffled(rnd)
            .take(3)
        return buildQuestion(
            QuestionCategory.LOGIC,
            tr(
                "¿Cuál continúa la secuencia?",
                "Which number continues the sequence?",
                "Quel nombre continue la suite\u00A0?",
                "Welche Zahl setzt die Folge fort?",
                "Quale numero continua la sequenza?",
                "数列の続きになる数はどれ？",
            ) + "\n$shown, …",
            answer.toString(),
            distractors.map { it.toString() },
            rnd,
        )
    }

    // --- Bancos --------------------------------------------------------------------------

    private fun fromBank(category: QuestionCategory, bank: List<BankItem>, day: Long, slot: Int, rnd: Random): Question {
        val counter = day * QUESTIONS_PER_ALARM + slot
        val cycle = counter / bank.size
        val position = (counter % bank.size).toInt()
        val order = bank.indices.shuffled(Random(cycle))
        val item = bank[order[position]]
        return buildQuestion(category, item.text, item.correct, item.wrong, rnd, item.topic, item.asOf)
    }

    private fun buildQuestion(
        category: QuestionCategory,
        text: String,
        correct: String,
        wrong: List<String>,
        rnd: Random,
        topic: String? = null,
        asOf: YearMonth? = null,
    ): Question {
        val options = (wrong.take(3) + correct).shuffled(rnd)
        return Question(category, text, options, options.indexOf(correct), topic, asOf)
    }
}
