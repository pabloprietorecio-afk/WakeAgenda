package com.wakeagenda.app.morning

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Textos de la mañana: frases de ánimo, adjetivo del tiempo y resumen del día. Todo puro y comprobable. */
object MorningText {

    /** Ventana de la voz y las noticias: alarmas programadas de 05:00 a 11:00 (ambas incluidas), cualquier día. */
    fun isMorningWindow(hour: Int, minute: Int): Boolean {
        val minutes = hour * 60 + minute
        return minutes in (5 * 60)..(11 * 60)
    }

    private val phrases = listOf(
        "Hoy es un buen día para empezar algo pequeño que te haga sentir orgulloso.",
        "Respira hondo: lo difícil ya lo has hecho, que es levantarte.",
        "Cada mañana es una hoja en blanco. Escribe una buena.",
        "No necesitas hacerlo todo hoy, solo dar el primer paso.",
        "Tú puedes con lo que venga. Ya has podido con más.",
        "Una sonrisa temprano cambia el resto del día.",
        "Hoy tienes una oportunidad nueva. Aprovéchala.",
        "La constancia vence al talento cuando el talento no madruga.",
        "Empieza con calma y avanza con ganas.",
        "Lo mejor del día aún no ha pasado.",
        "Un vaso de agua, un estiramiento y a por ello.",
        "Haz hoy algo que tu yo de mañana te agradezca.",
        "Los grandes cambios empiezan con pequeños hábitos. Este es uno.",
        "Elige la actitud con la que quieres vivir las próximas horas.",
        "No te compares con nadie. Compárate con el de ayer.",
        "Hoy, hazlo un poco mejor que ayer.",
        "El esfuerzo de hoy es el descanso de mañana.",
        "Confía en ti: llevas toda la vida resolviendo cosas.",
        "Mereces un gran día. Ve a buscarlo.",
        "Quien madruga no siempre gana, pero disfruta del día entero.",
        "Un paso detrás de otro y llegarás lejos.",
        "Que nada te quite las ganas de hoy.",
        "Cuida de ti: come bien, muévete y sé amable contigo.",
        "Ríe pronto, que el día se contagia.",
        "Haz una cosa a la vez y hazla bien.",
        "Hoy es un día más para ser la mejor versión de ti.",
        "La suerte favorece al que se pone en marcha.",
        "Lo que te preocupa se hace pequeño cuando empiezas a actuar.",
        "Comienza el día con una buena noticia: estás aquí.",
        "Arriba ese ánimo, que el mundo te espera.",
        "Cada día es una nueva oportunidad para hacerlo bien.",
    )

    /** La frase cambia cada día y no se repite hasta pasadas [phraseCount] jornadas. */
    fun phraseFor(date: LocalDate): String = phrases[Math.floorMod(date.toEpochDay(), phrases.size.toLong()).toInt()]

    val phraseCount: Int get() = phrases.size

    /** «soleado», «lluvioso»... para completar «un día ...». */
    fun weatherAdjective(code: Int): String = when (code) {
        0 -> "soleado"
        1, 2 -> "con algunas nubes"
        3 -> "nublado"
        45, 48 -> "con niebla"
        in 51..67, in 80..82 -> "lluvioso"
        in 71..77, 85, 86 -> "con nieve"
        95, 96, 99 -> "de tormenta"
        else -> "variable"
    }

    private val hourFormat = DateTimeFormatter.ofPattern("HH:mm")

    fun greeting(name: String): String = if (name.isBlank()) "¡Buenos días!" else "¡Buenos días, ${name.trim()}!"

    /** «Hoy te espera un día lluvioso en Madrid (14°C).» Sin datos del tiempo devuelve null. */
    fun weatherLine(city: String?, code: Int?, tempC: Int?): String? {
        if (code == null) return null
        val place = city?.takeIf { it.isNotBlank() }?.let { " en $it" }.orEmpty()
        val temp = tempC?.let { " ($it°C)" }.orEmpty()
        return "Hoy te espera un día ${weatherAdjective(code)}$place$temp."
    }

    /** «Tu primer evento es a las 09:00» o «Hoy no tienes eventos». */
    fun firstEventLine(title: String?, time: LocalTime?): String =
        if (title == null || time == null) "Hoy no tienes más eventos en tu agenda."
        else "Tu primer evento es a las ${time.format(hourFormat)}: $title."

    /** Texto completo que se muestra (sin saludo ni frase). */
    fun summary(city: String?, code: Int?, tempC: Int?, eventTitle: String?, eventTime: LocalTime?): String =
        listOfNotNull(weatherLine(city, code, tempC), firstEventLine(eventTitle, eventTime)).joinToString(" ")
}
