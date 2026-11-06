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
        // Las ocurrencias borradas de una serie solo se mantienen si la serie sigue siendo la misma (mismo día de
        // inicio y misma repetición); si no, las fechas ya no corresponden y se vuelve a empezar sin excepciones.
        val sameSeries = previous != null && previous.repeat == event.repeat && previous.repeatEvery == event.repeatEvery &&
            localDay(previous.startMillis) == localDay(event.startMillis)
        val base = event.copy(
            calendarLinks = previous?.calendarLinks ?: event.calendarLinks,
            externalId = event.externalId ?: previous?.externalId,
            excludedDays = if (sameSeries) previous!!.excludedDays else emptySet(),
            // La pantalla de edición no la cambia: se conserva la del calendario original.
            timeZone = event.timeZone ?: previous?.timeZone,
            endTimeZone = event.endTimeZone ?: previous?.endTimeZone,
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
    private val prefs: com.wakeagenda.app.data.prefs.UserPrefs,
) {
    suspend operator fun invoke(id: Long) {
        scheduler.cancel(id)
        CalendarLock.mutex.withLock {
            val event = repository.getEvent(id)
            // Un evento importado sigue en el calendario del móvil: se apunta para que la sincronización no lo traiga de nuevo.
            event?.externalId?.takeIf { it.startsWith("cal:") }?.let {
                prefs.dismissImport(it)
                // Y se borra también del calendario original (si el permiso y el calendario lo permiten).
                try {
                    calendar.deleteImported(event)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Sin permiso o en un calendario de solo lectura: basta con ignorarlo en WakeAgenda.
                }
            }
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

private fun localDay(millis: Long): Long =
    java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()

/** Borra una sola ocurrencia (la de [epochDay]) de un evento que se repite; el resto de la serie sigue igual. */
class DeleteEventOccurrenceUseCase @Inject constructor(
    private val repository: EventRepository,
    private val scheduler: EventReminderScheduler,
    private val calendar: CalendarTwoWay,
) {
    suspend operator fun invoke(id: Long, epochDay: Long) {
        val event = repository.getEvent(id) ?: return
        if (event.externalId?.startsWith("cal:") == true) {
            CalendarLock.mutex.withLock {
                try {
                    calendar.deleteImportedDay(event, epochDay)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // La fecha queda excluida en WakeAgenda aunque el calendario original no se pueda modificar.
                }
            }
        }
        val updated = event.copy(excludedDays = event.excludedDays + epochDay)
        repository.upsert(updated)
        scheduler.schedule(updated)
    }
}
