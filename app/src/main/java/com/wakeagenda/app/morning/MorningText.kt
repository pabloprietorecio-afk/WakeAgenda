package com.wakeagenda.app.morning

import com.wakeagenda.app.i18n.isSpanish
import com.wakeagenda.app.i18n.tr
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

    private val phrasesEs = listOf(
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

    private val phrasesEn = listOf(
        "Today is a good day to start something small that makes you proud.",
        "Breathe deep: you've already done the hard part, which is getting up.",
        "Every morning is a blank page. Write a good one.",
        "You don't need to do it all today, just take the first step.",
        "You can handle whatever comes. You've handled more before.",
        "An early smile changes the rest of the day.",
        "Today brings a new opportunity. Make the most of it.",
        "Consistency beats talent when talent doesn't get up early.",
        "Start calmly and move forward with enthusiasm.",
        "The best part of the day hasn't happened yet.",
        "A glass of water, a stretch, and off you go.",
        "Do something today that tomorrow's you will thank you for.",
        "Big changes start with small habits. This is one of them.",
        "Choose the attitude you want for the next few hours.",
        "Don't compare yourself to anyone. Compare yourself to yesterday's you.",
        "Today, do it a little better than yesterday.",
        "Today's effort is tomorrow's rest.",
        "Trust yourself: you've spent your whole life solving things.",
        "You deserve a great day. Go and get it.",
        "Early risers don't always win, but they enjoy the whole day.",
        "One step after another and you'll go far.",
        "Don't let anything take away your drive today.",
        "Look after yourself: eat well, move, and be kind to yourself.",
        "Laugh early, because the day is contagious.",
        "Do one thing at a time and do it well.",
        "Today is one more day to be the best version of yourself.",
        "Luck favours those who get moving.",
        "What worries you shrinks once you start acting.",
        "Start the day with good news: you're here.",
        "Chin up, the world is waiting for you.",
        "Every day is a new chance to get it right.",
    )

    private val phrases: List<String> get() = if (isSpanish()) phrasesEs else phrasesEn

    /** La frase cambia cada día y no se repite hasta pasadas [phraseCount] jornadas. */
    fun phraseFor(date: LocalDate): String = phrases[Math.floorMod(date.toEpochDay(), phrases.size.toLong()).toInt()]

    val phraseCount: Int get() = phrases.size

    /** «soleado», «lluvioso»... para completar «un día ...». */
    fun weatherAdjective(code: Int): String = when (code) {
        0 -> tr("soleado", "sunny", "ensoleillé", "sonnig", "soleggiato")
        1, 2 -> tr("con algunas nubes", "partly cloudy", "partiellement nuageux", "teils bewölkt", "parzialmente nuvoloso")
        3 -> tr("nublado", "cloudy", "nuageux", "bewölkt", "nuvoloso")
        45, 48 -> tr("con niebla", "foggy", "brumeux", "neblig", "nebbioso")
        in 51..67, in 80..82 -> tr("lluvioso", "rainy", "pluvieux", "regnerisch", "piovoso")
        in 71..77, 85, 86 -> tr("con nieve", "snowy", "neigeux", "verschneit", "nevoso")
        95, 96, 99 -> tr("de tormenta", "stormy", "orageux", "gewittrig", "temporalesco")
        else -> tr("variable", "changeable", "variable", "wechselhaft", "variabile")
    }

    private val hourFormat get() = DateTimeFormatter.ofPattern("HH:mm")

    /** Saludo según la hora: una alarma a las 5-12 h da los buenos días, por la tarde las buenas tardes y de noche las buenas noches. */
    fun salutation(hour: Int): String = when (hour) {
        in 5..12 -> tr("Buenos días", "Good morning", "Bonjour", "Guten Morgen", "Buongiorno")
        in 13..20 -> tr("Buenas tardes", "Good afternoon", "Bon après-midi", "Guten Tag", "Buon pomeriggio")
        else -> tr("Buenas noches", "Good evening", "Bonsoir", "Guten Abend", "Buonasera")
    }

    fun greeting(name: String, hour: Int = LocalTime.now().hour): String {
        val text = if (name.isBlank()) salutation(hour) else "${salutation(hour)}, ${name.trim()}"
        return if (isSpanish()) "¡$text!" else "$text!"
    }

    /** «Hoy te espera un día lluvioso en Madrid (14°C).» Sin datos del tiempo devuelve null. */
    fun weatherLine(city: String?, code: Int?, tempC: Int?): String? {
        if (code == null) return null
        val place = city?.takeIf { it.isNotBlank() }?.let { tr(" en $it", " in $it", " à $it", " in $it", " a $it") }.orEmpty()
        val temp = tempC?.let { " ($it°C)" }.orEmpty()
        return tr(
            "Hoy te espera un día ${weatherAdjective(code)}$place$temp.",
            "Today looks ${weatherAdjective(code)}$place$temp.",
            "Aujourd’hui, le temps sera ${weatherAdjective(code)}$place$temp.",
            "Heute ist es ${weatherAdjective(code)}$place$temp.",
            "Oggi il tempo sarà ${weatherAdjective(code)}$place$temp.",
        )
    }

    /** «Tu primer evento es a las 09:00» o «Hoy no tienes eventos». */
    fun firstEventLine(title: String?, time: LocalTime?): String =
        if (title == null || time == null) tr(
            "Hoy no tienes más eventos en tu agenda.",
            "You have no more events in your agenda today.",
            "Tu n’as plus d’événements dans ton agenda aujourd’hui.",
            "Du hast heute keine weiteren Termine in deiner Agenda.",
            "Oggi non hai altri eventi nella tua agenda.",
        )
        else tr(
            "Tu primer evento es a las ${time.format(hourFormat)}: $title.",
            "Your first event is at ${time.format(hourFormat)}: $title.",
            "Ton premier événement est à ${time.format(hourFormat)}\u00A0: $title.",
            "Dein erster Termin ist um ${time.format(hourFormat)}: $title.",
            "Il tuo primo evento è alle ${time.format(hourFormat)}: $title.",
        )

    /** Texto completo que se muestra (sin saludo ni frase). */
    fun summary(city: String?, code: Int?, tempC: Int?, eventTitle: String?, eventTime: LocalTime?): String =
        listOfNotNull(weatherLine(city, code, tempC), firstEventLine(eventTitle, eventTime)).joinToString(" ")
}
