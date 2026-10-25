package com.wakeagenda.app.ui.alarms

import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.DaysMask
import com.wakeagenda.app.domain.model.RepeatMode
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.alarm.NextAlarmCalculator
import com.wakeagenda.app.ui.util.relativeLabel
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime

val shortDayNames: List<String>
    get() = listOf(tr("L", "M", "L", "M", "L"), tr("M", "T", "M", "D", "M"), tr("X", "W", "M", "M", "M"), tr("J", "T", "J", "D", "G"), tr("V", "F", "V", "F", "V"), tr("S", "S", "S", "S", "S"), tr("D", "S", "D", "S", "D"))
private val dayNames: List<String>
    get() = listOf(tr(
        "Lun",
        "Mon",
        "Lun",
        "Mo",
        "Lun",
    ), tr(
        "Mar",
        "Tue",
        "Mar",
        "Di",
        "Mar",
    ), tr(
        "Mié",
        "Wed",
        "Mer",
        "Mi",
        "Mer",
    ), tr(
        "Jue",
        "Thu",
        "Jeu",
        "Do",
        "Gio",
    ), tr(
        "Vie",
        "Fri",
        "Ven",
        "Fr",
        "Ven",
    ), tr(
        "Sáb",
        "Sat",
        "Sam",
        "Sa",
        "Sab",
    ), tr(
        "Dom",
        "Sun",
        "Dim",
        "So",
        "Dom",
    ))

fun Alarm.timeText(): String = "%02d:%02d".format(hour, minute)

fun Alarm.repeatSummary(): String = when (repeatMode) {
    RepeatMode.ONCE -> dateEpochDay?.let {
        val d = java.time.LocalDate.ofEpochDay(it)
        if (d.isBefore(java.time.LocalDate.now())) tr(
            "Fecha pasada",
            "Date has passed",
            "La date est passée",
            "Das Datum ist vorbei",
            "La data è passata",
        ) else d.relativeLabel()
    } ?: tr("Una vez", "Once", "Une fois", "Einmalig", "Una volta")
    RepeatMode.DAILY -> tr("Todos los días", "Every day", "Tous les jours", "Täglich", "Tutti i giorni")
    RepeatMode.WEEKDAYS -> tr("Lun a vie", "Mon to Fri", "Lun à ven", "Mo bis Fr", "Lun a ven")
    RepeatMode.WEEKENDS -> tr("Sáb y dom", "Sat and Sun", "Sam et dim", "Sa und So", "Sab e dom")
    RepeatMode.EVERY -> com.wakeagenda.app.domain.model.Recurrence.everyLabel(repeatUnit, repeatEvery)
    RepeatMode.CUSTOM -> {
        val days = DayOfWeek.entries.filter { DaysMask.has(customDaysMask, it) }
        if (days.isEmpty()) tr("Una vez", "Once", "Une fois", "Einmalig", "Una volta") else days.joinToString(" · ") { dayNames[it.value - 1] }
    }
}

/** Texto del editor: cuándo sonará la alarma la próxima vez (hoy si la hora aún no ha pasado, si no mañana o el siguiente día válido). */
fun Alarm.nextRingText(now: ZonedDateTime = ZonedDateTime.now()): String {
    val next = NextAlarmCalculator.next(this, now)
        ?: return when (repeatMode) {
            RepeatMode.ONCE -> tr(
                "Esa fecha y hora ya han pasado",
                "That date and time have already passed",
                "Cette date et cette heure sont déjà passées",
                "Dieses Datum und diese Uhrzeit sind bereits vorbei",
                "Quella data e quell’ora sono già passate",
            )
            RepeatMode.EVERY -> tr(
                "La repetición ya ha terminado",
                "The repetition has already ended",
                "La répétition est déjà terminée",
                "Die Wiederholung ist bereits beendet",
                "La ripetizione è già terminata",
            )
            else -> tr(
                "Elige al menos un día",
                "Pick at least one day",
                "Choisis au moins un jour",
                "Wähle mindestens einen Tag",
                "Scegli almeno un giorno",
            )
        }
    val minutes = Duration.between(now, next).toMinutes().coerceAtLeast(1)
    val remaining = formatRemaining(minutes)
    return tr(
        "Sonará en $remaining",
        "Rings in $remaining",
        "Sonne dans $remaining",
        "Klingelt in $remaining",
        "Suona tra $remaining",
    ) + " · ${next.toLocalDate().relativeLabel(now.toLocalDate())}"
}

/** «25 min», «7 h 2 min»; a partir de 24 horas, en días y horas: «1 día y 6 horas». */
fun formatRemaining(minutes: Long): String {
    if (minutes < 60) return "$minutes min"
    if (minutes < 24 * 60) return "${minutes / 60} h ${minutes % 60} min"
    val days = minutes / (24 * 60)
    val hours = (minutes % (24 * 60)) / 60
    val d = if (days == 1L) tr("1 día", "1 day", "1 jour", "1 Tag", "1 giorno") else tr("$days días", "$days days", "$days jours", "$days Tage", "$days giorni")
    return when (hours) {
        0L -> d
        1L -> tr("$d y 1 hora", "$d and 1 hour", "$d et 1 heure", "$d und 1 Stunde", "$d e 1 ora")
        else -> tr("$d y $hours horas", "$d and $hours hours", "$d et $hours heures", "$d und $hours Stunden", "$d e $hours ore")
    }
}
