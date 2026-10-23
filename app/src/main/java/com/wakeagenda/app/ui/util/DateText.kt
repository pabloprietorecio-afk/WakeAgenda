package com.wakeagenda.app.ui.util

import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.isSpanish
import com.wakeagenda.app.i18n.tr
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private fun formatter(patternEs: String, patternEn: String): DateTimeFormatter =
    DateTimeFormatter.ofPattern(if (isSpanish()) patternEs else patternEn, appLocale())

private fun String.cap() = replaceFirstChar { it.titlecase(appLocale()) }

/** «Viernes, 16 de mayo» / «Friday, 16 May» */
fun LocalDate.longLabel(): String = format(formatter("EEEE, d 'de' MMMM", "EEEE, d MMMM")).cap()

/** «Mayo 2026» / «May 2026» */
fun LocalDate.monthYearLabel(): String = format(formatter("MMMM yyyy", "MMMM yyyy")).cap()

/** «Hoy, 14 de mayo» / «Mañana, 15 de mayo» / «Viernes, 16 de mayo» (y su versión en inglés) */
fun LocalDate.relativeLabel(today: LocalDate = LocalDate.now()): String {
    val dayMonth = format(formatter("d 'de' MMMM", "d MMMM"))
    return when (this) {
        today -> "${tr("Hoy", "Today")}, $dayMonth"
        today.plusDays(1) -> "${tr("Mañana", "Tomorrow")}, $dayMonth"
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
    hour < 6 -> tr("Buenas noches", "Good night")
    hour < 13 -> tr("Buenos días", "Good morning")
    hour < 21 -> tr("Buenas tardes", "Good afternoon")
    else -> tr("Buenas noches", "Good evening")
}

private fun quotes(): List<String> = listOf(
    tr("Disciplina hoy, resultados mañana.", "Discipline today, results tomorrow."),
    tr("Pequeños pasos, grandes cambios.", "Small steps, big changes."),
    tr("Hoy es un gran día para empezar.", "Today is a great day to start."),
    tr("Un buen día empieza con un buen despertar.", "A good day starts with a good wake-up."),
    tr("Organiza tu tiempo y tu mente te lo agradecerá.", "Organize your time and your mind will thank you."),
    tr("Lo que haces hoy se nota mañana.", "What you do today shows tomorrow."),
    tr("Grandes planes hacen grandes días.", "Big plans make great days."),
)

fun dailyQuote(date: LocalDate = LocalDate.now()): String {
    val list = quotes()
    return list[(date.toEpochDay() % list.size).toInt()]
}
