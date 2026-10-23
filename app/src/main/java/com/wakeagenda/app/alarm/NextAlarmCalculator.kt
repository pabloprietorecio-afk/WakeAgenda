package com.wakeagenda.app.alarm

import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.DaysMask
import com.wakeagenda.app.domain.model.RepeatMode
import com.wakeagenda.app.domain.model.Recurrence
import java.time.LocalDate
import java.time.ZonedDateTime

object NextAlarmCalculator {
    /**
     * Próxima activación estrictamente posterior a [now], o null si la alarma no tiene
     * ningún día válido (p. ej. repetición personalizada sin días).
     */
    fun next(alarm: Alarm, now: ZonedDateTime): ZonedDateTime? {
        if (alarm.repeatMode == RepeatMode.EVERY) {
            val start = LocalDate.ofEpochDay(alarm.dateEpochDay ?: now.toLocalDate().toEpochDay())
            return Recurrence.nextRing(
                start, alarm.repeatUnit, alarm.repeatEvery, alarm.repeatUntilEpochDay,
                alarm.hour, alarm.minute, now,
            )
        }
        val mask = alarm.daysMask
        val fixedDay = alarm.dateEpochDay
        if (alarm.repeatMode == RepeatMode.ONCE && fixedDay != null) {
            val at = LocalDate.ofEpochDay(fixedDay).atTime(alarm.hour, alarm.minute).atZone(now.zone)
            return at.takeIf { it.isAfter(now) }
        }
        if (alarm.repeatMode != RepeatMode.ONCE && mask == 0) return null
        for (offset in 0..7) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            val candidate = date.atTime(alarm.hour, alarm.minute).atZone(now.zone)
            if (!candidate.isAfter(now)) continue
            if (alarm.repeatMode == RepeatMode.ONCE || DaysMask.has(mask, date.dayOfWeek)) return candidate
        }
        return null
    }
}
