package com.wakeagenda.app.voice

import com.wakeagenda.app.i18n.AppLanguage
import java.time.ZonedDateTime

/** Qué hacer con una frase dictada respecto a las notas (pósits sin fecha). */
sealed interface NoteDecision {
    /** «Abre mis notas»: ir a la pantalla de notas. */
    data object OpenNotes : NoteDecision

    /** Guardarla como nota con [text]; vacío = se pidió una nota pero sin decir qué («nueva nota»). */
    data class Save(val text: String) : NoteDecision

    /** No es una nota: sigue el camino de siempre (alarmas, radio, agenda, avisos…) con [spoken]. */
    data class Continue(val spoken: String) : NoteDecision
}

/**
 * Notas por voz. La regla, tal cual se decidió:
 * - si la frase lleva fecha u hora («el viernes», «mañana», «a las 5», «en 20 minutos»), va a la agenda o es un aviso,
 *   como siempre, aunque diga «nota» («nota para el viernes, llevar el coche» → evento del viernes);
 * - si no lleva fecha, va a notas: con «nota»/«notas» («nota: comprar pilas», «apunta en notas…»), con «apunta / anota»
 *   («apunta comprar pilas») y con cualquier cosa de la agenda que no diga cuándo («añade a la agenda llamar a Luis»).
 * Al guardarla, la app dice «Apuntado en notas». La puntuación dictada («punto», «coma», «punto y aparte»…) se
 * convierte en signos ([com.wakeagenda.app.ui.components.SpokenPunctuation]).
 *
 * Lógica pura y comprobable, como [VoiceCommands] y [VoiceEventParser].
 */
object VoiceNoteParser {

    private const val LEAD = """^\s*(?:(?:oye|hey|por\s+favor|porfa|please|s'il\s+te\s+plait|bitte|per\s+favore)[,\s]+)?(?:(?:oye\s+)?wake\s*agenda[,.\s]+)?"""

    /** Palabras que deciden que es una nota y no forman parte del texto. Solo al principio de la frase. */
    private val noteIntro = Regex(
        LEAD + """(?:""" +
            // Español
            """(?:apunta|anota|apuntame|anotame|apuntalo|anotalo|apuntar|anotar|apuntamelo|anotamelo)(?:\s+(?:en|a)\s+(?:las\s+|mis\s+)?notas)?(?:\s+(?:una\s+)?nota)?|""" +
            """tom(?:a|ame)\s+(?:una\s+)?nota(?:\s+de)?|""" +
            """(?:(?:crea|crear|creame|anade|anademe|anadir|pon|ponme|poner|haz|hazme|hacer|escribe|escribeme|escribir|guarda|guardame|mete)\s+)?(?:una\s+)?(?:nueva\s+)?nota(?:\s+nueva)?|""" +
            """(?:anade|anadelo|pon|ponlo|mete|metelo|guarda|guardalo)\s+(?:en|a)\s+(?:las\s+|mis\s+)?notas|""" +
            // English
            """(?:take|make|add|create|write)\s+(?:a\s+)?(?:new\s+)?note|new\s+note|note\s+down|note|jot\s+down|write\s+down|add\s+(?:to|in)\s+(?:my\s+)?notes|""" +
            // Français
            """prends\s+(?:une\s+)?note|(?:ajoute|cree|ecris|fais)\s+une\s+(?:nouvelle\s+)?note|nouvelle\s+note|notez|ajoute\s+(?:a|dans)\s+mes\s+notes|""" +
            // Deutsch
            """notiere(?:\s+mir)?|notier(?:\s+mir)?|schreib(?:e)?\s+(?:mir\s+)?auf|(?:erstelle|mach(?:e)?|schreib(?:e)?)\s+(?:mir\s+)?(?:eine\s+)?(?:neue\s+)?notiz|neue\s+notiz|notiz|""" +
            // Italiano
            """annota(?:mi)?|prendi\s+(?:una\s+)?nota|(?:crea|aggiungi|scrivi|fai)\s+una\s+(?:nuova\s+)?nota|nuova\s+nota|aggiungi\s+alle\s+(?:mie\s+)?note""" +
            """)(?![\p{L}])\s*(?:[:,.;]\s*)?(?:(?:que|de\s+que|para|sobre|that|to|of|about|qu'|dass|che|di)(?![\p{L}])\s*)?""",
    )

    /** «… en notas», «… a mis notas», «… to my notes»: tampoco forma parte del texto. */
    private val notesPlace = Regex(
        """\s*(?<![\p{L}])(?:(?:en|a)\s+(?:las\s+|mis\s+)?notas|(?:in|to|into)\s+(?:my\s+|the\s+)?notes|(?:dans|a)\s+(?:mes|les)\s+notes|""" +
            """(?:in|zu)\s+(?:meine|den|die)\s+notizen|(?:alle|nelle|tra\s+le)\s+(?:mie\s+)?note)(?![\p{L}])""",
    )

    /** Lo mismo, pero al final de la frase («comprar pan en notas»): basta para saber que es una nota. */
    private val notesPlaceAtEnd = Regex(notesPlace.pattern + """\s*[.!]*\s*$""")

    /** Verbos de agenda sin fecha («añade a la agenda llamar a Luis», «agenda revisar el coche»): fuera del texto. */
    private val agendaIntro = Regex(
        LEAD + """(?:(?:anade|anadir|pon|ponme|poner|mete|meter|guarda|guardame|apunta|anota)(?:lo|me)?\s+(?:en|a)\s+(?:la|mi)\s+(?:agenda|calendario)|""" +
            """agenda(?:me|lo)?|guarda(?:me)?|(?:crea|anade|pon|ponme|mete)\s+(?:un\s+|una\s+)?(?:evento|cita)|""" +
            """(?:add|put|schedule)(?:\s+(?:it\s+)?(?:in|to)\s+(?:my|the)\s+calendar)?|ajoute(?:\s+(?:a|dans)\s+(?:mon|l')\s*agenda)?|""" +
            """trag(?:e)?\s+ein|segna(?:mi)?|aggiungi)(?![\p{L}])\s*(?:[:,.;]\s*)?(?:(?:que|that|que|dass|che)(?![\p{L}])\s*)?""",
    )
    private val agendaPlace = Regex("""\s*(?<![\p{L}])(?:en|a|in|to|dans|in\s+den|nel)\s+(?:la\s+|mi\s+|my\s+|the\s+|mon\s+|l'|meinen\s+)?(?:agenda|calendario|calendar|kalender)(?![\p{L}])""")

    /** «Abre mis notas», «¿qué notas tengo?», «show my notes», «ouvre mes notes», «zeig meine Notizen», «apri le note». */
    private val openNotes = Regex(
        """^\s*(?:(?:abre(?:me)?|abrir|ensename|muestrame|ensena|muestra|ver|lee(?:me)?|leer|ir\s+a|ve\s+a|vamos\s+a|ir\s+a\s+ver)\s+)?(?:las\s+|mis\s+)?notas\s*[?!.]*$|""" +
            """^\s*que\s+notas\s+tengo\s*[?]*$|""" +
            """^\s*(?:(?:open|show(?:\s+me)?|read|go\s+to|see)\s+)?(?:my\s+|the\s+)?notes\s*[?!.]*$|""" +
            """^\s*(?:(?:ouvre|montre(?:-moi)?|affiche|lis)\s+)?(?:mes|les)\s+notes\s*[?!.]*$|""" +
            """^\s*(?:(?:offne|oeffne|zeig(?:e)?(?:\s+mir)?|lies)\s+)?(?:meine|die)\s+notizen\s*[?!.]*$|""" +
            """^\s*(?:(?:apri|mostrami|leggi)\s+)?le\s+(?:mie\s+)?note\s*[?!.]*$|^\s*(?:apri|mostrami|leggi)\s+(?:le\s+)?(?:mie\s+)?note\s*[?!.]*$|""" +
            """^\s*メモ(?:を)?(?:開いて|見せて|一覧)?\s*$""",
    )

    /** Japonés: 「電池を買うとメモして」「メモ：牛乳」. */
    private val japaneseMemo = Regex("""(?:と|を)?メモ(?:して(?:おいて)?|に追加して|しておいて|に残して)?\s*$|^\s*メモ\s*[:：、]?\s*""")

    private fun norm(text: String): String = VoiceReminderParser.normalize(text.replace('¿', ' ').replace('¡', ' '))

    fun isOpenNotes(spoken: String): Boolean = openNotes.containsMatchIn(norm(spoken))

    /** La frase pide una nota de forma explícita («nota…», «apunta…», «anota…», «… en notas»). */
    fun hasNoteIntent(spoken: String): Boolean {
        val n = norm(spoken)
        return noteIntro.containsMatchIn(n) || notesPlaceAtEnd.containsMatchIn(n) || n.contains("メモ")
    }

    /** Dice cuándo (día, hora, todo el día o una cuenta atrás): entonces es de la agenda o un aviso, no una nota. */
    fun mentionsWhen(spoken: String, now: ZonedDateTime, language: AppLanguage): Boolean =
        VoiceEventParser.mentionsWhen(spoken, now, language)

    /**
     * Decide antes que nada (salvo la ayuda) qué pasa con la frase. [fromNotes]: dictada desde la pantalla de notas, así
     * que todo es nota salvo que diga cuándo (entonces va a la agenda, como «nota para el viernes…»).
     */
    fun decide(spoken: String, now: ZonedDateTime, language: AppLanguage, fromNotes: Boolean = false): NoteDecision {
        if (isOpenNotes(spoken)) return NoteDecision.OpenNotes
        if (!fromNotes && !hasNoteIntent(spoken)) return NoteDecision.Continue(spoken)
        if (!mentionsWhen(spoken, now, language)) return NoteDecision.Save(noteText(spoken, language))
        return NoteDecision.Continue(asAgendaPhrase(spoken, language, fromNotes))
    }

    /**
     * Frase con fecha que decía «nota»: se cambia el arranque por «apunta» para que la agenda la entienda como evento y
     * la palabra no quede en el título («nota para el viernes, llevar el coche» → «apunta el viernes, llevar el coche»).
     * Si arrancaba con «apunta / anota…», se deja tal cual (siempre ha ido a la agenda).
     */
    fun asAgendaPhrase(spoken: String, language: AppLanguage, fromNotes: Boolean = false): String {
        val n = norm(spoken)
        val intro = noteIntro.find(n)
        val saidNote = intro != null && Regex("""(?<![\p{L}])(?:nota|note|notiz|notas|notes)(?![\p{L}])""").containsMatchIn(intro.value)
        val atEnd = notesPlaceAtEnd.find(n)
        // «apunta el viernes…»: siempre ha ido a la agenda tal cual.
        if (intro != null && !saidNote && atEnd == null) return spoken
        if (intro == null && atEnd == null && !fromNotes) return spoken
        var text = spoken
        if (atEnd != null) text = text.substring(0, atEnd.range.first)
        if (intro != null) text = text.substring(minOf(intro.range.last + 1, text.length))
        text = text.replace(Regex("""\s+"""), " ").trim().trimStart(',', ':', ';', '.').trim()
        // Si ya empezaba por «apunta / anota…» (sin decir «nota»), vale tal cual sin el «en notas».
        if (intro != null && !saidNote) return spoken.substring(0, intro.range.last + 1).trim() + " " + text
        return agendaVerb(language) + " " + text
    }

    /** «apunta» en el idioma de la app, para la frase que va a la agenda. */
    private fun agendaVerb(language: AppLanguage): String = when (language) {
        AppLanguage.ES -> "apunta"
        AppLanguage.EN -> "add"
        AppLanguage.FR -> "ajoute"
        AppLanguage.DE -> "trag ein"
        AppLanguage.IT -> "segna"
        AppLanguage.JA -> "予定に入れて"
    }

    /**
     * Texto de la nota: lo dicho sin «nota / apunta / en notas / añade a la agenda…» ni conectores sueltos, con la
     * primera letra en mayúscula («apunta que hay que comprar pilas» → «Hay que comprar pilas»).
     */
    fun noteText(spoken: String, language: AppLanguage = AppLanguage.ES): String {
        var text = spoken.replace('¿', ' ').replace('¡', ' ')
        fun cut(rx: Regex, all: Boolean = false): Boolean {
            val n = VoiceReminderParser.normalize(text)
            val matches = if (all) rx.findAll(n).toList() else listOfNotNull(rx.find(n))
            if (matches.isEmpty()) return false
            val sb = StringBuilder(text)
            matches.sortedByDescending { it.range.first }.forEach { m -> sb.replace(m.range.first, m.range.last + 1, " ") }
            text = sb.toString()
            return true
        }
        // «nota: guarda la llave…»: tras quitar «nota», «guarda» ya es parte del texto.
        if (!cut(noteIntro)) cut(agendaIntro)
        cut(notesPlace, all = true)
        cut(agendaPlace, all = true)
        cut(japaneseMemo, all = true)
        text = text.replace(Regex("""\s+"""), " ").trim().trim(',', '.', ':', ';', '、', '：').trim()
        // Un «que» suelto delante («apunta que…» ya se quita arriba; aquí por si venía tras «en notas»).
        text = text.replace(Regex("""^(?:que|that|que|dass|che)\s+""", RegexOption.IGNORE_CASE), "")
        // «punto», «coma», «punto y aparte»… dictados → signos, y mayúscula al empezar cada frase.
        return com.wakeagenda.app.ui.components.SpokenPunctuation.apply(text, language).replaceFirstChar { it.uppercase() }
    }
}
