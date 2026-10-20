package com.wakeagenda.app.ui.util

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val spanishLocale: Locale = Locale.forLanguageTag("es-ES")

private val longDayFormatter = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", spanishLocale)
private val dayMonthFormatter = DateTimeFormatter.ofPattern("d 'de' MMMM", spanishLocale)
private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", spanishLocale)

private fun String.cap() = replaceFirstChar { it.titlecase(spanishLocale) }

/** «Viernes, 16 de mayo» */
fun LocalDate.longLabel(): String = format(longDayFormatter).cap()

/** «Mayo 2026» */
fun LocalDate.monthYearLabel(): String = format(monthYearFormatter).cap()

/** «Hoy, 14 de mayo» / «Mañana, 15 de mayo» / «Viernes, 16 de mayo» */
fun LocalDate.relativeLabel(today: LocalDate = LocalDate.now()): String = when (this) {
    today -> "Hoy, ${format(dayMonthFormatter)}"
    today.plusDays(1) -> "Mañana, ${format(dayMonthFormatter)}"
    else -> longLabel()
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
    hour < 6 -> "Buenas noches"
    hour < 13 -> "Buenos días"
    hour < 21 -> "Buenas tardes"
    else -> "Buenas noches"
}

private val quotes = listOf(
    "Disciplina hoy, resultados mañana.",
    "Pequeños pasos, grandes cambios.",
    "Hoy es un gran día para empezar.",
    "Un buen día empieza con un buen despertar.",
    "Organiza tu tiempo y tu mente te lo agradecerá.",
    "Lo que haces hoy se nota mañana.",
    "Grandes planes hacen grandes días.",
)

fun dailyQuote(date: LocalDate = LocalDate.now()): String =
    quotes[(date.toEpochDay() % quotes.size).toInt()]
