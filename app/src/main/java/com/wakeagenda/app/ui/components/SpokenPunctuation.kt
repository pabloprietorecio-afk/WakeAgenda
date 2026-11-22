package com.wakeagenda.app.ui.components

import com.wakeagenda.app.i18n.AppLanguage
import java.text.Normalizer
import java.util.Locale

/**
 * Puntuación dictada → signos, para las notas: «comprar pan punto y aparte llamar a Luis coma Ana y Pedro» →
 * «Comprar pan.\nLlamar a Luis, Ana y Pedro». Pone mayúscula al empezar cada frase y quita los espacios sobrantes.
 *
 * Entiende, en español: punto, punto y seguido, punto y aparte, punto final, coma, dos puntos, punto y coma, puntos
 * suspensivos, nueva línea / salto de línea / nuevo párrafo, abre y cierra interrogación, exclamación, paréntesis y
 * comillas (y lo equivalente en los demás idiomas de la app).
 *
 * «Punto» y «coma» solo cuentan como signo cuando no forman parte de la frase: «poner el coche a punto», «en su punto»,
 * «punto de encuentro», «estar en coma» se dejan tal cual. Si el dictado ya trae los signos, no se duplican.
 * Lógica pura y comprobable.
 */
object SpokenPunctuation {

    private const val BREAK = "\n"

    /** Una regla: [pattern] (sin acentos ni mayúsculas, palabra entera) → [symbol], salvo con las palabras vecinas indicadas. */
    private data class Rule(
        val pattern: String,
        val symbol: String,
        val notAfter: Set<String> = emptySet(),
        val notBefore: Set<String> = emptySet(),
    )

    private val spanish = listOf(
        Rule("""punto\s+y\s+aparte|punto\s+aparte""", ".$BREAK"),
        Rule("""punto\s+y\s+seguido|punto\s+seguido|punto\s+final""", "."),
        Rule("""punto\s+y\s+coma""", ";"),
        Rule("""puntos\s+suspensivos""", "…"),
        Rule("""dos\s+puntos""", ":", notBefore = setOf("de", "del", "mas", "menos", "por")),
        Rule("""(?:nueva\s+linea|linea\s+nueva|salto\s+de\s+linea|nuevo\s+parrafo|parrafo\s+nuevo|siguiente\s+linea)""", BREAK),
        Rule("""(?:abre|abrir|abro)\s+(?:signo\s+de\s+)?interrogacion""", "¿"),
        Rule("""(?:cierra|cerrar|cierro)\s+(?:signo\s+de\s+)?interrogacion|signo\s+de\s+interrogacion""", "?"),
        Rule("""(?:abre|abrir|abro)\s+(?:signo\s+de\s+)?(?:exclamacion|admiracion)""", "¡"),
        Rule("""(?:cierra|cerrar|cierro)\s+(?:signo\s+de\s+)?(?:exclamacion|admiracion)|signo\s+de\s+(?:exclamacion|admiracion)""", "!"),
        Rule("""(?:abre|abrir|abro)\s+parentesis""", "("),
        Rule("""(?:cierra|cerrar|cierro)\s+parentesis""", ")"),
        Rule("""(?:abre|abrir|abro)\s+comillas""", "«"),
        Rule("""(?:cierra|cerrar|cierro)\s+comillas""", "»"),
        Rule(
            "punto", ".",
            notAfter = setOf("a", "en", "un", "el", "al", "del", "ese", "este", "aquel", "cada", "mi", "tu", "su", "buen", "mal", "algun", "ningun", "que", "otro", "primer", "segundo", "tercer", "ultimo", "mismo", "cierto", "y", "o"),
            notBefore = setOf("de", "del", "muerto", "fuerte", "debil", "medio", "cardinal", "clave", "critico", "ciego", "negro", "rojo", "com", "es", "net", "org"),
        ),
        Rule("coma", ",", notAfter = setOf("en", "un", "el", "al", "del", "su", "la", "una", "y", "o"), notBefore = setOf("etilico", "profundo", "inducido")),
    )

    private val english = listOf(
        Rule("""new\s+paragraph|new\s+line|next\s+line|line\s+break""", BREAK),
        Rule("""full\s+stop""", "."),
        Rule("""question\s+mark""", "?"),
        Rule("""exclamation\s+(?:mark|point)""", "!"),
        Rule("""semicolon|semi\s+colon""", ";"),
        Rule("""dot\s+dot\s+dot|ellipsis""", "…"),
        Rule("""open\s+(?:parenthesis|bracket)""", "("),
        Rule("""close\s+(?:parenthesis|bracket)""", ")"),
        Rule("""open\s+quotes?""", "“"),
        Rule("""close\s+quotes?|end\s+quotes?|unquote""", "”"),
        Rule("period", ".", notAfter = setOf("the", "a", "this", "that", "trial", "grace", "time", "waiting", "notice", "cooling", "my", "her", "his", "their", "our", "your")),
        Rule("comma", ",", notAfter = setOf("a", "the")),
        Rule("colon", ":", notAfter = setOf("a", "the", "my", "your", "his", "her")),
    )

    private val french = listOf(
        Rule("""point\s+a\s+la\s+ligne""", ".$BREAK"),
        Rule("""a\s+la\s+ligne|nouvelle\s+ligne|nouveau\s+paragraphe|retour\s+a\s+la\s+ligne""", BREAK),
        Rule("""point\s+virgule|point-virgule""", ";"),
        Rule("""deux\s+points""", ":"),
        Rule("""point\s+d'?\s*interrogation""", "?"),
        Rule("""point\s+d'?\s*exclamation""", "!"),
        Rule("""points\s+de\s+suspension""", "…"),
        Rule("""ouvre(?:z)?\s+(?:la\s+)?parenthese""", "("),
        Rule("""ferme(?:z)?\s+(?:la\s+)?parenthese""", ")"),
        Rule("""ouvre(?:z)?\s+(?:les\s+)?guillemets""", "«"),
        Rule("""ferme(?:z)?\s+(?:les\s+)?guillemets""", "»"),
        Rule("""point\s+final""", "."),
        Rule(
            "point", ".",
            notAfter = setOf("un", "le", "au", "du", "ce", "mon", "ton", "son", "chaque", "bon", "a", "en", "quel", "dernier", "premier", "meme", "ne", "n'"),
            notBefore = setOf("de", "du", "d", "mort", "fort", "faible", "com", "fr", "org", "net", "final"),
        ),
        Rule("virgule", ","),
    )

    private val german = listOf(
        Rule("""neuer\s+absatz|neue\s+zeile|absatz|zeilenumbruch""", BREAK),
        Rule("""doppelpunkt""", ":"),
        Rule("""semikolon|strichpunkt""", ";"),
        Rule("""fragezeichen""", "?"),
        Rule("""ausrufezeichen""", "!"),
        Rule("""klammer\s+auf""", "("),
        Rule("""klammer\s+zu""", ")"),
        Rule("""anfuhrungszeichen\s+(?:auf|anfang|unten)""", "„"),
        Rule("""anfuhrungszeichen\s+(?:zu|ende|oben)""", "“"),
        Rule("punkt", ".", notAfter = setOf("ein", "einen", "einem", "der", "den", "dem", "am", "im", "um", "auf", "zum", "diesem", "diesen", "jeden", "jedem", "wichtiger", "wichtigen")),
        Rule("komma", ",", notAfter = setOf("ein", "das", "im", "ins")),
    )

    private val italian = listOf(
        Rule("""punto\s+e\s+a\s+capo|punto\s+a\s+capo""", ".$BREAK"),
        Rule("""a\s+capo|nuova\s+riga|nuovo\s+paragrafo""", BREAK),
        Rule("""punto\s+e\s+virgola""", ";"),
        Rule("""due\s+punti""", ":"),
        Rule("""punto\s+(?:interrogativo|di\s+domanda)""", "?"),
        Rule("""punto\s+esclamativo""", "!"),
        Rule("""puntini\s+(?:di\s+sospensione|sospensivi)""", "…"),
        Rule("""apri\s+(?:la\s+)?parentesi""", "("),
        Rule("""chiudi\s+(?:la\s+)?parentesi""", ")"),
        Rule("""apri\s+(?:le\s+)?virgolette""", "«"),
        Rule("""chiudi\s+(?:le\s+)?virgolette""", "»"),
        Rule("""punto\s+finale""", "."),
        Rule(
            "punto", ".",
            notAfter = setOf("a", "in", "un", "il", "al", "del", "questo", "quel", "quello", "ogni", "mio", "tuo", "suo", "buon", "che", "primo", "ultimo", "e", "o"),
            notBefore = setOf("di", "del", "della", "morto", "forte", "debole", "medio", "it", "com"),
        ),
        Rule("virgola", ",", notAfter = setOf("una", "la")),
    )

    private val japanese = listOf(
        Rule("改行", BREAK),
        Rule("句点", "。"),
        Rule("読点", "、"),
        Rule("疑問符|はてなマーク", "？"),
        Rule("感嘆符|びっくりマーク", "！"),
    )

    private fun rules(language: AppLanguage) = when (language) {
        AppLanguage.ES -> spanish
        AppLanguage.EN -> english
        AppLanguage.FR -> french
        AppLanguage.DE -> german
        AppLanguage.IT -> italian
        AppLanguage.JA -> japanese
    }

    /** Sin acentos ni mayúsculas, con la misma longitud que [text] (para poder recortar el original). */
    private fun fold(text: String): String = buildString(text.length) {
        text.forEach { c ->
            val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).firstOrNull() ?: c
            append(base.lowercaseChar())
        }
    }

    private val wordChar = Regex("""[\p{L}\p{N}']""")

    /** Palabra (plegada) justo antes de [index] en [folded], o "" si no hay. */
    private fun wordBefore(folded: String, index: Int): String {
        var end = index
        while (end > 0 && folded[end - 1].isWhitespace()) end--
        var start = end
        while (start > 0 && wordChar.matches(folded[start - 1].toString())) start--
        return folded.substring(start, end).trimEnd('\'')
    }

    private fun wordAfter(folded: String, index: Int): String {
        var start = index
        while (start < folded.length && folded[start].isWhitespace()) start++
        var end = start
        while (end < folded.length && wordChar.matches(folded[end].toString())) end++
        return folded.substring(start, end)
    }

    private const val OPEN = '\uE000'
    private const val CLOSE = '\uE001'
    private val opening = setOf("¿", "¡", "(", "«", "“", "„")

    /**
     * [text] con la puntuación dictada convertida en signos (en [language], el idioma de la app). Con [capitalizeStart]
     * en false no se pone mayúscula a la primera palabra (es la continuación de algo ya escrito).
     */
    fun apply(text: String, language: AppLanguage, capitalizeStart: Boolean = true): String {
        if (text.isBlank()) return text
        var out = text.replace(OPEN, ' ').replace(CLOSE, ' ')
        val japanese = language == AppLanguage.JA
        val boundaryStart = if (japanese) "" else """(?<![\p{L}\p{N}])"""
        val boundaryEnd = if (japanese) "" else """(?![\p{L}\p{N}])"""
        for (rule in rules(language)) {
            val regex = Regex(boundaryStart + "(?:" + rule.pattern + ")" + boundaryEnd)
            val folded = fold(out)
            val matches = regex.findAll(folded).filter { m ->
                (rule.notAfter.isEmpty() || wordBefore(folded, m.range.first) !in rule.notAfter) &&
                    (rule.notBefore.isEmpty() || wordAfter(folded, m.range.last + 1) !in rule.notBefore)
            }.toList()
            if (matches.isEmpty()) continue
            val sb = StringBuilder(out)
            // Cada signo nuevo va entre marcas, para ajustar luego solo sus espacios (no los de «3,5» o «17:30»).
            matches.sortedByDescending { it.range.first }.forEach { m -> sb.replace(m.range.first, m.range.last + 1, "$OPEN${rule.symbol}$CLOSE") }
            out = sb.toString()
        }
        return tidy(out, language, capitalizeStart)
    }

    /** Espacios bien puestos alrededor de los signos nuevos, sin signos repetidos y con mayúscula al empezar cada frase. */
    private fun tidy(input: String, language: AppLanguage, capitalizeStart: Boolean): String {
        val japanese = language == AppLanguage.JA
        var t = Regex("""[ \t]*$OPEN([^$CLOSE]*)$CLOSE[ \t]*""").replace(input) { m ->
            val sym = m.groupValues[1]
            when {
                japanese || sym.contains('\n') -> sym
                // En alemán «“» cierra (se abre con «„»).
                sym in opening && !(language == AppLanguage.DE && sym == "“") -> " " + sym
                language == AppLanguage.FR && sym.trim() in setOf("?", "!", ":", ";", "»") -> " " + sym.trim() + " "
                else -> sym + " "
            }
        }
        // Signo dictado justo después del mismo signo puesto por el reconocedor («pan. punto» → «pan.»).
        t = t.replace(Regex("""([.,;:])(?:[ \t]*\1)+"""), "$1")
        t = t.replace(Regex("""[,;:][ \t]*\.(?!\.)"""), ".")
        t = t.replace(Regex("""\.[ \t]*,"""), ".")
        // Saltos de línea limpios y sin líneas vacías repetidas.
        t = t.replace(Regex("""[ \t]*\n[ \t]*"""), "\n").replace(Regex("""\n{3,}"""), "\n\n")
        t = t.replace(Regex("""[ \t]{2,}"""), " ")
        // Espacio sobrante tras un signo de apertura («¿ qué» → «¿qué»).
        t = t.replace(Regex("""([¿¡(«“„])[ \t]+"""), "$1")
        t = t.trim()
        // Sin signos sueltos al principio («punto comprar pan» → «comprar pan»).
        t = t.trimStart('.', ',', ';', ':', ' ', '\n')
        return capitalize(t, language, capitalizeStart)
    }

    /** Mayúscula al principio, tras «. ? ! …» seguidos de espacio y tras un salto de línea («wakeagenda.com» no cambia). */
    private fun capitalize(text: String, language: AppLanguage, capitalizeStart: Boolean): String {
        if (language == AppLanguage.JA || text.isEmpty()) return text
        val locale = Locale.forLanguageTag(language.name.lowercase())
        val sb = StringBuilder(text)
        var upperNext = capitalizeStart
        var afterStop = false
        for (i in sb.indices) {
            val c = sb[i]
            when {
                c.isLetterOrDigit() -> {
                    if (upperNext && c.isLetter()) sb.setCharAt(i, c.toString().uppercase(locale).first())
                    upperNext = false
                    afterStop = false
                }
                c == '\n' -> upperNext = true
                c == '.' || c == '?' || c == '!' || c == '…' -> afterStop = true
                c.isWhitespace() -> if (afterStop) upperNext = true
                else -> Unit
            }
        }
        return sb.toString()
    }
}
