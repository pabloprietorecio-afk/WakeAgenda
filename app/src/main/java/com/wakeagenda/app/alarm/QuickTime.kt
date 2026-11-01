package com.wakeagenda.app.alarm

import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** Cálculos de la «alarma rápida» y el temporizador («sonar dentro de N minutos»). */
object QuickTime {
    /** Duraciones rápidas, en minutos: 1, 5, 10, 15, 30 min y 1 h. */
    val PRESET_MINUTES = listOf(1, 5, 10, 15, 30, 60)

    /** Tope de lo que se puede escribir: 23 h 59 min. */
    const val MAX_MINUTES = 24 * 60 - 1

    /** Minutos totales a partir de horas y minutos escritos; limitado a 1..[MAX_MINUTES]. */
    fun totalMinutes(hours: Int, minutes: Int): Int = (hours.coerceAtLeast(0) * 60 + minutes.coerceAtLeast(0)).coerceIn(1, MAX_MINUTES)

    /**
     * Hora a la que debe sonar una alarma (que solo guarda hora y minuto) para quedar lo más cerca posible de «ahora + [minutes]»:
     * se redondea al minuto más próximo y nunca queda en el pasado.
     */
    fun alarmTime(now: ZonedDateTime, minutes: Int): ZonedDateTime {
        val exact = now.plusMinutes(minutes.toLong())
        var target = exact.truncatedTo(ChronoUnit.MINUTES)
        if (exact.second >= 30) target = target.plusMinutes(1)
        if (!target.isAfter(now)) target = target.plusMinutes(1)
        return target
    }

    /** «1 h 30 min», «45 min», «2 h». */
    fun describe(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> "$m min"
            m == 0 -> "$h h"
            else -> "$h h $m min"
        }
    }

    /** Tiempo restante en pantalla: «MM:SS» o «H:MM:SS». */
    fun clock(remainingMillis: Long): String {
        val total = ((remainingMillis.coerceAtLeast(0L) + 999L) / 1000L)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }
}
