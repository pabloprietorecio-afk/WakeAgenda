package com.wakeagenda.app.alarm

import java.time.LocalDate
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Elección al azar «inteligente» de categorías y preguntas. Lógica pura, sin Android, para poder probarla.
 *
 * Dos ideas:
 *  1. Las categorías no son equiprobables: política, geopolítica y actualidad pesan más para que salgan a menudo,
 *     y una categoría sin preguntas válidas (p. ej. actualidad caducada) no sale nunca.
 *  2. Dentro de una categoría no se elige «una pregunta cualquiera», sino primero un tipo de pregunta (familia) y
 *     luego una pregunta de ese tipo. Así los miles de «¿Quién dirigió la película…?» generados no tapan a las
 *     preguntas escritas a mano, y en un mismo despertar no salen dos del mismo tipo.
 */
internal object QuestionPicker {

    /** Peso de cada categoría al sortear las 3 preguntas del despertar. Tocar aquí cambia la mezcla. */
    val WEIGHTS: Map<QuestionCategory, Int> = mapOf(
        QuestionCategory.POLITICS to 4,
        QuestionCategory.GEOPOLITICS to 4,
        QuestionCategory.CURRENT to 4,
        QuestionCategory.GENERAL to 3,
        QuestionCategory.GEOGRAPHY to 3,
        QuestionCategory.HISTORY to 3,
        QuestionCategory.SCIENCE to 3,
        QuestionCategory.TRIVIA to 3,
        QuestionCategory.ARTS to 2,
        QuestionCategory.LANGUAGE to 2,
        QuestionCategory.SPORTS to 2,
        QuestionCategory.MATH to 2,
        QuestionCategory.LOGIC to 2,
    )

    /** Categorías con algo que preguntar hoy. Cálculo y lógica se generan al vuelo, así que siempre cuentan. */
    fun availableCategories(banks: Map<QuestionCategory, List<BankItem>>, today: LocalDate): List<QuestionCategory> =
        QuestionCategory.entries.filter { category ->
            category == QuestionCategory.MATH || category == QuestionCategory.LOGIC ||
                banks[category].orEmpty().any { it.isValidOn(today) }
        }

    /** [count] categorías distintas, sorteadas con los pesos de [WEIGHTS] y sin repetir. */
    fun pickCategories(available: List<QuestionCategory>, count: Int, rnd: Random): List<QuestionCategory> {
        val pool = available.toMutableList()
        val out = ArrayList<QuestionCategory>(count)
        while (out.size < count && pool.isNotEmpty()) {
            val chosen = weightedIndex(pool.map { (WEIGHTS[it] ?: 1).toDouble() }, rnd)
            out += pool.removeAt(chosen)
        }
        return out
    }

    /**
     * Una pregunta de [bank] vigente hoy. Prefiere las que no están en [exclude] y los tipos de pregunta que no
     * están en [avoidFamilies]; si no queda nada de eso, relaja primero los tipos y luego las exclusiones.
     */
    fun pickItem(
        bank: List<BankItem>,
        exclude: Set<String>,
        avoidFamilies: Set<String>,
        today: LocalDate,
        rnd: Random,
    ): BankItem {
        val valid = bank.filter { it.isValidOn(today) }.ifEmpty { bank }
        val fresh = valid.filter { it.text !in exclude }
        val candidates = fresh.filter { it.family !in avoidFamilies }
            .ifEmpty { fresh }
            .ifEmpty { valid.filter { it.family !in avoidFamilies } }
            .ifEmpty { valid }
        // Primero el tipo de pregunta (con peso √tamaño: los tipos enormes no aplastan a los pequeños)…
        val families = candidates.groupBy { it.family }.entries.toList()
        val family = families[weightedIndex(families.map { sqrt(it.value.size.toDouble()) }, rnd)]
        // …y después una pregunta de ese tipo.
        return family.value[rnd.nextInt(family.value.size)]
    }

    /** Primeras palabras del enunciado, en minúsculas y sin signos ni cifras: identifica la «plantilla» de la pregunta. */
    fun family(text: String): String =
        text.lowercase()
            .replace(Regex("[^\\p{L} ]"), " ")
            .split(' ')
            .filter { it.isNotEmpty() }
            .take(4)
            .joinToString(" ")

    private fun weightedIndex(weights: List<Double>, rnd: Random): Int {
        val total = weights.sum()
        var r = rnd.nextDouble() * total
        for ((i, w) in weights.withIndex()) {
            r -= w
            if (r < 0) return i
        }
        return weights.lastIndex
    }
}
