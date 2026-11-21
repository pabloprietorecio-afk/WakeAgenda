package com.wakeagenda.app.voice

import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.ui.components.SpokenNumbers
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** Lo que se entendió de una orden de voz: sonar en el instante [at] (dentro de unos [minutes] minutos) con el texto [label] (puede ir vacío). */
data class VoiceReminder(val minutes: Int, val label: String, val at: ZonedDateTime)

/**
 * Entiende órdenes habladas del tipo «avísame en 15 minutos», «recuérdame dentro de una hora y media que saque la
 * ropa», «a las 18:30 llamar a mamá» o «mañana a las 9 dentista». Lógica pura y comprobable (sin Android).
 *
 * Idiomas: ES, EN, FR, DE, IT y JA (lo básico de cada uno). Los números pueden venir en cifras (lo normal en el
 * reconocedor de voz) o, en español, en palabras: el texto se pasa antes por SpokenNumbers.
 */
object VoiceReminderParser {

    /** Tope: 7 días. Más allá ya es cosa de la agenda, no de un aviso rápido. */
    const val MAX_MINUTES = 7 * 24 * 60

    fun parse(spoken: String, now: ZonedDateTime, language: AppLanguage): VoiceReminder? {
        if (spoken.isBlank()) return null
        // Números en palabras → cifras («veinte minutos» → «20 minutos»); «a la una» → «a las 1».
        return parseText(prepare(spoken, language), now, language)
    }

    /** Números en palabras → cifras («veinte minutos» → «20 minutos»); «a la una» → «a las 1». */
    internal fun prepare(spoken: String, language: AppLanguage): String =
        spokenClocks(
            SpokenNumbers.toDigits(spoken, language)
                .replace(Regex("""(?i)(?<![\p{L}\d])1/2\s+hora"""), "media hora")
                .replace(Regex("""(?i)(?<![\p{L}])(en|dentro\s+de)\s+(\d{1,2})\s*h(?:\s*(\d{1,2})\s*(?:min|mins|minutos?))?(?![\p{L}\d:])""")) { m ->
                    m.groupValues[1] + " " + m.groupValues[2] + " horas" + (m.groupValues[3].takeIf { it.isNotEmpty() }?.let { " y $it minutos" } ?: "")
                }
                .replace(Regex("""(?i)(?<![\p{L}\d])(\d{1,2})\s*h\s*(\d{1,2})\s*(?:min|mins|minutos?)(?![\p{L}])"""), "$1 horas y $2 minutos")
                .replace(Regex("""(?i)((?:a|de|desde|hasta|sobre|hacia|para)\s+las?\s+\d{1,2})\s+0\s+0(?![\d])"""), "$1:00")
                .replace(Regex("""(?i)((?:a|de|desde|hasta|sobre|hacia|para)\s+las?\s+\d{1,2})\s+0\s+(\d)(?![\d])"""), "$1:0$2")
                .replace(Regex("""(?i)\ba\s+la\s+una\b"""), "a las 1")
                .replace(Regex("""(?i)\bde\s+la\s+una\b"""), "de las 1")
                .replace(Regex("""(?i)\b(a|hasta)\s+la\s+una\b"""), "$1 las 1"),
        ).replace(Regex("""(?i)(?<![\p{L}\d])(?:3|tres)\s+cuartos\s+de\s+hora"""), "45 minutos")
            .replace(Regex("""(?i)(?<![\p{L}])(?:un\s+)?par\s+de\s+(horas?|minutos?)"""), "2 $1")
            .replace(Regex("""(?i)(?<![\p{L}])unos\s+(\d{1,3}\s+(?:minutos?|horas?))"""), "$1")
            .replace(Regex("""(?i)(?<![\p{L}])a\s+(?:la\s+)?(?:media\s*noche)(?![\p{L}])"""), "a las 0:00")
            .replace(Regex("""(?i)(?<![\p{L}])(?:a|al)\s+(?:el\s+)?medio\s?d[ií]a(?![\p{L}])"""), "a las 12:00")
            .replace(Regex("""(?i)(en|dentro\s+de|de)\s+hora\s+y\s+(media|cuarto)"""), "$1 1 hora y $2")

    private const val CLOCK_INTRO = """(?<![\p{L}\d])((?:a|de|desde|hasta|sobre|hacia)\s+las?)\s+"""
    private val clockYMinutes = Regex(CLOCK_INTRO + """(\d{1,2})\s+y\s+(\d{1,2})(?![\d:])""", RegexOption.IGNORE_CASE)
    private val clockMinusMinutes = Regex(CLOCK_INTRO + """(\d{1,2})\s+menos\s+(\d{1,2})(?![\d:])""", RegexOption.IGNORE_CASE)
    private val clockPlainPair = Regex(
        CLOCK_INTRO + """(\d{1,2})\s+(\d{2})(?![\d:]|\s*(?:minutos?|mins?|horas?|h\b|segundos?|euros?|€|personas?|a[nñ]os?))""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Horas dichas con los minutos sueltos, tal como llegan del reconocedor de voz una vez los números son cifras:
     * «a las 6 y 10» → «a las 6:10», «a las 8 menos 20» → «a las 7:40», «a las 22 30» → «a las 22:30».
     */
    internal fun spokenClocks(text: String): String {
        var t = text
        t = clockYMinutes.replace(t) { m ->
            val h = m.groupValues[2].toInt(); val min = m.groupValues[3].toInt()
            if (h in 0..23 && min in 1..59 && min % 5 == 0) "${m.groupValues[1]} $h:${"%02d".format(min)}" else m.value
        }
        t = clockMinusMinutes.replace(t) { m ->
            val h = m.groupValues[2].toInt(); val min = m.groupValues[3].toInt()
            if (h in 0..23 && min in 5..55 && min % 5 == 0) "${m.groupValues[1]} ${(h + 23) % 24}:${"%02d".format(60 - min)}" else m.value
        }
        t = clockPlainPair.replace(t) { m ->
            val h = m.groupValues[2].toInt(); val min = m.groupValues[3].toInt()
            if (h in 0..23 && min in 0..59) "${m.groupValues[1]} $h:${"%02d".format(min)}" else m.value
        }
        return t
    }

    private fun parseText(spoken: String, now: ZonedDateTime, language: AppLanguage): VoiceReminder? {
        // Minúsculas y sin tildes, letra a letra: así las posiciones coinciden con el texto original (para la etiqueta).
        val norm = normalize(spoken)
        val removed = ArrayList<IntRange>()

        val rel = relative(norm, removed)
        val at = if (rel != null) now.plusMinutes(rel.toLong()) else absolute(norm, now, removed, language) ?: return null
        val minutes = if (rel != null) rel else ((ChronoUnit.SECONDS.between(now, at) + 30) / 60).toInt().coerceAtLeast(1)
        if (minutes !in 1..MAX_MINUTES) return null
        return VoiceReminder(minutes, label(spoken, norm, removed), at)
    }

    /** «En 15 minutos», «dentro de media hora»…: una cuenta atrás (aviso rápido), no una hora de reloj. */
    fun isCountdown(spoken: String, language: AppLanguage): Boolean =
        relative(normalize(prepare(spoken, language)), ArrayList()) != null

    /** «¿Qué puedo pedir?», «ayuda», «what can I say»…: el usuario quiere ver la lista de frases. */
    fun isHelpRequest(spoken: String): Boolean = helpWords.containsMatchIn(normalize(spoken))

    private val helpWords = Regex(
        """(que\s+(puedo|se\s+puede)\s+(pedir|decir)|que\s+sabes\s+hacer|que\s+puedes\s+hacer|como\s+funcion[ao]\s+(esto|la\s+app|wakeagenda)|para\s+que\s+sirves|^\s*ayuda|what\s+can\s+i\s+(say|ask)|^\s*help|""" +
            """que\s+(puis|peux)[- ]je\s+(dire|demander)|^\s*aide|was\s+kann\s+ich\s+(sagen|fragen)|^\s*hilfe|""" +
            """cosa\s+posso\s+(dire|chiedere)|^\s*aiuto|何(が|を)(言|い)え|ヘルプ)""",
    )

    // ---------- Normalización ----------

    internal fun normalize(text: String): String = buildString(text.length) {
        for (c in text) {
            // Solo se quitan las tildes del alfabeto latino: en japonés «が» no puede quedarse en «か».
            val base = if (c.code < 0x0250) java.text.Normalizer.normalize(c.toString(), java.text.Normalizer.Form.NFD).firstOrNull() ?: c else c
            append(base.lowercaseChar())
        }
    }

    // ---------- «dentro de N minutos» ----------

    private const val NUM = """(\d+(?:[.,]\d+)?|un|una|uno|a|an|one|une|ein|eine|einer|einen|einem)"""
    private const val HOUR = """(?:horas?|hours?|heures?|stunden?|ore|ora|時間)(?![\p{L}])"""
    private const val MIN = """(?:minutos?|minutes?|minuten|minuti|minuto|mins?)(?![\p{L}])|分"""
    private const val HALF_AFTER = """(?:\s*(?:y\s+media|and\s+a\s+half|et\s+demie|e\s+mezz[ao]|einhalb|半))?"""
    private const val QUARTER_AFTER = """(?:\s*(?:y\s+cuarto|e\s+un\s+quarto|et\s+quart))?"""
    private const val PREP = """(?:(?:en|dentro\s+de|de\s+aqui\s+a|in|within|after|dans|d'ici|innerhalb\s+von|tra|fra|entro)\s+)?"""

    private val halfHour = Regex("""(?:media\s+hora|half\s+an?\s+hour|(?:une\s+)?demi[- ]heure|(?:eine[rn]?\s+)?halbe[nr]?\s+stunde|mezz'?\s*ora|mezza\s+ora|30分)""")
    private val quarterHour = Regex("""(?:un\s+cuarto\s+de\s+hora|(?:a\s+)?quarter\s+(?:of\s+an\s+)?hour|un\s+quart\s+d'heure|(?:eine[rn]?\s+)?viertelstunde|un\s+quarto\s+d'ora)""")
    private val hoursPart = Regex("""$NUM\s*$HOUR$HALF_AFTER$QUARTER_AFTER""")
    private val minutesPart = Regex("""$NUM\s*(?:$MIN)""")
    private val prepBefore = Regex("""(?:en|dentro\s+de|de\s+aqui\s+a|in|within|after|dans|d'ici|innerhalb\s+von|tra|fra|entro)\s+$""")
    private val clockBefore = Regex("""(?:(?:a\s+las?|sobre\s+las?|hacia\s+las?|para\s+las?|at|um|alle|vers|gegen)\s+|[:時]\s*)$""")
    private val joiner = Regex("""^\s*(?:y|and|et|und|e|,)?\s*""")
    private val japaneseAfter = Regex("""^\s*(?:後|あと|で)""")

    private fun relative(norm: String, removed: MutableList<IntRange>): Int? {
        var total = 0
        var start = -1
        var end = -1

        fun take(range: IntRange, value: Int) {
            total += value
            if (start < 0 || range.first < start) start = range.first
            if (range.last + 1 > end) end = range.last + 1
        }

        // Primero las fórmulas fijas («media hora», «un cuarto de hora»).
        halfHour.find(norm)?.let { take(it.range, 30) }
        if (start < 0) quarterHour.find(norm)?.let { take(it.range, 15) }

        if (start < 0) {
            val h = hoursPart.find(norm)?.takeIf { it.isWord(norm) }
            val m = minutesPart.find(norm, h?.range?.last?.plus(1) ?: 0)?.takeIf { it.isWord(norm) }
                ?: if (h == null) minutesPart.find(norm)?.takeIf { it.isWord(norm) } else null
            if (h != null) {
                val hours = number(h.groupValues[1]) ?: return null
                var mins = Math.round(hours * 60).toInt()
                val tail = h.value
                if (Regex("""(media|half|demie|mezz|einhalb|半)""").containsMatchIn(tail)) mins += 30
                if (Regex("""(cuarto|quarto|quart)""").containsMatchIn(tail)) mins += 15
                take(h.range, mins)
            }
            // Los minutos solo cuentan si van justo después de las horas («1 hora y 20 minutos») o solos.
            if (m != null && (h == null || joiner.find(norm.substring(h.range.last + 1, m.range.first))?.value?.length == m.range.first - h.range.last - 1)) {
                val mins = number(m.groupValues[1]) ?: return null
                take(m.range, Math.round(mins).toInt())
            }
        }
        if (start < 0 || total <= 0) return null
        // «a las 18 horas» o «18時30分» son horas de reloj, no cuentas atrás: eso lo resuelve [absolute].
        if (clockBefore.containsMatchIn(norm.substring(0, start))) return null

        // Se borra también la preposición de delante («en», «dentro de», «in»…) y el «後» japonés de detrás.
        prepBefore.find(norm.substring(0, start))?.let { start = it.range.first }
        japaneseAfter.find(norm.substring(end))?.let { end += it.value.length }
        removed += start until end
        return total
    }

    /** Que el número no sea el final de otra palabra («a» dentro de «para»). */
    private fun MatchResult.isWord(text: String): Boolean {
        val i = range.first
        return i == 0 || !text[i - 1].isLetterOrDigit() || text[i].isDigit()
    }

    private fun number(token: String): Double? = when (token) {
        "un", "una", "uno", "a", "an", "one", "une", "ein", "eine", "einer", "einen", "einem" -> 1.0
        else -> token.replace(',', '.').toDoubleOrNull()
    }

    // ---------- «a las 18:30», «mañana a las 9» ----------

    private val tomorrow = Regex("""(?<![\p{L}])(?:pasado\s+manana|manana|tomorrow|apres[- ]demain|demain|ubermorgen|morgen|dopodomani|domani|明後日|明日)(?![\p{L}])""")
    private val atTime = Regex(
        """(?:(?:a\s+las?|sobre\s+las?|hacia\s+las?|para\s+las?|de\s+las|at|vers|um|gegen|alle|all'|delle|verso\s+le)\s+)?""" +
            """(\d{1,2})(?:\s*(?::|\.(?=\d)|h(?![\p{L}])|horas?(?![\p{L}])|heures?|uhr|時)\s*(\d{2})?)?\s*""" +
            """(y\s+media|y\s+cuarto|menos\s+cuarto|e\s+mezz[ao]|e\s+un\s+quarto|et\s+demie|et\s+quart|半)?\s*(?:分)?\s*""" +
            """(de\s+la\s+manana|de\s+la\s+madrugada|de\s+la\s+tarde|de\s+la\s+noche|del\s+mediodia|a\.?\s*m\.?(?![\p{L}])|p\.?\s*m\.?(?![\p{L}])|in\s+the\s+morning|in\s+the\s+evening|in\s+the\s+afternoon|du\s+matin|du\s+soir|de\s+l'apres-midi|morgens|abends|nachmittags|di\s+mattina|di\s+sera|del\s+pomeriggio|午前|午後)?""",
    )
    private val timeIntro = Regex("""(?:a\s+las?|sobre\s+las?|hacia\s+las?|para\s+las?|de\s+las|at|delle|vers|um|gegen|alle|all'|verso\s+le)\s+$""")
    private val japanesePrefix = Regex("""(午前|午後)\s*$""")

    /** Una hora de reloj encontrada en el texto: hora y minuto (ya con mañana/tarde aplicados) y dónde estaba. */
    internal data class Clock(val hour: Int, val minute: Int, val am: Boolean, val pm: Boolean, val start: Int, val end: Int)

    /** «hasta las 11», «to 11», «bis 11»…: lo que une las dos horas de un intervalo («de 10 a 11»). */
    internal val rangeJoin = Regex("""^\s*(?:a\s+las?|a|hasta\s+las?|hasta|to|till|until|-|–|bis|alle|al|a|à|から|〜|~)\s*(?=\d)""")

    /**
     * Primera hora de reloj desde [from]. Hace falta que lo sea de verdad: con introducción («a las 7», «at 7»), con
     * minutos («18:30»), con «uhr/heures/時», con «de la tarde/pm» o como inicio de un intervalo («de 10 a 11»). Un
     * número suelto («llamar a 3 amigos») no es una hora.
     */
    internal fun findClock(norm: String, from: Int = 0, bare: Boolean = false): Clock? {
        val match = atTime.findAll(norm, from).firstOrNull { m ->
            if (!m.isWord(norm)) return@firstOrNull false
            if (bare && m.range.first == from) return@firstOrNull true
            val hasIntro = m.value.trimStart().let { v -> !v.first().isDigit() }
            val hasMinutes = m.groups[2] != null
            val hasUnit = Regex("""\d\s*(h(?![\p{L}])|horas?(?![\p{L}])|heures?|uhr|時)""").containsMatchIn(m.value)
            val hasPeriod = !m.groups[4]?.value.isNullOrBlank() || japanesePrefix.containsMatchIn(norm.substring(0, m.range.first))
            val opensRange = rangeIntro.containsMatchIn(norm.substring(0, m.range.first)) && rangeJoin.containsMatchIn(norm.substring(m.range.last + 1))
            hasIntro || hasMinutes || hasUnit || hasPeriod || opensRange
        } ?: return null

        var hour = match.groupValues[1].toInt()
        var minute = match.groupValues[2].toIntOrNull() ?: 0
        if (hour > 23 || minute > 59) return null
        when {
            match.groupValues[3].contains("media") || match.groupValues[3].contains("mezz") ||
                match.groupValues[3].contains("demie") || match.groupValues[3] == "半" -> minute = 30
            match.groupValues[3].contains("menos") -> { minute = 45; hour = (hour + 23) % 24 }
            match.groupValues[3].contains("cuarto") || match.groupValues[3].contains("quart") -> minute = 15
        }
        val period = match.groupValues[4] +
            (japanesePrefix.find(norm.substring(0, match.range.first))?.value ?: "")
        val pm = Regex("""(tarde|noche|p\.?\s*m|evening|afternoon|soir|apres-midi|abends|nachmittags|sera|pomeriggio|午後)""").containsMatchIn(period)
        val am = Regex("""(manana|madrugada|a\.?\s*m|morning|matin|morgens|mattina|午前)""").containsMatchIn(period)
        val noon = period.contains("mediodia")
        if (pm && hour < 12) hour += 12
        if (am && hour == 12) hour = 0
        if (noon && hour < 12 && hour != 0) hour = if (hour <= 4) hour + 12 else hour
        // «esta tarde a las 2 y media», «por la noche a las 10»: la franja dicha fuera de la hora también vale.
        var dayPartPm = false
        if (!pm && !am && !noon) {
            when {
                afternoonHint.containsMatchIn(norm) && hour in 1..11 -> { hour += 12; dayPartPm = true }
                nightHint.containsMatchIn(norm) && hour in 6..11 -> { hour += 12; dayPartPm = true }
                nightHint.containsMatchIn(norm) && hour == 12 -> { hour = 0; dayPartPm = true }
            }
        }

        var start = match.range.first
        var end = match.range.last + 1
        // El «分» o el espacio final no cuentan; sí el «a las», «de», «午後» de delante.
        while (end > start && norm[end - 1].isWhitespace()) end--
        japanesePrefix.find(norm.substring(0, start))?.let { start = it.range.first }
        timeIntro.find(norm.substring(0, start))?.let { start = it.range.first }
        if (start == match.range.first) rangeIntro.find(norm.substring(0, start))?.let { start = it.range.first }
        // Francés «à 10h» (sin tilde queda «a 10h»): la «a» solo se borra cuando la hora lleva «h/heures».
        if (start == match.range.first && Regex("""\d\s*(h(?![\p{L}])|heures?)""").containsMatchIn(match.value)) {
            Regex("""(?:^|\s)a\s+$""").find(norm.substring(0, start))?.let { start = it.range.first }
        }
        return Clock(hour, minute, am || noon, pm || noon || dayPartPm, start, end)
    }

    private val afternoonHint = Regex("""(?:esta|por\s+la|de\s+la)\s+tarde|(?:ce|this)\s+apres-midi|this\s+afternoon""")
    private val nightHint = Regex("""(?:esta|por\s+la|de\s+la)\s+noche|ce\s+soir|tonight|this\s+evening""")

    private val rangeIntro = Regex("""(?:^|\s)(?:(?:de|desde)(?:\s+las?)?|from|between|von|dalle(?:\s+ore)?|da|de)\s+$""")

    private fun absolute(norm: String, now: ZonedDateTime, removed: MutableList<IntRange>, language: AppLanguage): ZonedDateTime? {
        val clock = findClock(norm) ?: return null
        val hour = clock.hour
        val minute = clock.minute
        val am = clock.am
        val pm = clock.pm
        val start = clock.start
        val end = clock.end

        val dayMatch = tomorrow.find(norm)
        val days = when {
            dayMatch == null -> 0
            dayMatch.value.startsWith("pasado") || dayMatch.value.startsWith("apres") || dayMatch.value == "ubermorgen" ||
                dayMatch.value == "dopodomani" || dayMatch.value == "明後日" -> 2
            else -> 1
        }
        // «mañana» también es «por la mañana» en español: solo cuenta como día si no forma parte de la hora.
        val dayCounts = dayMatch != null && (dayMatch.range.first >= end || dayMatch.range.last < start) &&
            !(language == AppLanguage.ES && norm.substring(maxOf(0, dayMatch.range.first - 9), dayMatch.range.first).endsWith("de la "))
        if (dayCounts) removed += dayMatch!!.range.first..dayMatch.range.last

        val base = now.truncatedTo(ChronoUnit.MINUTES)
        val target = if (dayCounts) {
            base.plusDays(days.toLong()).withHour(hour).withMinute(minute)
        } else {
            // Sin día: la próxima vez que llegue esa hora. Si no se dijo mañana/tarde y ya pasó, se prueba +12 h
            // («a las 6» dicho a las 16:00 son las 18:00) y, si no, al día siguiente.
            val today = base.withHour(hour).withMinute(minute)
            val candidates = buildList {
                add(today)
                if (!am && !pm && hour in 1..11) add(today.plusHours(12))
                add(today.plusDays(1))
            }
            candidates.first { it.isAfter(now) }
        }
        removed += start until end
        return target
    }

    // ---------- Texto del aviso ----------

    /** Palabras de orden que no forman parte del recordatorio («avísame», «remind me»…). */
    private val commandWords = Regex(
        """(?:^|\s)(?:oye\s+|hey\s+|ok\s+)?(?:wake\s*agenda|wakeagenda)[,.:]?|""" +
            """(?:^|\s)(?:avisame|recuerdame|despiertame|ponme|pon|programa|crea|anade|""" +
            """remind\s+me|tell\s+me|alert\s+me|wake\s+me(?:\s+up)?|set|create|add|""" +
            """rappelle[- ]moi|previens[- ]moi|reveille[- ]moi|mets|""" +
            """erinnere\s+mich|weck\s+mich|stell|""" +
            """ricordami|avvisami|svegliami|metti|imposta)(?=\s|$|[,.])|""" +
            """(?:^|\s)(?:una?\s+|an?\s+|the\s+|un\s+|une\s+|einen?\s+)?(?:alarma|aviso|recordatorio|temporizador|alarm|reminder|timer|alarme|rappel|minuteur|wecker|erinnerung|sveglia|promemoria)(?=\s|$|[,.])|""" +
            """(?:お知らせ|教えて|リマインド|して|ください)""",
    )
    private val leadingFillers = Regex(
        """^(?:\s|[,.;:])*(?:(?:para|que|de|a|por|sobre|to|that|for|about|of|pour|de|que|an|dass|zu|fur|di|che|per|su)(?:\s+|$)|[,.;:]\s*|[にはをの]\s*|まで\s*|から\s*)*""",
    )

    internal fun label(original: String, norm: String, removed: List<IntRange>, extraCommands: Regex? = null): String {
        val keep = BooleanArray(original.length) { true }
        removed.forEach { r -> for (i in r) if (i in keep.indices) keep[i] = false }
        commandWords.findAll(norm).forEach { m -> for (i in m.range) keep[i] = false }
        extraCommands?.findAll(norm)?.forEach { m -> for (i in m.range) keep[i] = false }
        val text = buildString { original.forEachIndexed { i, c -> append(if (keep[i]) c else ' ') } }
            .replace(Regex("""\s+"""), " ").trim()
        val normText = normalize(text)
        // Se quitan los conectores sueltos del principio («para», «que», «to»…) y la puntuación sobrante.
        var cut = leadingFillers.find(normText)?.value?.length ?: 0
        var result = text.substring(cut).trim().trimEnd('.', ',', ';', ':', '!', '?', '。').trim()
        // Repetimos por si quedaban dos conectores («para que»).
        repeat(2) {
            cut = leadingFillers.find(normalize(result))?.value?.length ?: 0
            result = result.substring(cut).trim()
        }
        if (result.length < 2 || result.none { it.isLetter() }) return ""
        return result.replaceFirstChar { it.uppercase() }
    }
}
