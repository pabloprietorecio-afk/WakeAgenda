package com.wakeagenda.app.calendar

/**
 * Eventos que Google crea solo a partir de correos de Gmail (vuelos, hoteles, reservas…).
 *
 * Los detalles de la reserva (compañía, terminal, número de confirmación…) no viajan con el evento: Google los saca
 * del correo y solo los enseña su app. Al calendario del móvil llegan el título, el lugar, las horas y una
 * descripción automática con dos enlaces (g.co/calendar y el del correo), que es lo que aquí se reconoce: los enlaces
 * son los mismos en cualquier idioma.
 */
object GmailEvents {
    private val calendarLink = Regex("""https?://g\.co/calendar\b""")
    private val gmailLink = Regex("""https?://mail\.google\.com/mail\?extsrc=cal\S*""")
    private val paragraphs = Regex("""\n\s*\n""")

    fun isFromGmail(description: String): Boolean =
        calendarLink.containsMatchIn(description) || gmailLink.containsMatchIn(description)

    /** Enlace al correo original, o null. */
    fun gmailUrl(description: String): String? = gmailLink.find(description)?.value?.trimEnd('.', ',', ')', ']')

    /** Lo que haya escrito el usuario, sin los párrafos automáticos de Google. */
    fun userNotes(description: String): String =
        description.split(paragraphs)
            .filterNot { calendarLink.containsMatchIn(it) || gmailLink.containsMatchIn(it) }
            .joinToString("\n\n")
            .trim()
}
