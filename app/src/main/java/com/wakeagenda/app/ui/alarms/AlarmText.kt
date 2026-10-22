package com.wakeagenda.app.ui.alarms

import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.DaysMask
import com.wakeagenda.app.domain.model.RepeatMode
import com.wakeagenda.app.alarm.NextAlarmCalculator
import com.wakeagenda.app.ui.util.relativeLabel
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime

val shortDayNames = listOf("L", "M", "X", "J", "V", "S", "D")
private val dayNames = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")

fun Alarm.timeText(): String = "%02d:%02d".format(hour, minute)

fun Alarm.repeatSummary(): String = when (repeatMode) {
    RepeatMode.ONCE -> dateEpochDay?.let {
        val d = java.time.LocalDate.ofEpochDay(it)
        if (d.isBefore(java.time.LocalDate.now())) "Fecha pasada" else d.relativeLabel()
    } ?: "Una vez"
    RepeatMode.DAILY -> "Todos los días"
    RepeatMode.WEEKDAYS -> "Lun a vie"
    RepeatMode.WEEKENDS -> "Sáb y dom"
    RepeatMode.CUSTOM -> {
        val days = DayOfWeek.entries.filter { DaysMask.has(customDaysMask, it) }
        if (days.isEmpty()) "Una vez" else days.joinToString(" · ") { dayNames[it.value - 1] }
    }
}

/** Texto del editor: cuándo sonará la alarma la próxima vez (hoy si la hora aún no ha pasado, si no mañana o el siguiente día válido). */
fun Alarm.nextRingText(now: ZonedDateTime = ZonedDateTime.now()): String {
    val next = NextAlarmCalculator.next(this, now)
        ?: return if (repeatMode == RepeatMode.ONCE) "Esa fecha y hora ya han pasado" else "Elige al menos un día"
    val minutes = Duration.between(now, next).toMinutes().coerceAtLeast(1)
    val remaining = formatRemaining(minutes)
    return "Sonará en $remaining · ${next.toLocalDate().relativeLabel(now.toLocalDate())}"
}

/** «25 min», «7 h 2 min»; a partir de 24 horas, en días y horas: «1 día y 6 horas». */
fun formatRemaining(minutes: Long): String {
    if (minutes < 60) return "$minutes min"
    if (minutes < 24 * 60) return "${minutes / 60} h ${minutes % 60} min"
    val days = minutes / (24 * 60)
    val hours = (minutes % (24 * 60)) / 60
    val d = if (days == 1L) "1 día" else "$days días"
    return when (hours) {
        0L -> d
        1L -> "$d y 1 hora"
        else -> "$d y $hours horas"
    }
}
