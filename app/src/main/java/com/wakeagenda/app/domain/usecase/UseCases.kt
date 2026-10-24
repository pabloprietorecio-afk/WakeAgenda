package com.wakeagenda.app.domain.usecase

import com.wakeagenda.app.calendar.CalendarLock
import com.wakeagenda.app.calendar.CalendarTwoWay
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.domain.scheduling.AlarmScheduler
import com.wakeagenda.app.domain.scheduling.EventReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

class SaveAlarmUseCase @Inject constructor(
    private val repository: AlarmRepository,
    private val scheduler: AlarmScheduler,
) {
    suspend operator fun invoke(alarm: Alarm): Long {
        val id = repository.upsert(alarm)
        val saved = alarm.copy(id = id)
        if (saved.enabled) scheduler.schedule(saved) else scheduler.cancel(id)
        return id
    }
}

class SetAlarmEnabledUseCase @Inject constructor(
    private val repository: AlarmRepository,
    private val scheduler: AlarmScheduler,
) {
    suspend operator fun invoke(alarm: Alarm, enabled: Boolean) {
        val updated = alarm.copy(enabled = enabled)
        repository.upsert(updated)
        if (enabled) scheduler.schedule(updated) else {
            scheduler.cancel(alarm.id)
            scheduler.cancelSnooze(alarm.id)
        }
    }
}

class DeleteAlarmUseCase @Inject constructor(
    private val repository: AlarmRepository,
    private val scheduler: AlarmScheduler,
) {
    suspend operator fun invoke(id: Long) {
        scheduler.cancel(id)
        scheduler.cancelSnooze(id)
        repository.delete(id)
    }
}

/** Máximo de avisos de agenda programados a la vez (ver [RescheduleAllUseCase]). */
const val MAX_EVENT_REMINDERS = 250

class RescheduleAllUseCase @Inject constructor(
    private val alarms: AlarmRepository,
    private val events: EventRepository,
    private val alarmScheduler: AlarmScheduler,
    private val eventScheduler: EventReminderScheduler,
) {
    suspend operator fun invoke() {
        alarms.getEnabledAlarms().forEach(alarmScheduler::schedule)
        // Solo los avisos más próximos: programar miles de eventos importados agotaría el límite de alarmas de Android
        // y dejaría sin aviso a las alarmas y eventos propios. Los demás se programan al irse acercando (al abrir la app).
        events.getUpcoming(System.currentTimeMillis())
            .sortedBy { it.startMillis }
            .take(MAX_EVENT_REMINDERS)
            .forEach { event -> runCatching { eventScheduler.schedule(event) } }
    }
}

class SaveEventUseCase @Inject constructor(
    private val repository: EventRepository,
    private val scheduler: EventReminderScheduler,
    private val calendar: CalendarTwoWay,
) {
    /**
     * Guarda el evento. Con [calendarIds] distinto de null (y un evento creado en la app) se copia también a esos
     * calendarios del móvil y se quita de los que ya no estén en la lista; con null no se toca ningún calendario.
     */
    suspend operator fun invoke(event: Event, calendarIds: Set<Long>? = null): Long {
        // Guardar reemplaza la fila entera: se conservan los datos que la pantalla de edición no maneja
        // (enlace con el calendario del móvil y, en eventos importados, su identificador para no duplicarlos).
        val previous = if (event.id > 0) repository.getEvent(event.id) else null
        val base = event.copy(
            calendarLinks = previous?.calendarLinks ?: event.calendarLinks,
            externalId = event.externalId ?: previous?.externalId,
        )
        if (calendarIds == null || base.externalId != null) {
            val id = repository.upsert(base)
            scheduler.schedule(base.copy(id = id))
            return id
        }
        return CalendarLock.mutex.withLock {
            val id = repository.upsert(base)
            val stored = base.copy(id = id)
            val saved = try {
                calendar.apply(stored, calendarIds)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                stored // el evento ya está guardado; las copias se cuadran en la próxima sincronización
            }
            if (saved.calendarLinks != stored.calendarLinks) repository.upsert(saved)
            scheduler.schedule(saved)
            id
        }
    }
}

class DeleteEventUseCase @Inject constructor(
    private val repository: EventRepository,
    private val scheduler: EventReminderScheduler,
    private val calendar: CalendarTwoWay,
) {
    suspend operator fun invoke(id: Long) {
        scheduler.cancel(id)
        CalendarLock.mutex.withLock {
            val event = repository.getEvent(id)
            if (event != null && event.calendarLinks.isNotEmpty()) {
                try {
                    calendar.deleteLinked(event)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // No impide borrar el evento de la agenda.
                }
            }
            repository.delete(id)
        }
    }
}
