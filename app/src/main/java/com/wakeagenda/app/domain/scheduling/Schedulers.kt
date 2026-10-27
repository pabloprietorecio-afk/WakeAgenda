package com.wakeagenda.app.domain.scheduling

import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.Event

/** Programa/cancela alarmas en el sistema. La implementación vive en la capa de framework. */
interface AlarmScheduler {
    fun schedule(alarm: Alarm)
    fun cancel(alarmId: Long)
    fun scheduleSnooze(alarmId: Long, delayMinutes: Int)
    fun cancelSnooze(alarmId: Long)
}

interface EventReminderScheduler {
    fun schedule(event: Event)
    fun cancel(eventId: Long)
    /** Vuelve a avisar de la ocurrencia [occurrenceMillis] dentro de [delayMinutes] minutos (botón «Suspender»). */
    fun snooze(eventId: Long, occurrenceMillis: Long, delayMinutes: Int)
}
