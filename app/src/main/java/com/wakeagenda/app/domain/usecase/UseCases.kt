package com.wakeagenda.app.domain.usecase

import com.wakeagenda.app.analytics.Analytics
import com.wakeagenda.app.calendar.CalendarLock
import com.wakeagenda.app.calendar.CalendarTwoWay
import com.wakeagenda.app.calendar.CalendarWriteResult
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
    private val analytics: Analytics,
) {
    suspend operator fun invoke(alarm: Alarm): Long {
        val id = repository.upsert(alarm)
        val saved = alarm.copy(id = id)
        if (saved.enabled) scheduler.schedule(saved) else scheduler.cancel(id)
        // Señal de activación para Google Ads (primera_alarma una sola vez; ver docs/ANALYTICS.md).
        analytics.alarmaGuardada()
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
     * Un evento importado del móvil que se edita se cambia también en su calendario original; [onCalendarResult] dice
     * si llegó allí.
     */
    suspend operator fun invoke(
        event: Event,
        calendarIds: Set<Long>? = null,
        onCalendarResult: (CalendarWriteResult) -> Unit = {},
    ): Long {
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
        if (previous != null && base.externalId?.startsWith("cal:") == true) {
            return CalendarLock.mutex.withLock {
                val id = repository.upsert(base)
                scheduler.schedule(base.copy(id = id))
                val result = try {
                    calendar.updateImported(previous, base)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    CalendarWriteResult.FAILED
                }
                onCalendarResult(result)
                id
            }
        }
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
    /**
     * Borra el evento de la agenda y también del calendario del móvil (el original si es importado, sus copias si se
     * creó aquí). El resultado dice si el borrado llegó al calendario del móvil; el de la agenda se hace siempre.
     */
    suspend operator fun invoke(id: Long): CalendarWriteResult {
        scheduler.cancel(id)
        return CalendarLock.mutex.withLock {
            val event = repository.getEvent(id)
            var result = CalendarWriteResult.NOTHING
            // Un evento importado sigue en el calendario del móvil: se apunta para que la sincronización no lo traiga de nuevo.
            event?.externalId?.takeIf { it.startsWith("cal:") }?.let {
                prefs.dismissImport(it)
                // Y se borra también del calendario original (si el permiso y el calendario lo permiten).
                result = attempt { calendar.deleteImported(event) }
            }
            if (event != null && event.calendarLinks.isNotEmpty()) {
                val links = attempt { calendar.deleteLinked(event) }
                if (result == CalendarWriteResult.NOTHING || links.needsNotice) result = links
            }
            repository.delete(id)
            result
        }
    }
}

/** Ejecuta una escritura en el calendario del móvil sin que un fallo del sistema impida el resto. */
private suspend fun attempt(block: suspend () -> CalendarWriteResult): CalendarWriteResult =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: SecurityException) {
        CalendarWriteResult.NO_PERMISSION
    } catch (e: Exception) {
        CalendarWriteResult.FAILED
    }

private fun localDay(millis: Long): Long =
    java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()

/** Borra una sola ocurrencia (la de [epochDay]) de un evento que se repite; el resto de la serie sigue igual. */
class DeleteEventOccurrenceUseCase @Inject constructor(
    private val repository: EventRepository,
    private val scheduler: EventReminderScheduler,
    private val calendar: CalendarTwoWay,
) {
    /** El resultado dice si la fecha también se quitó del calendario original (en eventos importados). */
    suspend operator fun invoke(id: Long, epochDay: Long): CalendarWriteResult {
        val event = repository.getEvent(id) ?: return CalendarWriteResult.NOTHING
        var result = CalendarWriteResult.NOTHING
        if (event.externalId?.startsWith("cal:") == true) {
            CalendarLock.mutex.withLock {
                // La fecha queda excluida en WakeAgenda aunque el calendario original no se pueda modificar.
                result = attempt { calendar.deleteImportedDay(event, epochDay) }
            }
        }
        val updated = event.copy(excludedDays = event.excludedDays + epochDay)
        repository.upsert(updated)
        scheduler.schedule(updated)
        return result
    }
}
