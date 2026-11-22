package com.wakeagenda.app.voice

import com.wakeagenda.app.domain.model.ALL_DAY_START_HOUR
import com.wakeagenda.app.domain.model.EventRange
import com.wakeagenda.app.i18n.AppLanguage
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** Evento entendido de una frase: título, lugar (puede ir vacío) y cuándo (con hora o de todo el día). */
data class VoiceEvent(val title: String, val location: String, val range: EventRange)

/**
 * Entiende órdenes habladas para la agenda: «apunta el viernes a las 10 reunión con Luis en la oficina», «cita con
 * el dentista el 3 de diciembre de 17 a 18», «mañana todo el día excursión». Lógica pura y comprobable.
 *
 * Reutiliza el lector de horas de [VoiceReminderParser] y añade días de la semana, fechas, intervalos («de 10 a 11»),
 * «todo el día» y el lugar («en el bar Pepe»). Sin hora, el evento es de todo el día; sin fin, dura una hora.
 */
object VoiceEventParser {

    /** Duración de un evento cuando no se dice el fin. */
    private const val DEFAULT_MINUTES = 60L

    // ---------- ¿Es un evento? ----------

    /** Verbos de «apuntar en la agenda»: deciden que es un evento y no forman parte del título. */
    private val eventVerbs = Regex(
        """(?:^|\s)(?:apunta(?:me)?|anota(?:me)?|agenda(?:me)?|guarda|""" +
            """(?:crea|anade|pon|ponme|mete)\s+(?:un\s+|una\s+)?(?:evento|cita)(?:\s+en\s+(?:la|mi)\s+agenda)?|""" +
            """(?:en\s+(?:la|mi)\s+(?:agenda|calendario))|""" +
            """(?:add|create|schedule|put|note)(?:\s+(?:an?\s+)?(?:event|appointment))?(?:\s+(?:in|to)\s+(?:my|the)\s+calendar)?|(?:in|to)\s+my\s+calendar|""" +
            """note|notez|ajoute(?:\s+(?:un\s+)?(?:evenement|rendez-vous))?|(?:dans\s+(?:mon|l')\s*agenda)|""" +
            """trag(?:e)?\s+(?:einen\s+termin\s+)?ein|notiere|(?:in\s+(?:meinen|den)\s+kalender)|""" +
            """segna(?:mi)?|annota(?:mi)?|aggiungi(?:\s+(?:un\s+)?(?:evento|appuntamento))?|(?:in\s+agenda|nel\s+calendario))(?=\s|$|[,.])|""" +
            """(?:を)?(?:予定に)?(?:入れて|追加して|登録して)""",
    )

    /** Palabras de cita o reunión: también deciden que es un evento, pero se quedan en el título. */
    private val eventNouns = Regex(
        """(?<![\p{L}])(?:evento|cita|reunion|quedada|cumpleanos|boda|cena\s+con|comida\s+con|""" +
            """event|appointment|meeting|birthday|wedding|""" +
            """evenement|rendez-vous|reunion|anniversaire|mariage|""" +
            """termin|besprechung|geburtstag|hochzeit|""" +
            """appuntamento|riunione|compleanno|matrimonio)(?![\p{L}])|予定|会議""",
    )

    /** «Avísame», «recuérdame», «remind me»…: piden un aviso rápido aunque se hable de una cita. */
    private val reminderVerbs = Regex(
        """(?<![\p{L}])(?:avisame|recuerdame|despiertame|remind\s+me|alert\s+me|wake\s+me|rappelle[- ]moi|previens[- ]moi|""" +
            """erinnere\s+mich|weck\s+mich|ricordami|avvisami|svegliami)(?![\p{L}])|教えて|お知らせ""",
    )

    /**
     * Si la frase pide algo de la agenda y no un aviso rápido:
     * - «apunta», «anota», «añade un evento»… → evento siempre;
     * - «avísame», «recuérdame»… → aviso, salvo que diga un día de la semana o una fecha (un aviso solo llega a «mañana»);
     * - si no, evento cuando habla de una cita o reunión, o da un día de la semana o una fecha.
     */
    fun wantsEvent(spoken: String, now: ZonedDateTime, language: AppLanguage): Boolean {
        val norm = VoiceReminderParser.normalize(VoiceReminderParser.prepare(spoken, language))
        if (eventVerbs.containsMatchIn(norm)) return true
        // «Ponme un aviso dentro de cuatro horas llamar al médico»: una cuenta atrás es un aviso, aunque se nombre una cita.
        if (VoiceReminderParser.isCountdown(spoken, language)) return false
        val explicitDate = findDate(norm, now.toLocalDate(), language)?.kind == DateKind.EXPLICIT
        if (reminderVerbs.containsMatchIn(norm)) return explicitDate
        return explicitDate || eventNouns.containsMatchIn(norm) || allDay.containsMatchIn(norm) || hasTimeRange(norm)
    }

    /**
     * Si la frase dice cuándo: un día («mañana», «el viernes», «el 3 de diciembre»), una hora («a las 5»), «todo el
     * día» o una cuenta atrás («en 20 minutos»). Sin nada de eso no puede ir a la agenda: va a notas.
     */
    fun mentionsWhen(spoken: String, now: ZonedDateTime, language: AppLanguage): Boolean {
        val norm = VoiceReminderParser.normalize(VoiceReminderParser.prepare(spoken, language))
        return findDate(norm, now.toLocalDate(), language) != null ||
            VoiceReminderParser.findClock(norm) != null ||
            allDay.containsMatchIn(norm) ||
            VoiceReminderParser.isCountdown(spoken, language)
    }

    /** «de 17 a 19», «de las 10 a las 12»: un intervalo de horas solo tiene sentido en un evento. */
    private fun hasTimeRange(norm: String): Boolean {
        val first = VoiceReminderParser.findClock(norm) ?: return false
        val join = VoiceReminderParser.rangeJoin.find(norm.substring(first.end)) ?: return false
        val second = VoiceReminderParser.findClock(norm, first.end + join.value.length, bare = true)
        return second != null && second.start <= first.end + join.value.length + 6
    }

    private val imperativeAgenda = Regex("""(?:^|\s)(?:apunta|anota|guarda|anade|crea|mete)(?:me|lo)?(?=\s|$)|^\s*agenda(?:me|lo)?(?=\s|$)""")
    private val questionStart = Regex(
        """^\s*(?:por\s+que|a\s+que|en\s+que|de\s+que|para\s+que|que|cual(?:es)?|cuando|como|donde|quien(?:es)?|cuant[oa]s?)(?![\p{L}])""",
    )

    /** «¿Qué día cae Pascua?», «¿cuándo es el eclipse?»: una pregunta, no algo que apuntar (salvo que diga «apunta», «avísame»…). */
    fun isQuestion(spoken: String): Boolean {
        val norm = VoiceReminderParser.normalize(spoken.replace('¿', ' ')).trim()
        return questionStart.containsMatchIn(norm) && !imperativeAgenda.containsMatchIn(norm) && !reminderVerbs.containsMatchIn(norm)
    }

    // ---------- Lectura ----------

    fun parse(spoken: String, now: ZonedDateTime, language: AppLanguage): VoiceEvent? {
        if (spoken.isBlank()) return null
        val text = VoiceReminderParser.prepare(spoken, language)
        val norm = VoiceReminderParser.normalize(text)
        val removed = ArrayList<IntRange>()
        val today = now.toLocalDate()

        // «Todo el día»
        val allDayMatch = allDay.find(norm)
        allDayMatch?.let { removed += it.range }

        // Día
        val date = findDate(norm, today, language)
        date?.let { removed += it.start until it.end }

        // Hora (o intervalo «de 10 a 11»). «En 2 horas» también vale como inicio («apunta en 2 horas llamar…»).
        val first = if (allDayMatch == null) VoiceReminderParser.findClock(norm) else null
        var startTime: LocalTime? = null
        var endTime: LocalTime? = null
        if (first != null) {
            removed += first.start until first.end
            var h = first.hour
            val join = VoiceReminderParser.rangeJoin.find(norm.substring(first.end))
            val second = join?.let { VoiceReminderParser.findClock(norm, first.end + it.value.length, bare = true) }
                ?.takeIf { it.start <= first.end + join.value.length + 6 }
            if (second != null) {
                removed += first.end until second.end
                var h2 = second.hour
                // «de 5 a 7 de la tarde»: la tarde vale para las dos horas.
                if (second.pm && !first.am && !first.pm && h < 12 && h + 12 <= h2) h += 12
                // «de 10 a 2»: si el fin queda antes, es por la tarde.
                if (!second.am && !second.pm && h2 < h && h2 + 12 > h) h2 += 12
                endTime = LocalTime.of(h2 % 24, second.minute)
            }
            // Con un día distinto de hoy, «a las 5» casi siempre es por la tarde (nadie apunta citas a las 5 de la mañana).
            if (!first.am && !first.pm && h in 1..6 && (date != null || second == null)) h += 12
            // «cena con Pedro a las 8 y media»: una cena a las 8 es por la noche.
            else if (!first.am && !first.pm && h in 7..11 && dinner.containsMatchIn(norm)) h += 12
            startTime = LocalTime.of(h % 24, first.minute)
            if (endTime != null && endTime!!.isBefore(startTime) && !second!!.am && !second.pm) endTime = endTime!!.plusHours(12)
        }

        if (date == null && startTime == null && allDayMatch == null) return null

        // Sin día: hoy si la hora aún no ha pasado; si no, mañana.
        val day = date?.date ?: when {
            startTime == null -> today
            startTime!!.isAfter(now.toLocalTime()) -> today
            else -> today.plusDays(1)
        }

        val range = if (startTime == null) {
            EventRange(day.atTime(ALL_DAY_START_HOUR, 0), day.atTime(ALL_DAY_START_HOUR + 1, 0), allDay = true)
        } else {
            val start = day.atTime(startTime)
            var end = endTime?.let { day.atTime(it) } ?: start.plusMinutes(DEFAULT_MINUTES)
            if (!end.isAfter(start)) end = end.plusDays(1)
            EventRange(start, end, allDay = false)
        }

        val label = VoiceReminderParser.label(text, norm, removed, eventVerbs)
        val (title, location) = splitLocation(label)
        return VoiceEvent(title, location, range)
    }

    // ---------- Días ----------

    internal enum class DateKind { RELATIVE, EXPLICIT }
    internal data class FoundDate(val date: LocalDate, val start: Int, val end: Int, val kind: DateKind)

    private val dinner = Regex("""(?<![\p{L}])(?:cena|cenar|cenamos|cenita)(?![\p{L}])""")

    private val allDay = Regex("""(?:(?:durante\s+)?todo\s+el\s+dia|all\s+day|toute\s+la\s+journee|(?:den\s+)?ganzen\s+tag|ganztagig|tutto\s+il\s+giorno|tutta\s+la\s+giornata|終日|一日中)""")

    private val relativeDays = Regex(
        """(?<![\p{L}])(?:pasado\s+manana|manana|hoy|esta\s+tarde|esta\s+noche|tomorrow|today|tonight|""" +
            """apres[- ]demain|demain|aujourd'hui|ce\s+soir|ubermorgen|morgen|heute(?:\s+abend)?|dopodomani|domani|oggi|stasera)(?![\p{L}])|明後日|明日|今日|今夜""",
    )

    private val weekdays: Map<String, DayOfWeek> = buildMap {
        fun put(day: DayOfWeek, vararg names: String) = names.forEach { put(it, day) }
        put(DayOfWeek.MONDAY, "lunes", "monday", "lundi", "montag", "lunedi")
        put(DayOfWeek.TUESDAY, "martes", "tuesday", "mardi", "dienstag", "martedi")
        put(DayOfWeek.WEDNESDAY, "miercoles", "wednesday", "mercredi", "mittwoch", "mercoledi")
        put(DayOfWeek.THURSDAY, "jueves", "thursday", "jeudi", "donnerstag", "giovedi")
        put(DayOfWeek.FRIDAY, "viernes", "friday", "vendredi", "freitag", "venerdi")
        put(DayOfWeek.SATURDAY, "sabado", "saturday", "samedi", "samstag", "sabato")
        put(DayOfWeek.SUNDAY, "domingo", "sunday", "dimanche", "sonntag", "domenica")
    }
    private val japaneseWeekdays = mapOf(
        '月' to DayOfWeek.MONDAY, '火' to DayOfWeek.TUESDAY, '水' to DayOfWeek.WEDNESDAY, '木' to DayOfWeek.THURSDAY,
        '金' to DayOfWeek.FRIDAY, '土' to DayOfWeek.SATURDAY, '日' to DayOfWeek.SUNDAY,
    )

    private val months: Map<String, Int> = buildMap {
        listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
            .forEachIndexed { i, m -> put(m, i + 1) }
        put("setiembre", 9)
        listOf("january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december")
            .forEachIndexed { i, m -> put(m, i + 1) }
        listOf("janvier", "fevrier", "mars", "avril", "mai", "juin", "juillet", "aout", "septembre", "octobre", "novembre", "decembre")
            .forEachIndexed { i, m -> put(m, i + 1) }
        listOf("januar", "februar", "marz", "april", "mai", "juni", "juli", "august", "september", "oktober", "november", "dezember")
            .forEachIndexed { i, m -> put(m, i + 1) }
        listOf("gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio", "agosto", "settembre", "ottobre", "novembre", "dicembre")
            .forEachIndexed { i, m -> put(m, i + 1) }
    }

    private val weekdayAlt = weekdays.keys.joinToString("|")
    private val monthAlt = months.keys.sortedByDescending { it.length }.joinToString("|")

    private val weekdayRegex = Regex(
        """(?<![\p{L}])(?:(?:el|este|on|this|le|ce|am|il|questo|diesen)\s+)?(?:(?:proximo|next|prochain|nachsten|kommenden|prossimo)\s+)?($weekdayAlt)(?:\s+(?:que\s+viene|proximo|prochain|prossimo))?(?![\p{L}])""",
    )
    /** «dentro de 2 semanas», «en 3 días», «en un mes», «in 2 weeks», «dans 3 jours», «in 2 Wochen», «tra 2 settimane». */
    private val offsetDate = Regex(
        """(?<![\p{L}])(?:dentro\s+de|en|in|dans|d'ici|tra|fra)\s+(\d{1,2}|un|una|uno|a|an|one|une|ein|einer|einem|einen)\s+""" +
            """(dias?|semanas?|meses|mes|days?|weeks?|months?|jours?|semaines?|mois|tagen?|wochen?|monaten?|monat|giorni|giorno|settimane?|mesi|mese)(?![\p{L}])""",
    )
    /** «dentro de 2 jueves»: el segundo jueves que llega. */
    private val nthWeekday = Regex("""(?<![\p{L}])dentro\s+de\s+(\d)\s+($weekdayAlt)s?(?![\p{L}])""")
    /** «el jueves de la semana que viene»: el de la semana siguiente (de lunes a domingo), aunque mañana sea jueves. */
    private val weekdayNextWeek = Regex(
        """(?<![\p{L}])(?:(?:el|este|le|il|am|on)\s+)?($weekdayAlt)\s+(?:de\s+la\s+(?:semana\s+que\s+viene|proxima\s+semana|semana\s+proxima)|""" +
            """de\s+la\s+semaine\s+prochaine|della\s+(?:prossima\s+settimana|settimana\s+prossima)|der\s+nachsten\s+woche|(?:of\s+)?next\s+week)(?![\p{L}])""",
    )
    private val japaneseWeekday = Regex("""(来週の)?([月火水木金土日])曜日?""")

    /** «el 3 de diciembre (de 2027)», «3 dicembre», «le 3 décembre», «am 3. Dezember», «December 3rd», «the 3rd of December». */
    private val dayMonth = Regex(
        """(?<![\p{L}\d])(?:(?:el|le|il|l'|am|the|on)\s+)?(\d{1,2})(?:st|nd|rd|th|er|\.|º|°)?\s+(?:de\s+|of\s+)?($monthAlt)(?:\s+(?:de\s+|del\s+)?(\d{4}))?(?![\p{L}])""",
    )
    private val monthDay = Regex(
        """(?<![\p{L}])(?:on\s+)?($monthAlt)\s+(\d{1,2})(?:st|nd|rd|th)?(?:,?\s+(\d{4}))?(?![\p{L}\d])""",
    )
    /** «el 3/12», «3-12-2027» (día/mes, como se usa en Europa). */
    private val numericDate = Regex("""(?<![\d/])(?:(?:el|le|il|am|on)\s+)?(\d{1,2})[/-](\d{1,2})(?:[/-](\d{2,4}))?(?![\d/])""")
    /**
     * El día del mes suelto: «el día 26», «día 26», «el 26», «the 26th», «le 26», «il 26», «am 26.». Si va pegado a un día
     * de la semana («el jueves día 26»), se toman juntos.
     */
    private val dayOfMonth = Regex(
        """(?<![\p{L}\d])(?:(el|le|il|am|on\s+the|the)\s+)?(?:(dia|day|jour|giorno|tag)\s+)?(\d{1,2})(st|nd|rd|th|er|\.|º|°)?""" +
            """(?![\d/:]|\.\d|\s*(?:h\b|horas?|hrs?|minutos?|mins?\b|am\b|pm\b|uhr|heures?|ore\b|hours?|minutes?|%|€|euros?|personas?|people|personnes|persone))(?![\p{L}])""",
    )
    private val japaneseDate = Regex("""(?:(\d{4})年)?(\d{1,2})月(\d{1,2})日""")

    internal fun findDate(norm: String, today: LocalDate, language: AppLanguage): FoundDate? {
        val found = ArrayList<FoundDate>()

        relativeDays.findAll(norm).forEach { m ->
            // «de la mañana» es la franja, no el día.
            if (m.value == "manana" && norm.substring(maxOf(0, m.range.first - 6), m.range.first).let { it.endsWith("la ") || it.endsWith("por ") }) {
                return@forEach
            }
            val v = m.value
            val date = when {
                v.startsWith("pasado") || v.startsWith("apres") || v == "ubermorgen" || v == "dopodomani" || v == "明後日" -> today.plusDays(2)
                v == "manana" || v == "tomorrow" || v == "demain" || v == "morgen" || v == "domani" || v == "明日" -> today.plusDays(1)
                else -> today
            }
            // «esta tarde», «tonight»: hoy, pero se deja la palabra en la frase para que el lector de horas sepa que es por la tarde.
            val keepWords = v.startsWith("esta ") || v == "tonight" || v == "ce soir" || v.startsWith("heute ") || v == "stasera" || v == "今夜"
            found += FoundDate(date, m.range.first, if (keepWords) m.range.first else m.range.last + 1, DateKind.RELATIVE)
        }

        offsetDate.findAll(norm).forEach { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 1
            val unit = m.groupValues[2]
            val date = when {
                Regex("""^(?:semana|week|semaine|woche|settiman)""").containsMatchIn(unit) -> today.plusWeeks(n.toLong())
                Regex("""^(?:mes|month|mois|monat|mese|mesi)""").containsMatchIn(unit) -> today.plusMonths(n.toLong())
                else -> today.plusDays(n.toLong())
            }
            found += FoundDate(date, m.range.first, m.range.last + 1, DateKind.EXPLICIT)
        }
        nthWeekday.findAll(norm).forEach { m ->
            val day = weekdays[m.groupValues[2]] ?: return@forEach
            val n = m.groupValues[1].toInt().coerceIn(1, 9)
            var date = today
            do date = date.plusDays(1) while (date.dayOfWeek != day)
            found += FoundDate(date.plusWeeks(n - 1L), m.range.first, m.range.last + 1, DateKind.EXPLICIT)
        }
        weekdayNextWeek.findAll(norm).forEach { m ->
            val day = weekdays[m.groupValues[1]] ?: return@forEach
            val monday = today.with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.MONDAY))
            found += FoundDate(monday.plusDays(day.value - 1L), m.range.first, m.range.last + 1, DateKind.EXPLICIT)
        }
        val spans = found.toList()

        weekdayRegex.findAll(norm).forEach { m ->
            if (spans.any { it.start <= m.range.first && m.range.last < it.end }) return@forEach
            val day = weekdays[m.groupValues[1]] ?: return@forEach
            val next = Regex("""proximo|next|prochain|nachsten|kommenden|prossimo|que\s+viene""").containsMatchIn(m.value)
            var date = today
            do date = date.plusDays(1) while (date.dayOfWeek != day)
            // «el próximo viernes» dicho un miércoles: el de esta semana para la mayoría; solo si coincide hoy se salta.
            if (next && date.isBefore(today.plusDays(2))) date = date.plusWeeks(1)
            found += FoundDate(date, m.range.first, m.range.last + 1, DateKind.EXPLICIT)
        }
        japaneseWeekday.findAll(norm).forEach { m ->
            // «日» solo cuenta como domingo con «曜»: si no, es parte de una fecha (3日).
            if (m.groupValues[2] == "日" && !m.value.contains("曜")) return@forEach
            if (!m.value.contains("曜")) return@forEach
            val day = japaneseWeekdays[m.groupValues[2][0]] ?: return@forEach
            var date = today
            do date = date.plusDays(1) while (date.dayOfWeek != day)
            if (m.groupValues[1].isNotEmpty()) date = date.plusWeeks(1)
            found += FoundDate(date, m.range.first, m.range.last + 1, DateKind.EXPLICIT)
        }

        fun dated(day: Int, month: Int, year: Int?, start: Int, end: Int) {
            val y = year?.let { if (it < 100) 2000 + it else it }
            val date = runCatching { LocalDate.of(y ?: today.year, month, day) }.getOrNull() ?: return
            // Sin año y ya pasada: la del año que viene.
            val final = if (y == null && date.isBefore(today)) date.plusYears(1) else date
            found += FoundDate(final, start, end, DateKind.EXPLICIT)
        }
        dayMonth.findAll(norm).forEach { m ->
            dated(m.groupValues[1].toInt(), months[m.groupValues[2]] ?: return@forEach, m.groupValues[3].toIntOrNull(), m.range.first, m.range.last + 1)
        }
        monthDay.findAll(norm).forEach { m ->
            dated(m.groupValues[2].toInt(), months[m.groupValues[1]] ?: return@forEach, m.groupValues[3].toIntOrNull(), m.range.first, m.range.last + 1)
        }
        numericDate.findAll(norm).forEach { m ->
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            if (b !in 1..12) return@forEach
            dated(a, b, m.groupValues[3].toIntOrNull(), m.range.first, m.range.last + 1)
        }
        japaneseDate.findAll(norm).forEach { m ->
            dated(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toIntOrNull(), m.range.first, m.range.last + 1)
        }

        // Día del mes suelto, siempre que no forme parte de una fecha ya leída («el 3 de diciembre», «3/12»).
        val dates = found.toList()
        dayOfMonth.findAll(norm).forEach { m ->
            val (article, dayWord, num, suffix) = m.destructured
            val n = num.toInt()
            if (n !in 1..31) return@forEach
            if (dates.any { it.start < m.range.last + 1 && m.range.first < it.end }) return@forEach
            val weekday = found.lastOrNull { f ->
                f.kind == DateKind.EXPLICIT && f.end <= m.range.first &&
                    norm.substring(f.end, m.range.first).trim().let { it.isEmpty() || it == "," } &&
                    weekdayRegex.matches(norm.substring(f.start, f.end))
            }
            // Hace falta algo que diga que es un día: «día», un artículo, un ordinal («26th») o ir tras el día de la
            // semana («jueves 26»). «3 clientes» no lo es.
            val marked = dayWord.isNotEmpty() || article.isNotEmpty() || (suffix.isNotEmpty() && suffix != ".")
            if (!marked && weekday == null) return@forEach
            var month = today.withDayOfMonth(1)
            var exact: LocalDate? = null
            var plain: LocalDate? = null
            var seen = 0
            repeat(14) {
                val candidate = runCatching { month.withDayOfMonth(n) }.getOrNull()
                if (candidate != null && !candidate.isBefore(today)) {
                    if (plain == null) plain = candidate
                    // «el sábado 26» dicho en noviembre: el de diciembre. Más allá de unos meses ya no se busca.
                    if (exact == null && seen < 3 && weekday != null && candidate.dayOfWeek == weekday.date.dayOfWeek) exact = candidate
                    seen++
                }
                month = month.plusMonths(1)
            }
            // Si el día de la semana no cuadra con el número, manda el número: es lo más concreto.
            val date = exact ?: plain ?: return@forEach
            if (weekday != null) {
                found.remove(weekday)
                found += FoundDate(date, weekday.start, m.range.last + 1, DateKind.EXPLICIT)
            } else {
                found += FoundDate(date, m.range.first, m.range.last + 1, DateKind.EXPLICIT)
            }
        }

        // Si hay varias, gana la más concreta (una fecha o un día de la semana antes que «mañana»), y entre iguales la primera.
        return found.sortedWith(compareBy<FoundDate>({ if (it.kind == DateKind.EXPLICIT) 0 else 1 }, { it.start })).firstOrNull()
    }

    // ---------- Lugar ----------

    /**
     * «Reunión con Luis en la oficina» → («Reunión con Luis», «La oficina»). Solo se separa si lo que sigue a «en / at
     * / à / im / al…» parece un sitio (un artículo, «calle», «casa de», un nombre en mayúscula…), para no partir
     * títulos como «pensar en algo».
     */
    private val placeIntro = Regex(
        """\s(?:en|at|in|à|au|chez|im|in\s+der|bei|beim|al|alla|allo|nel|nella|presso)\s+""" +
            """(?=(?:el|la|los|las|casa|calle|c/|avenida|avda\.?|av\.?|plaza|paseo|bar|restaurante|hospital|centro|colegio|oficina|""" +
            """the|home|work|office|""" +
            """la|le|les|l'|maison|rue|""" +
            """der|die|dem|""" +
            """il|lo|via|piazza|""" +
            """\p{Lu}|\d))""",
    )

    private fun splitLocation(label: String): Pair<String, String> {
        if (label.isBlank()) return "" to ""
        val m = placeIntro.findAll(label).lastOrNull() ?: return label to ""
        val title = label.substring(0, m.range.first).trim().trimEnd(',', '.')
        val place = label.substring(m.range.last + 1).trim().trimEnd('.', ',')
        if (title.isBlank() || place.isBlank()) return label to ""
        return title.replaceFirstChar { it.uppercase() } to place.replaceFirstChar { it.uppercase() }
    }
}
