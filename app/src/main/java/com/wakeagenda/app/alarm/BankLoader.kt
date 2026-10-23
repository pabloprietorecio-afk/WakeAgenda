package com.wakeagenda.app.alarm

import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Lee los bancos de preguntas de assets/ (questions_es.tsv generado, y los bancos curados de política,
 * geopolítica y actualidad). Una pregunta por línea:
 *
 *     categoría ⇥ enunciado ⇥ correcta ⇥ fallo1 ⇥ fallo2 ⇥ fallo3 [⇥ válida hasta (AAAA-MM-DD)]
 *
 * La séptima columna es opcional: las preguntas que dependen de la fecha (cargos, cifras, actualidad) la llevan y
 * dejan de salir al pasar ese día. Las líneas que empiezan por «#» son comentarios. Las líneas mal formadas se
 * ignoran en vez de romper la app.
 */
internal object BankLoader {

    /** Archivos de assets que se cargan al arrancar, en este orden. Si alguno falta se sigue con los demás. */
    val ASSET_FILES = listOf("questions_es.tsv", "questions_politica_es.tsv", "questions_actualidad_es.tsv")

    fun parse(lines: Sequence<String>): Map<QuestionCategory, List<BankItem>> {
        val out = LinkedHashMap<QuestionCategory, MutableList<BankItem>>()
        for (line in lines) {
            if (line.isBlank() || line.startsWith("#")) continue
            val parts = line.split('\t')
            if (parts.size != 6 && parts.size != 7) continue
            val category = runCatching { QuestionCategory.valueOf(parts[0]) }.getOrNull() ?: continue
            val text = parts[1].trim()
            val correct = parts[2].trim()
            val wrong = parts.subList(3, 6).map { it.trim() }
            val options = wrong + correct
            if (text.isEmpty() || options.any { it.isEmpty() } || options.map { it.lowercase() }.toSet().size != 4) continue
            val expires = if (parts.size == 7) parseDate(parts[6]) ?: continue else null
            out.getOrPut(category) { mutableListOf() } += BankItem(text, correct, wrong, expires)
        }
        return out
    }

    /** Une varios bancos ya leídos en uno solo, conservando el orden. */
    fun merge(banks: List<Map<QuestionCategory, List<BankItem>>>): Map<QuestionCategory, List<BankItem>> {
        val out = LinkedHashMap<QuestionCategory, MutableList<BankItem>>()
        banks.forEach { bank -> bank.forEach { (category, items) -> out.getOrPut(category) { mutableListOf() } += items } }
        return out
    }

    private fun parseDate(raw: String): LocalDate? =
        try { LocalDate.parse(raw.trim()) } catch (_: DateTimeParseException) { null }
}
