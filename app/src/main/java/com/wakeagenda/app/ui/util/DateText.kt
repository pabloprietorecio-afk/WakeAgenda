package com.wakeagenda.app.ui.util

import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Formateador con el patrón propio de cada idioma. El orden y los separadores cambian de un idioma a otro
 * («viernes, 16 de mayo», «Friday, 16 May», «vendredi 16 mai», «Freitag, 16. Mai», «venerdì 16 maggio»).
 */
private fun formatter(es: String, en: String, fr: String, de: String, ita: String): DateTimeFormatter =
    DateTimeFormatter.ofPattern(tr(es, en, fr, de, ita), appLocale())

private fun String.cap() = replaceFirstChar { it.titlecase(appLocale()) }

/** «Viernes, 16 de mayo» / «Friday, 16 May» / «Vendredi 16 mai» / «Freitag, 16. Mai» / «Venerdì 16 maggio» */
fun LocalDate.longLabel(): String =
    format(formatter("EEEE, d 'de' MMMM", "EEEE, d MMMM", "EEEE d MMMM", "EEEE, d. MMMM", "EEEE d MMMM")).cap()

/** «Mayo 2026» / «May 2026» / «Mai 2026» / «Maggio 2026» */
fun LocalDate.monthYearLabel(): String =
    format(formatter("MMMM yyyy", "MMMM yyyy", "MMMM yyyy", "MMMM yyyy", "MMMM yyyy")).cap()

/** «Hoy, 14 de mayo» / «Mañana, 15 de mayo» / «Viernes, 16 de mayo» (y su versión en cada idioma) */
fun LocalDate.relativeLabel(today: LocalDate = LocalDate.now()): String {
    val dayMonth = format(formatter("d 'de' MMMM", "d MMMM", "d MMMM", "d. MMMM", "d MMMM"))
    return when (this) {
        today -> "${tr("Hoy", "Today", "Aujourd’hui", "Heute", "Oggi")}, $dayMonth"
        today.plusDays(1) -> "${tr("Mañana", "Tomorrow", "Demain", "Morgen", "Domani")}, $dayMonth"
        else -> longLabel()
    }
}

enum class DayPeriod { MORNING, AFTERNOON, NIGHT }

/** Franja del día: mañana 6-12 h, tarde 13-20 h, noche 21-5 h (coincide con el saludo). */
fun dayPeriodFor(hour: Int): DayPeriod = when {
    hour < 6 -> DayPeriod.NIGHT
    hour < 13 -> DayPeriod.MORNING
    hour < 21 -> DayPeriod.AFTERNOON
    else -> DayPeriod.NIGHT
}

fun greetingFor(hour: Int): String = when {
    hour < 6 -> tr("Buenas noches", "Good night", "Bonne nuit", "Gute Nacht", "Buonanotte")
    hour < 13 -> tr("Buenos días", "Good morning", "Bonjour", "Guten Morgen", "Buongiorno")
    hour < 21 -> tr("Buenas tardes", "Good afternoon", "Bon après-midi", "Guten Tag", "Buon pomeriggio")
    else -> tr("Buenas noches", "Good evening", "Bonsoir", "Guten Abend", "Buonasera")
}

private fun quotes(): List<String> = listOf(
    tr(
        "Disciplina hoy, resultados mañana.",
        "Discipline today, results tomorrow.",
        "De la discipline aujourd’hui, des résultats demain.",
        "Disziplin heute, Ergebnisse morgen.",
        "Disciplina oggi, risultati domani.",
    ),
    tr(
        "Pequeños pasos, grandes cambios.",
        "Small steps, big changes.",
        "Petits pas, grands changements.",
        "Kleine Schritte, große Veränderungen.",
        "Piccoli passi, grandi cambiamenti.",
    ),
    tr(
        "Hoy es un gran día para empezar.",
        "Today is a great day to start.",
        "Aujourd’hui est un excellent jour pour commencer.",
        "Heute ist ein großartiger Tag, um anzufangen.",
        "Oggi è un ottimo giorno per iniziare.",
    ),
    tr(
        "Un buen día empieza con un buen despertar.",
        "A good day starts with a good wake-up.",
        "Une belle journée commence par un bon réveil.",
        "Ein guter Tag beginnt mit einem guten Aufwachen.",
        "Una buona giornata inizia con un buon risveglio.",
    ),
    tr(
        "Organiza tu tiempo y tu mente te lo agradecerá.",
        "Organize your time and your mind will thank you.",
        "Organise ton temps et ton esprit te remerciera.",
        "Organisiere deine Zeit und dein Geist wird es dir danken.",
        "Organizza il tuo tempo e la tua mente ti ringrazierà.",
    ),
    tr(
        "Lo que haces hoy se nota mañana.",
        "What you do today shows tomorrow.",
        "Ce que tu fais aujourd’hui se voit demain.",
        "Was du heute tust, zeigt sich morgen.",
        "Quello che fai oggi si vede domani.",
    ),
    tr(
        "Grandes planes hacen grandes días.",
        "Big plans make great days.",
        "Les grands projets font les grandes journées.",
        "Große Pläne machen großartige Tage.",
        "I grandi piani fanno grandi giornate.",
    ),
)

fun dailyQuote(date: LocalDate = LocalDate.now()): String {
    val list = quotes()
    return list[(date.toEpochDay() % list.size).toInt()]
}
