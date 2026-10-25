package com.wakeagenda.app.alarm

import com.wakeagenda.app.i18n.AppLanguage
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeParseException

/**
 * Lee los bancos de preguntas de assets/ (questions_es.tsv generado, y los bancos curados de política,
 * geopolítica y actualidad). Una pregunta por línea:
 *
 *     categoría ⇥ enunciado ⇥ correcta ⇥ fallo1 ⇥ fallo2 ⇥ fallo3 [⇥ válida hasta ⇥ tema ⇥ vigente a]
 *
 * Las tres últimas columnas son opcionales y pueden ir vacías: «válida hasta» (AAAA-MM-DD) es para lo que depende de
 * la fecha (cargos, cifras, actualidad): deja de salir al pasar ese día; «tema» es el título del artículo de Wikipedia
 * (es) que el tutor explica; «vigente a» (AAAA-MM) es el mes en que se comprobó el dato y se muestra en la pregunta.
 * Una fecha mal escrita descarta la línea. Las líneas que empiezan por «#» son comentarios. Las líneas mal formadas se
 * ignoran en vez de romper la app.
 */
internal object BankLoader {

    /** Archivos de assets que se cargan al arrancar, en este orden. Si alguno falta se sigue con los demás. */
    val ASSET_FILES = listOf("questions_es.tsv", "questions_politica_es.tsv", "questions_actualidad_es.tsv")

    /** Lo mismo para la versión en inglés. */
    val ASSET_FILES_EN = listOf("questions_en.tsv", "questions_politica_en.tsv", "questions_actualidad_en.tsv")

    /**
     * Archivos de francés, alemán e italiano: un banco curado (cultura general, geografía, historia, ciencia, arte,
     * lengua, deportes, curiosidades y lógica), más política y geopolítica, y actualidad. Todos son traducciones o
     * adaptaciones escritas a mano de los bancos en inglés (no hay banco generado de Wikidata en estos idiomas).
     */
    fun assetFilesFor(language: AppLanguage): List<String> = when (language) {
        AppLanguage.ES -> ASSET_FILES
        AppLanguage.EN -> ASSET_FILES_EN
        else -> listOf(
            "questions_curated_${language.tag}.tsv",
            "questions_politica_${language.tag}.tsv",
            "questions_actualidad_${language.tag}.tsv",
        )
    }

    fun parse(lines: Sequence<String>): Map<QuestionCategory, List<BankItem>> {
        val out = LinkedHashMap<QuestionCategory, MutableList<BankItem>>()
        for (line in lines) {
            if (line.isBlank() || line.startsWith("#")) continue
            val parts = line.split('\t')
            if (parts.size !in 6..9) continue
            val category = runCatching { QuestionCategory.valueOf(parts[0]) }.getOrNull() ?: continue
            val text = unescape(parts[1])
            val correct = unescape(parts[2])
            val wrong = parts.subList(3, 6).map { unescape(it) }
            val options = wrong + correct
            if (text.isEmpty() || options.any { it.isEmpty() } || options.map { it.lowercase() }.toSet().size != 4) continue
            val expiresRaw = parts.getOrNull(6)?.trim().orEmpty()
            val expires = if (expiresRaw.isEmpty()) null else parseDate(expiresRaw)
            if (expiresRaw.isNotEmpty() && expires == null) continue
            val topic = parts.getOrNull(7)?.trim()?.takeIf { it.isNotEmpty() }
            val asOfRaw = parts.getOrNull(8)?.trim().orEmpty()
            val asOf = if (asOfRaw.isEmpty()) null else parseMonth(asOfRaw)
            if (asOfRaw.isNotEmpty() && asOf == null) continue
            out.getOrPut(category) { mutableListOf() } += BankItem(text, correct, wrong, expires, topic, asOf)
        }
        return out
    }

    /** Une varios bancos ya leídos en uno solo, conservando el orden. */
    fun merge(banks: List<Map<QuestionCategory, List<BankItem>>>): Map<QuestionCategory, List<BankItem>> {
        val out = LinkedHashMap<QuestionCategory, MutableList<BankItem>>()
        banks.forEach { bank -> bank.forEach { (category, items) -> out.getOrPut(category) { mutableListOf() } += items } }
        return out
    }

    /** Un «\n» escrito en el archivo (dos caracteres) es un salto de línea dentro del enunciado o de una opción. */
    private fun unescape(raw: String): String = raw.trim().replace("\\n", "\n")

    private fun parseMonth(raw: String): YearMonth? =
        try { YearMonth.parse(raw.trim()) } catch (_: DateTimeParseException) { null }

    private fun parseDate(raw: String): LocalDate? =
        try { LocalDate.parse(raw.trim()) } catch (_: DateTimeParseException) { null }
}
