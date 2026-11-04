package com.wakeagenda.app.ui.components

import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.i18n.LanguageManager
import java.text.Normalizer
import java.util.Locale

/**
 * Números dictados en palabras → cifras («calle Alcalá cuarenta y cinco» → «calle Alcalá 45», «dos mil veintiséis»
 * → «2026»). Así una dirección dictada se encuentra igual que si se escribe. Lógica pura y comprobable.
 *
 * Solo en español (el idioma del dictado es el de la app). «un», «una» y «uno» sueltos se dejan como palabra («una
 * reunión» no es «1 reunión»); sí cuentan dentro de un número («treinta y uno», «un millón», «ciento uno»).
 */
object SpokenNumbers {

    fun toDigits(text: String, language: AppLanguage = LanguageManager.currentOrDefault()): String =
        if (language == AppLanguage.ES) spanish(text) else text

    private enum class Kind { UNIT, ONE, TEEN, TENS, HUNDRED, HUNDRED_EXACT, THOUSAND, MILLION, ZERO }
    private data class Word(val kind: Kind, val value: Long)

    private val words: Map<String, Word> = buildMap {
        listOf("dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve").forEachIndexed { i, w -> put(w, Word(Kind.UNIT, i + 2L)) }
        listOf("un", "uno", "una").forEach { put(it, Word(Kind.ONE, 1)) }
        put("cero", Word(Kind.ZERO, 0))
        listOf("diez", "once", "doce", "trece", "catorce", "quince", "dieciseis", "diecisiete", "dieciocho", "diecinueve", "veinte")
            .forEachIndexed { i, w -> put(w, Word(Kind.TEEN, i + 10L)) }
        listOf("veintiun", "veintiuno", "veintiuna").forEach { put(it, Word(Kind.TEEN, 21)) }
        listOf("veintidos", "veintitres", "veinticuatro", "veinticinco", "veintiseis", "veintisiete", "veintiocho", "veintinueve")
            .forEachIndexed { i, w -> put(w, Word(Kind.TEEN, i + 22L)) }
        listOf("treinta", "cuarenta", "cincuenta", "sesenta", "setenta", "ochenta", "noventa")
            .forEachIndexed { i, w -> put(w, Word(Kind.TENS, (i + 3L) * 10)) }
        put("cien", Word(Kind.HUNDRED_EXACT, 100))
        put("ciento", Word(Kind.HUNDRED, 100))
        mapOf(
            "doscientos" to 200L, "trescientos" to 300L, "cuatrocientos" to 400L, "quinientos" to 500L,
            "seiscientos" to 600L, "setecientos" to 700L, "ochocientos" to 800L, "novecientos" to 900L,
        ).forEach { (w, v) ->
            put(w, Word(Kind.HUNDRED, v))
            put(w.removeSuffix("os") + "as", Word(Kind.HUNDRED, v)) // doscientas, quinientas…
        }
        put("mil", Word(Kind.THOUSAND, 1000))
        put("millon", Word(Kind.MILLION, 1_000_000))
        put("millones", Word(Kind.MILLION, 1_000_000))
    }

    private fun key(token: String): String =
        Normalizer.normalize(token, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase(Locale.ROOT)

    /** Palabra con su puntuación pegada: «(cuarenta», «cinco,» → lo de delante, el núcleo y lo de detrás. */
    private data class Token(val lead: String, val core: String, val trail: String, val space: String)

    private fun tokenize(text: String): List<Token> {
        val out = ArrayList<Token>()
        Regex("(\\S+)(\\s*)").findAll(text).forEach { m ->
            val raw = m.groupValues[1]
            val lead = raw.takeWhile { !it.isLetterOrDigit() }
            val rest = raw.drop(lead.length)
            val core = rest.dropLastWhile { !it.isLetterOrDigit() }
            out += Token(lead, core, rest.drop(core.length), m.groupValues[2])
        }
        return out
    }

    /** Estado del número en curso: millones, miles y lo que va por debajo de mil (centenas, decenas y unidades). */
    private class Builder {
        var millions = 0L
        var thousands = 0L
        var current = 0L
        var hasHundreds = false
        var hasTens = false // decena sola (treinta…): admite «y» + unidad
        var closedTens = false // diez…veintinueve: ya no admite unidad
        var hasUnits = false
        var sawThousand = false
        var sawMillion = false
        var tokens = 0
        var onlyOne = true // el número es solo «un/una/uno»: no se convierte

        val value: Long get() = millions + thousands + current

        fun resetGroup() {
            current = 0; hasHundreds = false; hasTens = false; closedTens = false; hasUnits = false
        }

        /** Intenta añadir [w]; false si no encaja en el número que se está formando. */
        fun add(w: Word, next: Word?): Boolean {
            when (w.kind) {
                Kind.ZERO -> {
                    if (tokens > 0) return false
                    hasUnits = true; closedTens = true; hasHundreds = true
                }
                Kind.ONE, Kind.UNIT -> {
                    if (hasUnits || closedTens || (hasTens)) return false
                    // «un/una/uno» al principio solo si sigue «mil» o «millón» (o forma parte de algo ya empezado).
                    if (w.kind == Kind.ONE && tokens == 0 && next?.kind != Kind.THOUSAND && next?.kind != Kind.MILLION) return false
                    current += w.value; hasUnits = true
                }
                Kind.TEEN -> {
                    if (hasTens || closedTens || hasUnits) return false
                    current += w.value; closedTens = true
                }
                Kind.TENS -> {
                    if (hasTens || closedTens || hasUnits) return false
                    current += w.value; hasTens = true
                }
                Kind.HUNDRED, Kind.HUNDRED_EXACT -> {
                    if (hasHundreds || hasTens || closedTens || hasUnits) return false
                    current += w.value; hasHundreds = true
                    if (w.kind == Kind.HUNDRED_EXACT) { closedTens = true; hasUnits = true }
                }
                Kind.THOUSAND -> {
                    if (sawThousand) return false
                    thousands = (if (current == 0L) 1 else current) * 1000
                    sawThousand = true
                    resetGroup()
                }
                Kind.MILLION -> {
                    if (sawMillion || sawThousand) return false
                    millions = (if (current == 0L) 1 else current) * 1_000_000
                    sawMillion = true
                    resetGroup()
                }
            }
            if (w.kind != Kind.ONE) onlyOne = false
            tokens++
            return true
        }

        /** «treinta y dos»: la «y» solo vale entre una decena sola y una unidad. */
        fun acceptsAnd(next: Word?): Boolean =
            hasTens && !hasUnits && (next?.kind == Kind.UNIT || next?.kind == Kind.ONE)

        fun takeUnitAfterAnd(w: Word) {
            current += w.value; hasUnits = true; onlyOne = false; tokens += 2
        }
    }

    /** Lugares cuyo nombre empieza por un número y que no se deben convertir («Tres Cantos», no «3 Cantos»). */
    private val places = setOf(
        "tres cantos", "dos hermanas", "dos torres", "dos aguas", "siete aguas", "cuatro caminos", "cinco villas",
        "mil palmeras", "tres cruces", "cinco casas", "siete iglesias", "tres puentes", "cuatro vientos",
    )

    /**
     * El número forma parte de un nombre propio: un lugar conocido, o una palabra con mayúscula (el dictado pone
     * mayúscula a los nombres propios) en mitad del texto, o al principio si la siguiente también la lleva.
     */
    private fun isProperName(tokens: List<Token>, i: Int): Boolean {
        val t = tokens[i]
        val next = tokens.getOrNull(i + 1)
        if (next != null && "${key(t.core)} ${key(next.core)}" in places) return true
        if (!t.core.first().isUpperCase()) return false
        if (i > 0) return true
        return next != null && next.core.firstOrNull()?.isUpperCase() == true && words[key(next.core)] == null
    }

    private fun spanish(text: String): String {
        if (text.isBlank()) return text
        val tokens = tokenize(text)
        val out = StringBuilder()
        var i = 0
        while (i < tokens.size) {
            val start = i
            val b = Builder()
            var last = i - 1
            while (i < tokens.size) {
                val t = tokens[i]
                // La puntuación corta el número: «treinta, cinco» son dos.
                if (i > start && tokens[i - 1].trail.isNotEmpty()) break
                if (i > start && t.lead.isNotEmpty()) break
                val k = key(t.core)
                if (k == "y" && i > start) {
                    val next = tokens.getOrNull(i + 1)?.let { words[key(it.core)] }
                    if (b.acceptsAnd(next) && t.trail.isEmpty() && tokens[i + 1].lead.isEmpty()) {
                        b.takeUnitAfterAnd(next!!)
                        last = i + 1
                        i += 2
                        continue
                    }
                    break
                }
                val w = words[k] ?: break
                if (isProperName(tokens, i)) break
                val next = tokens.getOrNull(i + 1)?.let { words[key(it.core)] }
                if (!b.add(w, next)) break
                last = i
                i++
            }
            if (last >= start && !b.onlyOne) {
                val first = tokens[start]
                val end = tokens[last]
                out.append(first.lead).append(b.value).append(end.trail).append(end.space)
                i = last + 1
            } else {
                val t = tokens[start]
                out.append(t.lead).append(t.core).append(t.trail).append(t.space)
                i = start + 1
            }
        }
        return out.toString()
    }
}
