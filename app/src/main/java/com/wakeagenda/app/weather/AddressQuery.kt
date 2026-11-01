package com.wakeagenda.app.weather

import java.text.Normalizer
import java.util.Locale

/**
 * Lo escrito en el buscador de direcciones, separado en calle, número y localidad:
 * «Nogal 8, Córdoba» → calle «Nogal», número «8», localidad «Córdoba».
 */
data class ParsedAddress(
    /** Nombre de la calle tal como se escribió, sin el número («Nogal»). */
    val street: String,
    val number: String,
    /** Población escrita tras la última coma; vacía si no se escribió. */
    val locality: String,
) {
    /** La calle ya empieza por «Calle», «Avenida», «Plaza»… */
    val hasStreetType: Boolean
        get() = AddressQueries.words(street).firstOrNull()?.let { it in STREET_TYPES } == true

    /** Palabra más larga y distintiva del nombre (sin tipo de vía ni artículos), para comprobar si un resultado es esa calle. */
    val keyWord: String
        get() = AddressQueries.words(street).filter { it !in STREET_TYPES && it !in ARTICLES && it.length >= 3 }
            .maxByOrNull { it.length }.orEmpty()

    private companion object {
        val ARTICLES = setOf("el", "la", "los", "las", "del", "de", "al", "the", "der", "die", "das", "le", "les", "du", "des", "il", "lo", "dei", "delle", "della")
    }
}

internal val STREET_TYPES = setOf(
    "calle", "c", "cl", "avenida", "avda", "av", "plaza", "pza", "pl", "paseo", "pso", "camino", "carretera", "ctra", "ronda",
    "travesia", "via", "vial", "glorieta", "urbanizacion", "urb", "callejon", "cuesta", "pasaje", "rambla", "carrer", "passeig",
    "avinguda", "plaça", "street", "st", "road", "rd", "avenue", "ave", "lane", "rue", "boulevard", "strasse", "straße", "weg", "platz", "viale", "piazza", "corso",
)

object AddressQueries {
    /** Palabras en minúsculas y sin tildes ni signos. */
    fun words(text: String): List<String> =
        fold(text).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }

    fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").lowercase(Locale.ROOT).trim()

    private val NUMBER = Regex("(?<![\\p{L}\\p{N}])(\\d{1,4})(?:\\s?[A-Za-z]|\\s?(?:bis|dup|duplicado))?(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

    /** Códigos postales (5 cifras, o formatos de otros países) no son números de portal. */
    private fun isPostcode(part: String) = part.trim().matches(Regex("\\d{4,5}(-\\d{3,4})?"))

    fun parse(query: String): ParsedAddress {
        val parts = query.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return ParsedAddress("", "", "")
        // La localidad es lo último que tenga letras y no sea un código postal («…, 14006, Córdoba»).
        val locality = if (parts.size >= 2) parts.last().takeIf { part -> !isPostcode(part) && part.count { it.isLetter() } >= 3 && !NUMBER.matches(part) }.orEmpty() else ""
        val streetParts = parts.dropLast(if (locality.isNotEmpty()) 1 else 0).filterNot { isPostcode(it) }
        val first = streetParts.firstOrNull().orEmpty()
        // «Calle Mayor, 5»: el número puede ir en su propia parte.
        val numberFromSecond = streetParts.drop(1).firstNotNullOfOrNull { NUMBER.matchEntire(it)?.value?.replace(" ", "") }
        val match = NUMBER.findAll(first).lastOrNull()
        val number = numberFromSecond ?: match?.value?.replace(" ", "").orEmpty()
        val name = if (match != null && numberFromSecond == null) first.removeRange(match.range).replace(Regex("\\s+"), " ").trim(' ', ',') else first
        return ParsedAddress(name, number, locality)
    }

    /**
     * Textos con los que probar la búsqueda, del más fiel al más permisivo. En OpenStreetMap la calle suele llamarse
     * «Calle El Nogal», así que «Nogal 8, Córdoba» se prueba también como «Calle Nogal 8 Córdoba».
     */
    fun variants(query: String, parsed: ParsedAddress = parse(query)): List<String> {
        val out = LinkedHashSet<String>()
        out += query.trim()
        if (parsed.street.isNotBlank() && !parsed.hasStreetType) {
            val tail = listOf(parsed.number, parsed.locality).filter { it.isNotBlank() }.joinToString(" ")
            out += "Calle ${parsed.street} $tail".trim()
        }
        return out.toList()
    }
}
