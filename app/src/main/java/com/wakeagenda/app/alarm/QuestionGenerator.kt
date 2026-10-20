package com.wakeagenda.app.alarm

import java.time.LocalDate
import kotlin.random.Random

enum class QuestionCategory(val label: String) {
    GENERAL("Cultura general"),
    MATH("Cálculo"),
    LOGIC("Lógica"),
    TRIVIA("Curiosidades"),
}

data class Question(
    val category: QuestionCategory,
    val text: String,
    val options: List<String>,
    val correctIndex: Int,
)

/**
 * Genera 3 preguntas distintas cada día. Es determinista por (fecha, alarma): al volver a sonar
 * tras una suspensión se muestran las mismas preguntas, y cada día cambian.
 *
 * Las preguntas de banco se recorren con una permutación por ciclo, de modo que no se repiten
 * hasta agotar el banco. Con bancos pequeños los ciclos son cortos: ampliar a un JSON en assets.
 */
object QuestionGenerator {

    const val QUESTIONS_PER_ALARM = 3

    fun generate(date: LocalDate, alarmId: Long): List<Question> {
        val day = date.toEpochDay()
        val seed = day * 1009L + alarmId
        val categories = QuestionCategory.entries.shuffled(Random(seed)).take(QUESTIONS_PER_ALARM)
        return categories.mapIndexed { slot, category ->
            val rnd = Random(seed * 31 + slot)
            when (category) {
                QuestionCategory.MATH -> mathQuestion(rnd)
                QuestionCategory.LOGIC ->
                    if (rnd.nextBoolean()) sequenceQuestion(rnd) else fromBank(QuestionCategory.LOGIC, logicBank, day, slot, rnd)
                QuestionCategory.GENERAL -> fromBank(QuestionCategory.GENERAL, generalBank, day, slot, rnd)
                QuestionCategory.TRIVIA -> fromBank(QuestionCategory.TRIVIA, triviaBank, day, slot, rnd)
            }
        }
    }

    // --- Matemáticas ---------------------------------------------------------------------

    private fun mathQuestion(rnd: Random): Question {
        val (text, answer) = when (rnd.nextInt(3)) {
            0 -> {
                val a = rnd.nextInt(6, 61)
                val b = rnd.nextInt(6, 41)
                "$a + $b =" to a + b
            }
            1 -> {
                val a = rnd.nextInt(20, 100)
                val b = rnd.nextInt(5, a)
                "$a − $b =" to a - b
            }
            else -> {
                val a = rnd.nextInt(3, 13)
                val b = rnd.nextInt(3, 13)
                "$a × $b =" to a * b
            }
        }
        val distractors = listOf(-10, -2, -1, 1, 2, 10)
            .shuffled(rnd)
            .map { answer + it }
            .filter { it >= 0 && it != answer }
            .distinct()
            .take(3)
        return buildQuestion(QuestionCategory.MATH, text, answer.toString(), distractors.map { it.toString() }, rnd)
    }

    // --- Secuencias ----------------------------------------------------------------------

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
            "¿Cuál continúa la secuencia?\n$shown, …",
            answer.toString(),
            distractors.map { it.toString() },
            rnd,
        )
    }

    // --- Bancos --------------------------------------------------------------------------

    private class BankItem(val text: String, val correct: String, val wrong: List<String>)

    private fun fromBank(category: QuestionCategory, bank: List<BankItem>, day: Long, slot: Int, rnd: Random): Question {
        val counter = day * QUESTIONS_PER_ALARM + slot
        val cycle = counter / bank.size
        val position = (counter % bank.size).toInt()
        val order = bank.indices.shuffled(Random(cycle))
        val item = bank[order[position]]
        return buildQuestion(category, item.text, item.correct, item.wrong, rnd)
    }

    private fun buildQuestion(
        category: QuestionCategory,
        text: String,
        correct: String,
        wrong: List<String>,
        rnd: Random,
    ): Question {
        val options = (wrong.take(3) + correct).shuffled(rnd)
        return Question(category, text, options, options.indexOf(correct))
    }

    private val generalBank = listOf(
        BankItem("¿Cuál es la capital de Francia?", "París", listOf("Berlín", "Roma", "Lisboa")),
        BankItem("¿Cuál es el planeta más grande del Sistema Solar?", "Júpiter", listOf("Saturno", "Neptuno", "La Tierra")),
        BankItem("¿Quién escribió «Don Quijote de la Mancha»?", "Miguel de Cervantes", listOf("Lope de Vega", "Francisco de Quevedo", "Calderón de la Barca")),
        BankItem("¿Cuál es el océano más grande del planeta?", "Pacífico", listOf("Atlántico", "Índico", "Ártico")),
        BankItem("¿Qué elemento químico tiene el símbolo O?", "Oxígeno", listOf("Oro", "Osmio", "Hidrógeno")),
        BankItem("¿Cuál es la capital de Japón?", "Tokio", listOf("Kioto", "Osaka", "Seúl")),
        BankItem("¿Cuál es la capital de Italia?", "Roma", listOf("Milán", "Venecia", "Nápoles")),
        BankItem("¿Quién pintó «Las Meninas»?", "Velázquez", listOf("Goya", "Murillo", "El Greco")),
        BankItem("¿Cuántos jugadores de cada equipo hay en el campo en un partido de fútbol?", "11", listOf("9", "10", "12")),
        BankItem("¿En qué año llegó el ser humano a la Luna por primera vez?", "1969", listOf("1959", "1965", "1972")),
        BankItem("¿En qué país se encuentran las pirámides de Giza?", "Egipto", listOf("México", "Perú", "Sudán")),
        BankItem("¿Qué río atraviesa París?", "El Sena", listOf("El Támesis", "El Rin", "El Danubio")),
        BankItem("¿Cuántos días tiene un año bisiesto?", "366", listOf("365", "364", "367")),
        BankItem("¿Qué metal es líquido a temperatura ambiente?", "Mercurio", listOf("Plomo", "Hierro", "Cobre")),
        BankItem("¿Cuántos colores se distinguen tradicionalmente en el arcoíris?", "7", listOf("5", "6", "8")),
        BankItem("¿Quién pintó la «Mona Lisa»?", "Leonardo da Vinci", listOf("Miguel Ángel", "Rafael", "Botticelli")),
    )

    private val triviaBank = listOf(
        BankItem("¿Cuántos corazones tiene un pulpo?", "3", listOf("1", "2", "4")),
        BankItem("¿Cuál es el animal terrestre más rápido?", "El guepardo", listOf("El león", "El caballo", "La gacela")),
        BankItem("¿Qué alimento puede conservarse casi indefinidamente sin estropearse?", "La miel", listOf("La leche", "El pan", "Las fresas")),
        BankItem("¿Cuántos huesos tiene el cuerpo de un adulto?", "206", listOf("186", "216", "256")),
        BankItem("¿Cuál es el planeta más cercano al Sol?", "Mercurio", listOf("Venus", "Marte", "La Tierra")),
        BankItem("¿Cuál es el único mamífero capaz de volar de verdad?", "El murciélago", listOf("La ardilla voladora", "El colibrí", "El pingüino")),
        BankItem("¿Cuál es el animal más grande del mundo?", "La ballena azul", listOf("El elefante africano", "El tiburón ballena", "La jirafa")),
        BankItem("¿Qué planeta se conoce como «el planeta rojo»?", "Marte", listOf("Venus", "Júpiter", "Mercurio")),
        BankItem("¿De qué color son las cajas negras de los aviones?", "Naranja", listOf("Negro", "Rojo", "Amarillo")),
        BankItem("¿Cuántas patas tiene una araña?", "8", listOf("6", "10", "12")),
    )

    private val logicBank = listOf(
        BankItem("¿Cuál NO es una fruta?", "Zanahoria", listOf("Manzana", "Pera", "Uva")),
        BankItem("Si hoy es lunes, ¿qué día será dentro de 3 días?", "Jueves", listOf("Miércoles", "Viernes", "Martes")),
        BankItem("¿Qué día sigue?\nlunes, miércoles, viernes, …", "Domingo", listOf("Sábado", "Lunes", "Martes")),
        BankItem("¿Cuál NO es un planeta?", "La Luna", listOf("Marte", "Venus", "Saturno")),
        BankItem("¿Cuántos huevos hay en media docena?", "6", listOf("4", "8", "12")),
        BankItem("¿Qué número sobra?\n2, 4, 6, 9, 10", "9", listOf("2", "6", "10")),
        BankItem("¿Cuál es el doble de la mitad de 10?", "10", listOf("5", "20", "2")),
        BankItem(
            "Si 3 gatos cazan 3 ratones en 3 minutos, ¿cuántos gatos cazan 100 ratones en 100 minutos?",
            "3", listOf("100", "33", "1"),
        ),
    )
}
