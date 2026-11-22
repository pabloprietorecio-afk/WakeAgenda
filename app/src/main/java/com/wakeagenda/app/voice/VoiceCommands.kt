package com.wakeagenda.app.voice

import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.ui.components.SpokenNumbers
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime

/** Repetición de una alarma dictada (se traduce a RepeatMode al guardarla). */
enum class AlarmRepeat { ONCE, DAILY, WEEKDAYS, WEEKENDS, CUSTOM, EVERY }

/** Qué hacer con alarmas que ya existen. */
enum class AlarmOp { DELETE, DISABLE, ENABLE }

/** Apps de mapas que se pueden abrir por voz. */
enum class MapsApp { GOOGLE_MAPS, WAZE }

/** Órdenes de voz que no son avisos ni eventos: alarmas, radio, TV, noticias, tiempo, Trivial y mapas. */
sealed interface VoiceCommand {
    /** Alarma de verdad (con sus preguntas). [date] solo para las de una vez con día dicho («mañana», «el viernes»). */
    data class SetAlarm(
        val hour: Int,
        val minute: Int,
        val date: LocalDate?,
        val repeat: AlarmRepeat,
        /** Días (bit 0 = lunes … bit 6 = domingo), solo con [AlarmRepeat.CUSTOM]. */
        val daysMask: Int,
        val label: String,
        /** Con [AlarmRepeat.EVERY]: cada cuántos días («cada 2 días» = 2, «cada 2 semanas» = 14); [date] es el primero. */
        val everyDays: Int = 0,
    ) : VoiceCommand

    /** Borrar, desactivar o activar la alarma de [hour]:[minute] (o todas con [all]). */
    data class ChangeAlarm(val op: AlarmOp, val hour: Int?, val minute: Int?, val all: Boolean) : VoiceCommand

    /** Poner la emisora [station] (nombre exacto del catálogo) o, si es null, la última que sonó. */
    data class PlayRadio(val station: String?) : VoiceCommand
    data object StopRadio : VoiceCommand

    /** Abrir la TV y, si se dijo, poner el canal [channel] («La 1»). */
    data class WatchTv(val channel: String?) : VoiceCommand
    data object News : VoiceCommand

    /** Abrir los pódcasts y, si se dijo, buscar [query] («pon un pódcast de historia» → «historia»). */
    data class Podcast(val query: String?) : VoiceCommand
    data object StopPodcast : VoiceCommand
    data object Weather : VoiceCommand
    data object Trivia : VoiceCommand

    /** Buscar sitios cerca en el mapa («restaurante italiano»). */
    data class SearchPlaces(val query: String) : VoiceCommand
    /** Ruta hasta [destination] («la Puerta del Sol»). */
    data class Navigate(val destination: String) : VoiceCommand
    /** Ruta hasta el lugar de la próxima cita con dirección. */
    data object NavigateNextEvent : VoiceCommand
    data class OpenMapsApp(val app: MapsApp) : VoiceCommand

    /** Lo que la app no puede responder por sí misma («¿qué pelis echan hoy en la tele?»): se busca en Google. */
    data class WebSearch(val query: String) : VoiceCommand
}

/**
 * Entiende órdenes de voz para todo lo que no es un aviso rápido ni un evento: «despiértame mañana a las 7», «borra la
 * alarma de las 8», «pon la Cadena SER», «para la radio», «pon La 1», «pon las noticias», «¿qué tiempo hará?», «juega al
 * Trivial», «busca un restaurante italiano cerca», «¿cómo llego a la Puerta del Sol?», «abre Waze».
 *
 * Lógica pura y comprobable: las emisoras se reciben por parámetro ([stationNames]) para no depender de Android.
 */
object VoiceCommands {

    fun parse(spoken: String, now: ZonedDateTime, language: AppLanguage, stationNames: List<String> = emptyList()): VoiceCommand? {
        if (spoken.isBlank()) return null
        // «¿Cómo llego…?», «¡Pon la radio!»: los signos de apertura se cambian por espacios (mismas posiciones).
        val original = spoken.replace('¿', ' ').replace('¡', ' ')
        // Lo que se enseña o se manda a otra app va con cifras, como las direcciones dictadas en la agenda
        // («calle Alcalá cuarenta y cinco» → «calle Alcalá 45»).
        return when (val c = parseClean(original, now, language, stationNames)) {
            is VoiceCommand.Navigate -> c.copy(destination = SpokenNumbers.toDigits(c.destination, language))
            is VoiceCommand.SearchPlaces -> c.copy(query = SpokenNumbers.toDigits(c.query, language))
            is VoiceCommand.WebSearch -> c.copy(query = SpokenNumbers.toDigits(c.query, language))
            else -> c
        }
    }

    private fun parseClean(spoken: String, now: ZonedDateTime, language: AppLanguage, stationNames: List<String>): VoiceCommand? {
        val raw = VoiceReminderParser.normalize(spoken)
        openMaps(raw)?.let { return it }
        if (stopRadio.containsMatchIn(raw)) return VoiceCommand.StopRadio
        // Pódcasts antes que mapas, radio y noticias: «busca el pódcast de la SER» no es ni un sitio ni una emisora.
        if (stopPodcast.containsMatchIn(raw)) return VoiceCommand.StopPodcast
        podcast(spoken, raw)?.let { return it }
        navigation(spoken, raw, language)?.let { return it }
        placeSearch(spoken, raw, language)?.let { return it }
        alarmChange(spoken, now, language)?.let { return it }
        setAlarm(spoken, now, language)?.let { return it }
        // Programación de la tele («¿qué pelis echan hoy?», «¿cuándo echan Horizonte?»): la app no tiene la guía, Google sí.
        if (tvGuide.containsMatchIn(raw)) return VoiceCommand.WebSearch(cleanQuestion(spoken))
        if (news.containsMatchIn(raw)) return VoiceCommand.News
        if (weather.containsMatchIn(raw)) return VoiceCommand.Weather
        if (weatherLoose.containsMatchIn(raw) && !reminderStart.containsMatchIn(raw)) return VoiceCommand.Weather
        if (trivia.containsMatchIn(raw)) return VoiceCommand.Trivia
        tv(raw)?.let { return it }
        radio(raw, stationNames)?.let { return it }
        return null
    }

    // ---------- Mapas ----------

    private val openVerb = """(?:abre(?:me)?|abrir|lanza|open|launch|start|ouvre|ouvrir|lance|offne|oeffne|starte|apri|avvia)"""
    private val openMapsRegex = Regex(
        """$openVerb\s+(?:(?:la|el|the|l'|die|den|l)\s*)?(?:(?:aplicacion|app|application|anwendung|applicazione)\s+(?:de\s+)?)?(google\s*maps|maps|mapas|waze)(?![\p{L}])|""" +
            """(?:google\s*maps|マップ|グーグルマップ|waze)\s*(?:を)?\s*(?:開いて|起動)""",
    )

    private fun openMaps(raw: String): VoiceCommand? {
        val m = openMapsRegex.find(raw) ?: return null
        return VoiceCommand.OpenMapsApp(if (m.value.contains("waze")) MapsApp.WAZE else MapsApp.GOOGLE_MAPS)
    }

    private val nextEvent = Regex(
        """(?:proxima|siguiente)\s+(?:cita|reunion|evento)|next\s+(?:appointment|meeting|event)|""" +
            """prochain\s+(?:rendez-vous|evenement|reunion)|nachsten?\s+(?:termin|besprechung)|prossim[oa]\s+(?:appuntamento|evento|riunione)|次の予定""",
    )
    private val navigateIntro = Regex(
        """(?:^|\s)(?:como\s+(?:llego|voy|se\s+llega|puedo\s+ir|ir)|llevame|navega(?:r)?|ruta|indicaciones|direcciones|""" +
            """how\s+(?:do\s+i|can\s+i|to)\s+get|directions|navigate|take\s+me|route|""" +
            """comment\s+(?:aller|aller\s+jusqu'a|je\s+vais)|emmene-moi|itineraire|naviguer|guide-moi|""" +
            """wie\s+komme\s+ich|navigiere|bring\s+mich|route|""" +
            """come\s+(?:arrivo|si\s+arriva|vado)|portami|naviga|indicazioni)""" +
            """(?:\s+(?:hasta|a|al|a\s+la|para\s+ir\s+a|to|towards|a|au|a\s+la|vers|jusqu'a|zu|zum|zur|nach|in|a|al|alla|allo|fino\s+a|verso|per))?\s+""",
    )
    /** «Ir a la Plaza Mayor», «go to…», «aller à…»: solo al principio de la frase y sin hora (si no, es un aviso). */
    private val goTo = Regex(
        """^\s*(?:(?:quiero|vamos|vamonos|me\s+quiero)\s+)?(?:ir|vamos|ve|vete)\s+(?:hasta\s+|para\s+)?(?:a|al)\s+|""" +
            """^\s*(?:let's\s+|i\s+want\s+to\s+)?(?:go|drive|head)\s+to\s+|""" +
            """^\s*(?:aller|allons|va|je\s+veux\s+aller)\s+(?:a|au|aux|jusqu'a)\s+|""" +
            """^\s*(?:fahre?|geh(?:e)?|ich\s+will)\s+(?:nach|zu|zum|zur|in)\s+|""" +
            """^\s*(?:vai|andare|andiamo|voglio\s+andare)\s+(?:a|al|alla|allo|in)\s+""",
    )
    private val infinitive = Regex("""^[\p{L}]{3,}(?:ar|er|ir)(?![\p{L}])""")
    /** Solo si la primera palabra va en minúscula: «Trafalgar», «Aguilar» son sitios, «jugar», «llover» no. */
    private fun startsWithInfinitive(dest: String): Boolean =
        dest.firstOrNull()?.isLowerCase() == true && infinitive.containsMatchIn(VoiceReminderParser.normalize(dest))

    private val japaneseRoute = Regex("""(.+?)(?:への行き方|まで(?:の)?(?:道|ルート|案内|ナビ))""")

    private fun navigation(original: String, raw: String, language: AppLanguage): VoiceCommand? {
        goTo.find(raw)?.let { m ->
            if (nextEvent.containsMatchIn(raw)) return VoiceCommand.NavigateNextEvent
            // «Ir al médico a las 5» es un aviso, no una ruta (la hora puede venir con letras: «a las cinco de la tarde»).
            val spokenClock = VoiceReminderParser.findClock(VoiceReminderParser.normalize(VoiceReminderParser.prepare(original, language)))
            if (spokenClock == null) {
                val dest = cleanTail(original.substring(m.range.last + 1))
                // «Va a llover», «vamos a jugar al trivial», «voy a comer»: «ir a» + infinitivo es un plan, no un sitio.
                if (dest.isNotBlank() && !(language == AppLanguage.ES && startsWithInfinitive(dest))) return VoiceCommand.Navigate(dest)
            }
        }
        val intro = navigateIntro.find(raw)
        if (intro != null) {
            if (nextEvent.containsMatchIn(raw)) return VoiceCommand.NavigateNextEvent
            val dest = cleanTail(original.substring(intro.range.last + 1))
            if (dest.isNotBlank()) return VoiceCommand.Navigate(dest)
        }
        japaneseRoute.find(original.trim())?.let { m ->
            if (nextEvent.containsMatchIn(m.groupValues[1])) return VoiceCommand.NavigateNextEvent
            val dest = cleanTail(m.groupValues[1])
            if (dest.isNotBlank()) return VoiceCommand.Navigate(dest)
        }
        return null
    }

    private val searchIntro = Regex(
        """(?:^|\s)(?:buscame|busca|buscar|encuentrame|encuentra|donde\s+hay|hay\s+algun[oa]?|""" +
            """find(?:\s+me)?|search(?:\s+for)?|look\s+for|where(?:'s|\s+is)\s+(?:a|an|the\s+nearest)|""" +
            """cherche(?:-moi)?|trouve(?:-moi)?|ou\s+(?:y\s+a-t-il|trouver)|""" +
            """such(?:e)?(?:\s+mir)?|finde|wo\s+gibt\s+es|""" +
            """trovami|dove\s+(?:c'e|trovo))\s+""",
    )
    /** Italiano «cerca una pizzeria»: solo al principio, porque en español «cerca» es «cerca de aquí». */
    private val italianSearch = Regex("""^(?:cercami|cerca|trova)\s+""")
    private val japaneseSearch = Regex("""(.+?)(?:を)?(?:探して|検索して|どこ)""")

    private val nearSuffix = Regex(
        """^\s*(?:donde\s+(?:esta|hay)\s+(?:la\s+|el\s+|un\s+|una\s+)?)?([\p{L}]+(?:\s+(?:de|del|para)?\s*[\p{L}]+){0,3}?)\s+(?:mas\s+cercan[oa]s?|cercan[oa]s?|cerca(?:\s+de\s+(?:aqui|mi|casa|donde\s+estoy))?)\s*$""",
    )
    private val whereToEat = Regex("""(?:donde|en\s+que\s+sitio)\s+(?:puedo|podemos|se\s+puede|podria)\s+(comer|cenar|desayunar|merendar|tomar\s+(?:algo|un\s+cafe)|tapear)(?:\s+cerca)?""")

    private fun placeSearch(original: String, raw: String, language: AppLanguage): VoiceCommand? {
        if (language == AppLanguage.ES) {
            whereToEat.find(raw)?.let { w ->
                val query = when {
                    w.groupValues[1].startsWith("desayunar") || w.groupValues[1].startsWith("tomar") || w.groupValues[1].startsWith("merendar") -> "cafeterías"
                    w.groupValues[1] == "tapear" -> "bares de tapas"
                    else -> "restaurantes"
                }
                return VoiceCommand.SearchPlaces(query)
            }
        }
        val m = searchIntro.find(raw) ?: if (language == AppLanguage.IT) italianSearch.find(raw) else null
        if (m == null && language == AppLanguage.ES) {
            nearSuffix.find(raw.trim())?.let { n ->
                val noun = n.groupValues[1].trim()
                if (noun.isNotBlank() && !playVerb.containsMatchIn(" $noun ")) return VoiceCommand.SearchPlaces(cleanTail(noun))
            }
        }
        if (m != null) {
            val query = cleanTail(original.substring(m.range.last + 1))
            if (query.isNotBlank()) return VoiceCommand.SearchPlaces(query)
        }
        japaneseSearch.find(original.trim())?.let { j ->
            val q = cleanTail(j.groupValues[1])
            if (q.isNotBlank()) return VoiceCommand.SearchPlaces(q)
        }
        return null
    }

    /** Quita artículos del principio y signos del final («un restaurante italiano?» → «restaurante italiano»). */
    private fun cleanTail(text: String): String = text.trim()
        .trimEnd('?', '!', '.', ',', '？', '！', '。')
        .replace(Regex("""^(?:un|una|unos|unas|a|an|the|un|une|des|ein|eine|einen|einem|uno|una|un')\s+""", RegexOption.IGNORE_CASE), "")
        .trim()

    // ---------- Alarmas ----------

    private val alarmWord = """(?:alarmas?|alarms?|alarmes?|wecker|weckers|sveglie|sveglia|アラーム)"""

    /** «Despiértame», «pon una alarma»… y sus traducciones: deciden que es una alarma y no forman parte del texto. */
    private val alarmVerbs = Regex(
        """(?:^|\s)(?:(?:oye\s+)?wake\s*agenda[,.]?\s+)?(?:despiertame|levantame|(?:pon(?:me)?|programa(?:me)?|crea(?:me)?|anade|activa(?:me)?|configura(?:me)?|establece|fija(?:me)?|prepara(?:me)?|dame)\s+(?:una\s+|la\s+|el\s+)?(?:alarma|despertador)|""" +
            """(?:quiero|necesito|me\s+hace\s+falta|hazme|avisame\s+con)\s+(?:una\s+|un\s+)(?:alarma|despertador)|""" +
            """(?:que\s+me\s+(?:despiert[ae]s?|despierten|levant[ae]s?|levanten)|(?:despertar|levantar)(?:me)?|levantame|despierto|levanto)(?=\s|$|[,.])|""" +
            """wake\s+me(?:\s+up)?|(?:set|create|add|make)\s+(?:an?\s+|the\s+)?alarm|""" +
            """reveille-moi|(?:mets|programme|cree|ajoute)(?:-moi)?\s+(?:une\s+)?alarme|""" +
            """weck(?:e)?\s+mich|stell(?:e)?\s+(?:mir\s+)?(?:einen\s+)?wecker|""" +
            """svegliami|(?:metti|imposta|crea)(?:mi)?\s+(?:una\s+)?sveglia)(?=\s|$|[,.])|""" +
            """(?:^|\s)(?:alarma|despertador|alarm|alarme|wecker|sveglia)(?=\s+(?:a\s+las?|para|de|el|los|todos|cada|manana|pasado|hoy|esta|diariamente|entre|at|for|on|every|tomorrow|a|pour|le|les|tous|demain|um|fur|am|jeden|morgen|alle|per|il|ogni|domani)(?![\p{L}]))|""" +
            """起こして|アラーム(?:を)?(?:セット|かけて|設定)(?:して)?""",
    )

    private val daily = Regex("""todos\s+los\s+dias|cada\s+dia|diariamente|a\s+diario|every\s+day|daily|tous\s+les\s+jours|chaque\s+jour|jeden\s+tag|taglich|ogni\s+giorno|tutti\s+i\s+giorni|毎日""")
    private val weekdaysRx = Regex(
        """de\s+lunes\s+a\s+viernes|entre\s+semana|(?:los\s+)?(?:dias\s+)?laborables|weekdays|on\s+weekdays|monday\s+to\s+friday|""" +
            """du\s+lundi\s+au\s+vendredi|en\s+semaine|montag\s+bis\s+freitag|werktags|dal\s+lunedi\s+al\s+venerdi|(?:nei\s+)?giorni\s+feriali|平日""",
    )
    private val weekendsRx = Regex("""(?:los\s+)?fin(?:es)?\s+de\s+semana|sabados\s+y\s+domingos|(?:on\s+)?weekends?|(?:le\s+)?week-ends?|am\s+wochenende|wochenendes?|(?:nel\s+)?fine\s+settimana|週末""")
    private val recurringMarker = Regex(
        """todos\s+los|cada|los\s+(?:lunes|martes|miercoles|jueves|viernes|sabados|domingos)|every|(?:mondays|tuesdays|wednesdays|thursdays|fridays|saturdays|sundays)|""" +
            """tous\s+les|chaque|(?:montags|dienstags|mittwochs|donnerstags|freitags|samstags|sonntags)|jeden|ogni|tutti\s+i|毎週""",
    )
    private val weekdayNames: List<Pair<Regex, DayOfWeek>> = listOf(
        DayOfWeek.MONDAY to "lunes|mondays?|lundis?|montags?|lunedi|月曜",
        DayOfWeek.TUESDAY to "martes|tuesdays?|mardis?|dienstags?|martedi|火曜",
        DayOfWeek.WEDNESDAY to "miercoles|wednesdays?|mercredis?|mittwochs?|mercoledi|水曜",
        DayOfWeek.THURSDAY to "jueves|thursdays?|jeudis?|donnerstags?|giovedi|木曜",
        DayOfWeek.FRIDAY to "viernes|fridays?|vendredis?|freitags?|venerdi|金曜",
        DayOfWeek.SATURDAY to "sabados?|saturdays?|samedis?|samstags?|sabato|土曜",
        DayOfWeek.SUNDAY to "domingos?|sundays?|dimanches?|sonntags?|domenica|日曜",
    ).map { (day, names) -> Regex("""(?<![\p{L}])(?:$names)(?![\p{L}])|(?:$names)(?=日)""") to day }

    /** «cada 2 días», «días alternos», «un día sí y otro no», «cada 2 semanas», «every other day», «tous les 2 jours»… */
    private val smallNumber = """\d{1,2}|dos|tres|cuatro|cinco|two|three|four|five|other|second|deux|trois|quatre|cinq|zwei|drei|vier|funf|zweiten|dritten|due|tre|quattro|cinque"""
    private val everyN = Regex(
        """(?:cada|every|tous\s+les|toutes\s+les|alle|jeden|ogni)\s+($smallNumber)\s+""" +
            """(dias?|semanas?|days?|weeks?|jours?|semaines?|tagen?|tag|wochen?|woche|giorni|giorno|settimane?)(?![\p{L}])|""" +
            """(dias\s+alternos|un\s+dia\s+si\s+y\s+(?:otro|un\s+dia)\s+no|every\s+other\s+day|un\s+jour\s+sur\s+deux|""" +
            """a\s+giorni\s+alterni|un\s+giorno\s+si\s+e\s+(?:uno|un\s+giorno)\s+no)""",
    )

    private val startingFrom = Regex(
        """(?:a\s+partir\s+(?:del?|de\s+el)|desde\s+(?:el\s+)?|empezando\s+(?:el\s+)?|starting(?:\s+on|\s+from)?|from|""" +
            """a\s+partir\s+du|des\s+le|ab|a\s+partire\s+da(?:l|lla)?)\s*$""",
    )

    private fun everyDays(norm: String): Pair<Int, IntRange>? {
        val m = everyN.find(norm) ?: return null
        if (m.groupValues[3].isNotEmpty()) return 2 to m.range
        val n = when (val w = m.groupValues[1]) {
            "other", "second", "zweiten" -> 2
            "dos", "two", "deux", "zwei", "due" -> 2
            "tres", "three", "trois", "drei", "dritten", "tre" -> 3
            "cuatro", "four", "quatre", "vier", "quattro" -> 4
            "cinco", "five", "cinq", "funf", "cinque" -> 5
            else -> w.toIntOrNull() ?: return null
        }
        val weeks = Regex("""^(?:semana|week|semaine|woche|settiman)""").containsMatchIn(m.groupValues[2])
        val days = if (weeks) n * 7 else n
        if (days !in 2..99) return null
        return days to m.range
    }

    private fun setAlarm(spoken: String, now: ZonedDateTime, language: AppLanguage): VoiceCommand? {
        val text = VoiceReminderParser.prepare(spoken, language)
        val norm = VoiceReminderParser.normalize(text)
        if (!alarmVerbs.containsMatchIn(norm)) return null
        val removed = ArrayList<IntRange>()

        // «Despiértame en 20 minutos» (siesta): la hora sale de la cuenta atrás.
        if (VoiceReminderParser.isCountdown(spoken, language)) {
            val r = VoiceReminderParser.parse(spoken, now, language) ?: return null
            val at = r.at
            return VoiceCommand.SetAlarm(at.hour, at.minute, at.toLocalDate(), AlarmRepeat.ONCE, 0, r.label)
        }

        val clock = VoiceReminderParser.findClock(norm) ?: return null
        removed += clock.start until clock.end
        // Una alarma sin «de la tarde» es por la mañana: «despiértame a las 7» son las 7:00, no las 19:00.
        val hour = clock.hour
        val minute = clock.minute

        var repeat = AlarmRepeat.ONCE
        var mask = 0
        val every = everyDays(norm)
        when {
            every != null -> { repeat = AlarmRepeat.EVERY; removed += every.second }
            daily.containsMatchIn(norm) -> { repeat = AlarmRepeat.DAILY; daily.find(norm)?.let { removed += it.range } }
            weekdaysRx.containsMatchIn(norm) -> { repeat = AlarmRepeat.WEEKDAYS; weekdaysRx.find(norm)?.let { removed += it.range } }
            weekendsRx.containsMatchIn(norm) -> { repeat = AlarmRepeat.WEEKENDS; weekendsRx.find(norm)?.let { removed += it.range } }
            recurringMarker.containsMatchIn(norm) || weekdayNames.count { (rx, _) -> rx.containsMatchIn(norm) } >= 2 -> {
                weekdayNames.forEach { (rx, day) ->
                    rx.findAll(norm).forEach { m ->
                        mask = mask or (1 shl (day.value - 1))
                        removed += m.range
                    }
                }
                if (mask != 0) {
                    repeat = when (mask) {
                        0b1111111 -> AlarmRepeat.DAILY
                        0b0011111 -> AlarmRepeat.WEEKDAYS
                        0b1100000 -> AlarmRepeat.WEEKENDS
                        else -> AlarmRepeat.CUSTOM
                    }
                    recurringMarker.findAll(norm).forEach { removed += it.range }
                    Regex("""(?<![\p{L}])(?:el|los|las)(?![\p{L}])""").findAll(norm).forEach { removed += it.range }
                    Regex("""(?<![\p{L}])(?:y|and|et|und|e|,)(?![\p{L}])""").findAll(norm).forEach { removed += it.range }
                }
            }
        }

        // Día concreto solo para las de una vez («mañana», «el viernes», «el 3 de diciembre») y como primer día de las
        // de «cada N días» («a partir del lunes»); sin él, empiezan hoy si aún llega la hora, si no mañana.
        var date: LocalDate? = null
        if (repeat == AlarmRepeat.ONCE || repeat == AlarmRepeat.EVERY) {
            VoiceEventParser.findDate(norm, now.toLocalDate(), language)?.let { d ->
                date = d.date
                if (d.end > d.start) removed += d.start until d.end
                // «a partir del lunes», «desde el 3 de diciembre»: fuera también lo de delante.
                startingFrom.find(norm.substring(0, d.start))?.let { removed += it.range }
            }
            // «Hoy» o sin día y la hora ya pasó: la próxima vez que llegue (mañana); así se ve en la confirmación.
            if (date == now.toLocalDate() && !now.toLocalTime().isBefore(java.time.LocalTime.of(hour, minute))) date = null
            if (repeat == AlarmRepeat.EVERY && date == null) {
                date = if (now.toLocalTime().isBefore(java.time.LocalTime.of(hour, minute))) now.toLocalDate() else now.toLocalDate().plusDays(1)
            }
        }

        val label = VoiceReminderParser.label(text, norm, removed, Regex(alarmVerbs.pattern + "|" + """(?:^|\s)$alarmWord(?=\s|$)"""))
        return VoiceCommand.SetAlarm(hour, minute, date, repeat, if (repeat == AlarmRepeat.CUSTOM) mask else 0, label, every?.first ?: 0)
    }

    private val changeVerb = Regex(
        """(?:^|\s)(?:(borra(?:me)?|elimina(?:me)?|quita(?:me)?|suprime|cancela(?:me)?|cancelar|delete|remove|cancel|supprime|efface|annule|losche|loschen|entferne|cancella|elimina|rimuovi)|""" +
            """(desactiva(?:me)?|apaga(?:me)?|anula|disable|turn\s+off|switch\s+off|desactive|coupe|deaktiviere|schalte\s+aus|disattiva|spegni)|""" +
            """(activa(?:me)?|enciende|reactiva|enable|turn\s+on|switch\s+on|active|reactive|aktiviere|schalte\s+ein|attiva|riattiva))(?=\s)""",
    )
    private val allWord = Regex("""(?<![\p{L}])(?:todas|all|toutes|alle|tutte)(?![\p{L}])|全部|すべて""")

    private fun alarmChange(spoken: String, now: ZonedDateTime, language: AppLanguage): VoiceCommand? {
        val text = VoiceReminderParser.prepare(spoken, language)
        val norm = VoiceReminderParser.normalize(text)
        val verb = changeVerb.find(norm) ?: run {
            // Japonés: 「7時のアラームを消して」「アラームをオフにして」
            if (norm.contains("アラーム")) {
                val op = when {
                    norm.contains("削除") || norm.contains("消して") -> AlarmOp.DELETE
                    norm.contains("オフ") || norm.contains("止めて") -> AlarmOp.DISABLE
                    norm.contains("オン") -> AlarmOp.ENABLE
                    else -> return null
                }
                val c = VoiceReminderParser.findClock(norm, bare = false)
                return VoiceCommand.ChangeAlarm(op, c?.hour, c?.minute, c == null && allWord.containsMatchIn(norm))
            }
            return null
        }
        if (!Regex("""(?<![\p{L}])$alarmWord(?![\p{L}])""").containsMatchIn(norm)) return null
        val op = when {
            verb.groups[1] != null -> AlarmOp.DELETE
            verb.groups[2] != null -> AlarmOp.DISABLE
            else -> AlarmOp.ENABLE
        }
        val clock = VoiceReminderParser.findClock(norm, verb.range.last + 1)
        val all = clock == null && allWord.containsMatchIn(norm)
        if (clock == null && !all) return VoiceCommand.ChangeAlarm(op, null, null, all = false)
        return VoiceCommand.ChangeAlarm(op, clock?.hour, clock?.minute, all)
    }

    // ---------- Pódcasts ----------

    private val podcastWord = Regex("""(?<![\p{L}])(?:podcasts?|podcas|pod\s+cast(?:s)?|podcats)(?![\p{L}])|ポッドキャスト""")
    private val stopPodcast = Regex(
        """(?:^|\s)(?:para|parar|apaga|apagar|quita|pausa|pausar|deten|detener|stop|pause|arrete|arreter|coupe|stoppe?|halt|ferma|spegni)\s+""" +
            """(?:el\s+|la\s+|the\s+|le\s+|den\s+|das\s+|il\s+)?(?:podcasts?|episodio|episode|folge)(?![\p{L}])|ポッドキャスト(?:を)?(?:止めて|消して)""",
    )
    /** Lo que va entre «pódcast» y el tema: «de», «sobre», «llamado», «about», «sur», «über», «di»… */
    private val podcastConnector = Regex(
        """^\s*(?:(?:de\s+la|de\s+los|de\s+las|del|de|sobre|acerca\s+de|llamado|que\s+se\s+llama|about|on|called|named|of|""" +
            """du|des|sur|intitule|appele|uber|zum|zur|von|namens|ueber|di|del|della|dello|su|chiamato)\s+)+""",
    )

    private fun podcast(original: String, raw: String): VoiceCommand? {
        val m = podcastWord.find(raw) ?: return null
        if (m.value == "ポッドキャスト") {
            // 「歴史のポッドキャストを探して」: el tema va delante.
            val head = original.substring(0, m.range.first).trim().removeSuffix("の").trim()
            return VoiceCommand.Podcast(head.takeIf { it.isNotBlank() })
        }
        var tail = original.substring(m.range.last + 1)
        podcastConnector.find(VoiceReminderParser.normalize(tail))?.let { tail = tail.substring(it.range.last + 1) }
        val query = cleanTail(tail.replace(Regex("""(?i)\s*(?:,\s*)?(?:por\s+favor|please|s'il\s+te\s+pla[iî]t|bitte|per\s+favore)\s*$"""), ""))
        return VoiceCommand.Podcast(query.takeIf { it.length >= 2 })
    }

    // ---------- Radio, TV, noticias, tiempo y Trivial ----------

    private val stopRadio = Regex(
        """(?:^|\s)(?:para|parar|apaga|apagar|quita|deten|detener|calla|stop|turn\s+off|switch\s+off|pause|arrete|arreter|coupe|eteins|stopp(?:e)?|halt|mach|schalte|ferma|spegni|basta)\s+(?:la\s+|el\s+|the\s+|le\s+|la\s+|die\s+|das\s+|il\s+|la\s+)?(?:radio|musica|emisora|music|musique|musik|radiosender)(?:\s+(?:aus|ab))?(?![\p{L}])|""" +
            """ラジオ(?:を)?(?:止めて|消して|オフ)""",
    )

    /** Preguntas sobre la programación de la tele, que la app no tiene. */
    private val tvGuide = Regex(
        """(?:que|cuales|cual)\s+(?:pelis|peliculas|programas|series|partidos?|documentales|cosas)\s+(?:echan|ponen|dan|hay|emiten|televisan)|""" +
            """(?:cuando|a\s+que\s+hora|en\s+que\s+(?:canal|cadena))\s+(?:echan|ponen|dan|emiten|es|empieza|sale|televisan|retransmiten)|""" +
            """que\s+(?:echan|ponen|dan|hay)\s+(?:hoy\s+|esta\s+noche\s+|ahora\s+)?(?:en\s+(?:la\s+)?(?:tele|television|tv))|programacion\s+(?:de\s+(?:la\s+)?)?(?:tele|television|tv|hoy)|cartelera|""" +
            """what(?:'s|\s+is)\s+on\s+(?:tv|television|tonight)|what\s+(?:movies|films|shows|programs)\s+are\s+on|when\s+is\s+.+\s+on(?:\s+tv)?\b|tv\s+(?:guide|listings|schedule)|""" +
            """qu'est-ce\s+qu'il\s+y\s+a\s+(?:a\s+la\s+)?tele|programme\s+(?:tele|tv)|quand\s+passe|quels\s+films|""" +
            """was\s+lauft\s+(?:heute\s+)?(?:im\s+)?(?:fernsehen|tv)|wann\s+lauft|fernsehprogramm|""" +
            """cosa\s+(?:c'e|danno|fanno)\s+(?:stasera\s+)?(?:in\s+)?(?:tv|televisione)|quando\s+(?:danno|va\s+in\s+onda)|programmazione\s+tv|guida\s+tv|""" +
            """テレビ番組|番組表|何時から""",
    )

    /** La pregunta tal cual, sin los signos de apertura ni el punto final. */
    private fun cleanQuestion(text: String): String = text.trim().trim('¿', '¡', '?', '!', '.', ' ')

    private val news = Regex(
        """(?<![\p{L}])(?:noticias|titulares|news|headlines|actualites|infos|informations|nachrichten|schlagzeilen|notizie|notiziario|telegiornale)(?![\p{L}])|ニュース""",
    )
    private val weather = Regex(
        """(?<![\p{L}])(?:que\s+tiempo|el\s+tiempo|tiempo\s+(?:hace|hara|va\s+a\s+hacer)|prevision(?:\s+del\s+tiempo)?|va\s+a\s+llover|llovera|paraguas|""" +
            """weather|forecast|(?:going\s+to|will\s+it)\s+rain|umbrella|meteo|quel\s+temps|il\s+va\s+pleuvoir|parapluie|""" +
            """wetter|regnet\s+es|regenschirm|wettervorhersage|che\s+tempo|previsioni|piovera|ombrello)(?![\p{L}])|天気|雨""",
    )
    /** Más formas de preguntar por el tiempo; no valen si la frase empieza por «avísame / recuérdame» (ahí es un aviso). */
    private val weatherLoose = Regex(
        """(?<![\p{L}])(?:hara|hace|habra|tendremos|tengo\s+que\s+llevar)\s+(?:mucho\s+|bastante\s+)?(?:frio|calor|sol|viento|nieve|niebla|tormenta|buen\s+tiempo|mal\s+tiempo)|""" +
            """(?<![\p{L}])(?:temperatura|nevara|helara|chubascos?|lluvias?|lloviendo|llueve|granizo|tormentas?)(?![\p{L}])|""" +
            """(?<![\p{L}])tiempo\s+(?:para|de|en|del)\s+""",
    )
    private val reminderStart = Regex("""^\s*(?:por\s+favor\s+|oye\s+)?(?:avisame|recuerdame|apunta|anade|agenda|despiertame|pon(?:me)?\s+(?:un|una)\s)""")

    private val trivia = Regex(
        """(?<![\p{L}])(?:trivial|trivia|quiz|pregunta\s+del\s+dia|juego\s+de\s+preguntas|question\s+of\s+the\s+day|question\s+du\s+jour|frage\s+des\s+tages|domanda\s+del\s+giorno)(?![\p{L}])|クイズ|今日の問題""",
    )

    /** Canales de TV conocidos: lo que se dice → nombre con el que se busca en la lista de canales. */
    private val tvChannels: List<Pair<Regex, String>> = listOf(
        """la\s*(?:1|uno|primera)|tve\s*1""" to "La 1",
        """la\s*(?:2|dos)|tve\s*2""" to "La 2",
        """antena\s*(?:3|tres)""" to "Antena 3",
        """cuatro|canal\s+cuatro""" to "Cuatro",
        """tele\s*(?:5|cinco)|telecinco""" to "Telecinco",
        """la\s*sexta|la\s*6""" to "laSexta",
        """(?:canal\s+)?24\s*(?:horas|h)""" to "24h",
        """teledeporte""" to "Teledeporte",
        """clan""" to "Clan",
        """neox""" to "Neox",
        """nova""" to "Nova",
        """mega""" to "Mega",
        """atreseries""" to "Atreseries",
        """fdf|factoria\s+de\s+ficcion""" to "FDF",
        """energy""" to "Energy",
        """divinity""" to "Divinity",
        """boing""" to "Boing",
        """trece|13\s*tv""" to "TRECE",
        """telemadrid""" to "Telemadrid",
        """tv\s*3|3\s*cat""" to "TV3",
        """canal\s+sur""" to "Canal Sur",
        """euronews""" to "Euronews",
        """cnn""" to "CNN",
        """france\s*(?:2|deux)""" to "France 2",
        """tf\s*1""" to "TF1",
        """das\s+erste|ard""" to "Das Erste",
        """zdf""" to "ZDF",
        """rai\s*(?:1|uno)""" to "Rai 1",
        """nhk""" to "NHK",
    ).map { (rx, name) -> Regex("""(?<![\p{L}\d])(?:$rx)(?![\p{L}\d])""") to name }

    private val playVerb = Regex(
        """(?:^|\s)(?:pon(?:me)?|ponga|sintoniza|quiero\s+(?:ver|escuchar|oir)|ver|escuchar|oir|play|put\s+on|tune\s+(?:in\s+)?to|switch\s+to|watch|listen\s+to|""" +
            """mets|joue|regarder|ecouter|zeig(?:e)?|spiel(?:e)?|schalte|hor(?:e|en)|metti|guardare|ascoltare|fammi\s+(?:vedere|sentire))(?=\s|$)|""" +
            """(?:を)?(?:つけて|かけて|流して|見せて|見たい|聴きたい)""",
    )
    private val tvWord = Regex("""(?<![\p{L}])(?:la\s+)?(?:tele|television|tv|canal(?:es)?|fernsehen|televisione|televisao|chaines?)(?![\p{L}])|テレビ""")

    /** Frases de avisos o alarmas («pon un temporizador de cuatro minutos»): no son la tele ni la radio. */
    private val notMedia = Regex(
        """(?<![\p{L}])(?:temporizador|timer|minuteur|minutos?|minutes?|minuten|minuti|horas?|hours?|heures?|stunden?|ore|recordatorio|reminder|aviso|rappel|erinnerung|promemoria)(?![\p{L}])|分|時間""",
    )

    private fun tv(raw: String): VoiceCommand? {
        if (notMedia.containsMatchIn(raw)) return null
        val channel = tvChannels.firstOrNull { (rx, _) -> rx.containsMatchIn(raw) }?.second
        val wantsTv = tvWord.containsMatchIn(raw)
        if (channel != null && (playVerb.containsMatchIn(raw) || wantsTv)) return VoiceCommand.WatchTv(channel)
        if (wantsTv && (playVerb.containsMatchIn(raw) || raw.trim().split(Regex("\\s+")).size <= 3)) return VoiceCommand.WatchTv(null)
        return null
    }

    private val radioWord = Regex("""(?<![\p{L}])(?:la\s+)?(?:radio|emisora|station|radiosender|sender)(?![\p{L}])|ラジオ""")
    /** «Pon música»: sin emisora, suena la última (como «pon la radio»). */
    private val musicWord = Regex("""^\s*(?:por\s+favor\s+)?(?:pon(?:me)?|quiero\s+(?:escuchar|oir)|ponga)\s+(?:algo\s+de\s+)?musica(?:\s+por\s+favor)?\s*$""")

    private fun radio(raw: String, stationNames: List<String>): VoiceCommand? {
        if (notMedia.containsMatchIn(raw)) return null
        val verb = playVerb.containsMatchIn(raw)
        val wantsRadio = radioWord.containsMatchIn(raw)
        if (!verb && !wantsRadio) return null
        if (verb && musicWord.containsMatchIn(raw)) return VoiceCommand.PlayRadio(null)
        val station = matchStation(raw, stationNames)
        if (station != null) return VoiceCommand.PlayRadio(station)
        // «Pon la radio» sin emisora: la última que sonó.
        if (wantsRadio && (verb || raw.trim().split(Regex("\\s+")).size <= 3)) return VoiceCommand.PlayRadio(null)
        return null
    }

    /** Alias habituales de emisoras («la SER», «Los Cuarenta»). */
    private val stationAliases = mapOf(
        "ser" to "Cadena SER",
        "lacadenaser" to "Cadena SER",
        "loscuarenta" to "LOS40",
        "cuarentaprincipales" to "LOS40",
        "los40principales" to "LOS40",
        "radionacional" to "Radio Nacional (RNE)",
        "radionacionaldeespana" to "Radio Nacional (RNE)",
        "erreeneee" to "Radio Nacional (RNE)",
    )

    private fun key(text: String): String =
        java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .lowercase(java.util.Locale.ROOT)
            .filter { it.isLetterOrDigit() }

    /**
     * Emisora del catálogo que se nombra en [text] («pon la Cadena SER» → «Cadena SER»). Gana el nombre más largo que
     * aparezca («Los 40 Classic» antes que «Los 40»). Solo nombres de 3 letras o más, para no confundir palabras sueltas.
     */
    fun matchStation(text: String, stationNames: List<String>): String? {
        val words = VoiceReminderParser.normalize(text).replace(playVerb, " ")
        val q = key(words)
        if (q.isEmpty()) return null
        var best: String? = null
        var bestLen = 0
        fun consider(alias: String, name: String) {
            val k = key(alias)
            if (k.length < 3) return
            if (q.contains(k) && k.length > bestLen) {
                best = name
                bestLen = k.length
            }
        }
        stationNames.forEach { name ->
            consider(name, name)
            // «Radio Nacional (RNE)»: también «Radio Nacional» y «RNE».
            Regex("""\(([^)]*)\)""").find(name)?.let { consider(it.groupValues[1], name) }
            consider(name.replace(Regex("""\s*\([^)]*\)"""), ""), name)
            // «M80 Radio», «Radio Marca»: también sin la palabra «radio» («pon M80»).
            consider(name.replace(Regex("""\s*\([^)]*\)"""), "").replace(Regex("""(?i)\bradio\b"""), " "), name)
        }
        stationAliases.forEach { (alias, name) ->
            val real = stationNames.firstOrNull { key(it) == key(name) } ?: return@forEach
            // «ser» solo cuenta como palabra suelta («pon la ser»), no dentro de otra («ponerse»).
            if (alias == "ser" && !Regex("""(?<![\p{L}])ser(?![\p{L}])""").containsMatchIn(words)) return@forEach
            if (q.contains(alias) && alias.length >= bestLen) {
                best = real
                bestLen = alias.length
            }
        }
        return best
    }
}
