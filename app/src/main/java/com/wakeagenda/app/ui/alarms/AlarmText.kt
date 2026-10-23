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
    get() = listOf(tr("L", "M"), tr("M", "T"), tr("X", "W"), tr("J", "T"), tr("V", "F"), tr("S", "S"), tr("D", "S"))
private val dayNames: List<String>
    get() = listOf(tr("Lun", "Mon"), tr("Mar", "Tue"), tr("Mié", "Wed"), tr("Jue", "Thu"), tr("Vie", "Fri"), tr("Sáb", "Sat"), tr("Dom", "Sun"))

fun Alarm.timeText(): String = "%02d:%02d".format(hour, minute)

fun Alarm.repeatSummary(): String = when (repeatMode) {
    RepeatMode.ONCE -> dateEpochDay?.let {
        val d = java.time.LocalDate.ofEpochDay(it)
        if (d.isBefore(java.time.LocalDate.now())) tr("Fecha pasada", "Date has passed") else d.relativeLabel()
    } ?: tr("Una vez", "Once")
    RepeatMode.DAILY -> tr("Todos los días", "Every day")
    RepeatMode.WEEKDAYS -> tr("Lun a vie", "Mon to Fri")
    RepeatMode.WEEKENDS -> tr("Sáb y dom", "Sat and Sun")
    RepeatMode.EVERY -> com.wakeagenda.app.domain.model.Recurrence.everyLabel(repeatUnit, repeatEvery)
    RepeatMode.CUSTOM -> {
        val days = DayOfWeek.entries.filter { DaysMask.has(customDaysMask, it) }
        if (days.isEmpty()) tr("Una vez", "Once") else days.joinToString(" · ") { dayNames[it.value - 1] }
    }
}

/** Texto del editor: cuándo sonará la alarma la próxima vez (hoy si la hora aún no ha pasado, si no mañana o el siguiente día válido). */
fun Alarm.nextRingText(now: ZonedDateTime = ZonedDateTime.now()): String {
    val next = NextAlarmCalculator.next(this, now)
        ?: return when (repeatMode) {
            RepeatMode.ONCE -> tr("Esa fecha y hora ya han pasado", "That date and time have already passed")
            RepeatMode.EVERY -> tr("La repetición ya ha terminado", "The repetition has already ended")
            else -> tr("Elige al menos un día", "Pick at least one day")
        }
    val minutes = Duration.between(now, next).toMinutes().coerceAtLeast(1)
    val remaining = formatRemaining(minutes)
    return tr("Sonará en $remaining", "Rings in $remaining") + " · ${next.toLocalDate().relativeLabel(now.toLocalDate())}"
}

/** «25 min», «7 h 2 min»; a partir de 24 horas, en días y horas: «1 día y 6 horas». */
fun formatRemaining(minutes: Long): String {
    if (minutes < 60) return "$minutes min"
    if (minutes < 24 * 60) return "${minutes / 60} h ${minutes % 60} min"
    val days = minutes / (24 * 60)
    val hours = (minutes % (24 * 60)) / 60
    val d = if (days == 1L) tr("1 día", "1 day") else tr("$days días", "$days days")
    return when (hours) {
        0L -> d
        1L -> tr("$d y 1 hora", "$d and 1 hour")
        else -> tr("$d y $hours horas", "$d and $hours hours")
    }
}
