package com.wakeagenda.app.alarm

/**
 * Lee el banco de preguntas generado (assets/questions_es.tsv).
 * Una pregunta por línea: categoría ⇥ enunciado ⇥ correcta ⇥ fallo1 ⇥ fallo2 ⇥ fallo3. Las líneas que
 * empiezan por «#» son comentarios. Las líneas mal formadas se ignoran en vez de romper la app.
 */
internal object BankLoader {

    fun parse(lines: Sequence<String>): Map<QuestionCategory, List<BankItem>> {
        val out = LinkedHashMap<QuestionCategory, MutableList<BankItem>>()
        for (line in lines) {
            if (line.isBlank() || line.startsWith("#")) continue
            val parts = line.split('\t')
            if (parts.size != 6) continue
            val category = runCatching { QuestionCategory.valueOf(parts[0]) }.getOrNull() ?: continue
            val text = parts[1].trim()
            val correct = parts[2].trim()
            val wrong = parts.subList(3, 6).map { it.trim() }
            val options = wrong + correct
            if (text.isEmpty() || options.any { it.isEmpty() } || options.map { it.lowercase() }.toSet().size != 4) continue
            out.getOrPut(category) { mutableListOf() } += BankItem(text, correct, wrong)
        }
        return out
    }
}
