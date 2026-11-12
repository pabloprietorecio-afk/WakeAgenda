package com.wakeagenda.app.calendar

import com.wakeagenda.app.domain.model.withSaneEnd

import android.content.Context
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.domain.scheduling.EventReminderScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Un solo cerrojo para todo lo que toca a la vez la agenda y los calendarios del móvil (importar, copiar, guardar, borrar). */
object CalendarLock {
    val mutex = Mutex()
}

/** Qué pasó al llevar un cambio de WakeAgenda (borrar o editar) al calendario del móvil y, desde él, a Google, Outlook… */
enum class CalendarWriteResult {
    /** Hecho también en el calendario del móvil. */
    DONE,

    /** No había nada que cambiar allí (no estaba enlazado, ya no existía o no cambió nada que compartan). */
    NOTHING,

    /** Falta el permiso para modificar el calendario: el cambio se quedó solo en WakeAgenda. */
    NO_PERMISSION,

    /** El calendario es de solo lectura (Festivos, Cumpleaños, suscripciones…). */
    READ_ONLY,

    /** El cambio no se puede hacer desde aquí (p. ej. una sola fecha de una serie que la app no sabe representar). */
    UNSUPPORTED,

    /** El sistema no dejó escribir: se quedó solo en WakeAgenda. */
    FAILED;

    /** El cambio no llegó al calendario del móvil y conviene decírselo al usuario. */
    val needsNotice: Boolean get() = this != DONE && this != NOTHING
}

/** El evento está unido a un calendario del móvil (importado de él o copiado en él): borrarlo o editarlo le afecta. */
val Event.touchesPhoneCalendar: Boolean
    get() = externalId?.startsWith("cal:") == true || calendarLinks.isNotEmpty()

/**
 * Sincronización en los dos sentidos de los eventos creados en WakeAgenda con los calendarios del móvil
 * (y, a través de ellos, con Google Calendar, Outlook…).
 *
 * - Al guardar un evento se crea, actualiza o quita su copia en cada calendario elegido ([apply]); al borrarlo se
 *   borran sus copias ([deleteLinked]).
 * - [reconcile] compara cada evento con sus copias: si solo cambió la app, se actualiza la copia; si cambió la copia
 *   (o las dos a la vez), se actualiza el evento de la app; si se borró la copia, se borra el evento.
 * - Los eventos importados del móvil (externalId «cal:…») no se tocan aquí: siguen siendo de solo lectura.
 *
 * Quien llama debe tener [CalendarLock].
 */
@Singleton
class CalendarTwoWay @Inject constructor(
    @ApplicationContext private val context: Context,
    private val source: DeviceCalendarSource,
    private val writer: DeviceCalendarWriter,
    private val events: EventRepository,
    private val reminders: EventReminderScheduler,
) {

    /** Ids (del móvil) de las copias de eventos de la app: al importar hay que saltárselas para no duplicar. */
    suspend fun linkedDeviceEventIds(): Set<Long> =
        events.getLinked().flatMap { CalendarExport.parseLinks(it.calendarLinks) }.map { it.deviceEventId }.toSet()

    /**
     * Deja el evento (ya guardado, con id) copiado exactamente en los calendarios [wanted]: crea las copias que
     * faltan, actualiza las que ya existen y borra las de calendarios que se desmarcaron. Devuelve el evento con
     * sus enlaces al día; la persistencia la hace quien llama.
     */
    suspend fun apply(event: Event, wanted: Set<Long>): Event {
        val fingerprint = CalendarExport.fingerprintV2(event)
        val links = CalendarExport.parseLinks(event.calendarLinks)
        val result = mutableListOf<CalendarLink>()
        for (link in links) {
            if (link.calendarId in wanted) {
                when {
                    writer.update(link.deviceEventId, event) -> result += link.copy(fingerprint = fingerprint)
                    // Si la copia ya no existe se vuelve a crear; si solo falló la escritura se conserva para reintentar.
                    link.deviceEventId !in writer.readSafely(listOf(link.deviceEventId)) ->
                        writer.insert(link.calendarId, event)?.let { result += CalendarLink(link.calendarId, it, fingerprint) }
                    else -> result += link
                }
            } else {
                if (!writer.delete(link.deviceEventId)) result += link // no se pudo quitar: se reintentará al volver a guardar
            }
        }
        for (calendarId in wanted - links.map { it.calendarId }.toSet()) {
            writer.insert(calendarId, event)?.let { result += CalendarLink(calendarId, it, fingerprint) }
        }
        // Con copias en el móvil, la tarea en segundo plano mantiene la sincronización aunque la app esté cerrada.
        if (result.isNotEmpty()) CalendarBackgroundSync.schedule(context)
        return event.copy(calendarLinks = CalendarExport.formatLinks(result))
    }

    /** Borra las copias de un evento que se elimina de la app. Lo que no se pueda borrar se deja (no bloquea el borrado). */
    suspend fun deleteLinked(event: Event): CalendarWriteResult {
        val links = CalendarExport.parseLinks(event.calendarLinks)
        if (links.isEmpty()) return CalendarWriteResult.NOTHING
        if (!writer.hasWritePermission()) return CalendarWriteResult.NO_PERMISSION
        val failed = links.filterNot { writer.delete(it.deviceEventId) }.map { it.deviceEventId }
        if (failed.isEmpty()) return CalendarWriteResult.DONE
        // Si una copia ya no estaba (borrada antes en el móvil), no es un fallo.
        val stillThere = writer.readSafely(failed)
        return if (stillThere.isEmpty()) CalendarWriteResult.DONE else CalendarWriteResult.FAILED
    }

    /**
     * Borra en el calendario original un evento importado que el usuario elimina de WakeAgenda, como lo haría la app de
     * Google Calendar:
     * - un evento suelto o una serie importada como tal: se borra entero;
     * - una ocurrencia modificada de una serie: se cancela (borrarla haría reaparecer la ocurrencia original);
     * - una ocurrencia suelta de una serie que la app no sabe representar: se cancela solo esa fecha.
     * Los calendarios de solo lectura (festivos, cumpleaños, suscripciones) no lo permiten: la sincronización deja de
     * traerlo porque queda en la lista de ignorados.
     */
    suspend fun deleteImported(event: Event): CalendarWriteResult {
        val deviceId = CalendarImport.deviceEventIdOf(event.externalId) ?: return CalendarWriteResult.NOTHING
        if (!writer.hasWritePermission()) return CalendarWriteResult.NO_PERMISSION
        val row = writer.read(listOf(deviceId))[deviceId] ?: return CalendarWriteResult.NOTHING // ya no estaba
        if (!isWritable(row.calendarId)) return CalendarWriteResult.READ_ONLY
        val ok = when {
            row.isException -> writer.cancelException(deviceId)
            row.rrule.isNullOrBlank() || CalendarImport.isSeriesKey(event.externalId) -> writer.delete(deviceId)
            else -> {
                val begin = CalendarImport.instanceBeginOf(event.externalId)
                if (begin != null) writer.cancelInstance(deviceId, begin) else false
            }
        }
        return if (ok) CalendarWriteResult.DONE else CalendarWriteResult.FAILED
    }

    /** Quita del calendario original una sola fecha de una serie importada. */
    suspend fun deleteImportedDay(event: Event, epochDay: Long): CalendarWriteResult {
        val deviceId = CalendarImport.deviceEventIdOf(event.externalId) ?: return CalendarWriteResult.NOTHING
        if (!writer.hasWritePermission()) return CalendarWriteResult.NO_PERMISSION
        val row = writer.read(listOf(deviceId))[deviceId] ?: return CalendarWriteResult.NOTHING
        if (!isWritable(row.calendarId)) return CalendarWriteResult.READ_ONLY
        if (row.rrule.isNullOrBlank()) return CalendarWriteResult.NOTHING // en el original ya no se repite
        // Lo normal (y lo que hace Google Calendar) es cancelar esa ocurrencia; si no se encuentra, se excluye la fecha.
        val begin = writer.instanceBegin(deviceId, epochDay)
        val ok = if (begin != null) writer.cancelInstance(deviceId, begin) else writer.excludeDay(deviceId, epochDay)
        return if (ok) CalendarWriteResult.DONE else CalendarWriteResult.FAILED
    }

    /**
     * Lleva al calendario original lo que el usuario cambió en WakeAgenda de un evento importado ([previous] era como
     * estaba guardado y [edited] como queda). Solo se escriben los campos que cambiaron: así no se pisan los que la app
     * guarda recortados (notas largas) o adaptados (avisos personalizados). Sin esto, la siguiente sincronización
     * devolvía el evento a como estaba en el calendario y el cambio se perdía.
     */
    suspend fun updateImported(previous: Event, edited: Event): CalendarWriteResult {
        val deviceId = CalendarImport.deviceEventIdOf(previous.externalId) ?: return CalendarWriteResult.NOTHING
        val changed = ImportedEdits.changedFields(previous, edited)
        val reminders = ImportedEdits.remindersChanged(previous, edited)
        if (changed.isEmpty() && !reminders) return CalendarWriteResult.NOTHING
        if (!writer.hasWritePermission()) return CalendarWriteResult.NO_PERMISSION
        val row = writer.read(listOf(deviceId))[deviceId] ?: return CalendarWriteResult.NOTHING
        if (!isWritable(row.calendarId)) return CalendarWriteResult.READ_ONLY
        val plan = ImportedEdits.plan(
            changed = changed,
            rowRecurring = !row.rrule.isNullOrBlank(),
            rowIsException = row.isException,
            seriesKey = CalendarImport.isSeriesKey(previous.externalId),
            descriptionWasCut = ImportedEdits.descriptionWasCut(previous),
        ) ?: return CalendarWriteResult.UNSUPPORTED
        if (plan.fields.isEmpty() && !reminders) return CalendarWriteResult.UNSUPPORTED
        val ok = writer.update(deviceId, edited, plan.fields, withReminders = reminders)
        return when {
            !ok -> CalendarWriteResult.FAILED
            plan.skipped -> CalendarWriteResult.UNSUPPORTED
            else -> CalendarWriteResult.DONE
        }
    }

    /** Se puede escribir en el calendario (si no aparece en la lista, se intenta igualmente). */
    private suspend fun isWritable(calendarId: Long): Boolean =
        source.calendars().firstOrNull { it.id == calendarId }?.writable ?: true

    /** Resultado de [reconcile]: eventos actualizados desde el móvil, copias actualizadas y eventos borrados. */
    data class Outcome(val pulled: Int = 0, val pushed: Int = 0, val deleted: Int = 0)

    suspend fun reconcile(zone: ZoneId = ZoneId.systemDefault()): Outcome {
        val linked = events.getLinked().filter { it.externalId == null }
        if (linked.isEmpty()) return Outcome()
        val calendarIds = source.calendars().map { it.id }.toSet()
        // Sin ningún calendario lo normal es un fallo pasajero del sistema: no se sueltan enlaces ni se borra nada.
        if (calendarIds.isEmpty()) return Outcome()
        val allLinks = linked.flatMap { CalendarExport.parseLinks(it.calendarLinks) }
        val rows = writer.read(allLinks.map { it.deviceEventId })
        // Si no aparece ninguna copia de varias, lo normal es que la cuenta se esté resincronizando, no que el usuario
        // las haya borrado todas: no se borra nada en ese caso (se vuelve a mirar en la próxima sincronización).
        val suspiciousGap = allLinks.size >= GAP_GUARD_MIN && rows.isEmpty()

        var pulled = 0
        var pushed = 0
        var deleted = 0
        for (original in linked) {
            var current = original
            val newLinks = mutableListOf<CalendarLink>()
            var goneFromDevice = false
            for (link in CalendarExport.parseLinks(original.calendarLinks)) {
                val row = rows[link.deviceEventId]
                if (row == null) {
                    when {
                        link.calendarId !in calendarIds -> Unit // el calendario ya no está (cuenta quitada): se suelta el enlace, el evento se queda
                        suspiciousGap -> newLinks += link
                        else -> goneFromDevice = true
                    }
                    continue
                }
                val device = deviceFields(row, zone)
                val legacy = CalendarExport.isLegacy(link.fingerprint)
                val deviceFingerprint = if (legacy) {
                    CalendarExport.fingerprint(device.title, device.startMillis, device.location, device.description)
                } else {
                    CalendarExport.fingerprintV2(device.title, device.startMillis, device.endMillis, device.location, device.description, device.ruleKey, device.excluded, device.allDay)
                }
                val appFingerprint = CalendarExport.fingerprintLike(link.fingerprint, current)
                var action = CalendarExport.decide(link.fingerprint, deviceFingerprint, appFingerprint)
                // Copias hechas antes de la huella ampliada: aunque título, hora, lugar y notas coincidan, se vuelven a escribir
                // una vez para que lleven también la hora de fin, la repetición, los días borrados y los avisos del evento.
                if (legacy && action == SyncAction.NONE) action = SyncAction.PUSH
                when (action) {
                    SyncAction.NONE -> newLinks += link.copy(fingerprint = appFingerprint)
                    SyncAction.PUSH ->
                        if (writer.update(link.deviceEventId, current)) {
                            pushed++
                            newLinks += link.copy(fingerprint = CalendarExport.fingerprintV2(current))
                        } else newLinks += link // sin permiso de escritura o fallo: se reintenta luego
                    SyncAction.PULL -> {
                        current = current.copy(
                            title = device.title,
                            startMillis = device.startMillis,
                            location = device.location,
                            description = device.description,
                            // Si cambió la hora o el lugar, la previsión del tiempo guardada ya no vale.
                            weatherUpdatedAt = if (current.startMillis != device.startMillis || current.location != device.location) 0L else current.weatherUpdatedAt,
                        )
                        // Con la huella ampliada también se traen la hora de fin y la repetición (si la regla del móvil
                        // no se puede representar aquí, se conserva la de la app).
                        if (!legacy) {
                            current = current.copy(endMillis = device.pulledEndMillis(current), allDay = device.allDay)
                            if (device.rule != null || device.ruleKey.isEmpty()) {
                                val rule = device.rule
                                current = current.copy(
                                    repeat = rule?.repeat ?: EventRepeat.NONE,
                                    repeatEvery = rule?.every ?: 1,
                                    repeatUntilEpochDay = rule?.untilEpochDay,
                                    excludedDays = if (rule == null) emptySet() else device.excluded,
                                )
                            }
                        }
                        current = current.withSaneEnd()
                        pulled++
                        newLinks += link.copy(fingerprint = CalendarExport.fingerprintLike(link.fingerprint, current))
                    }
                }
            }
            if (goneFromDevice && newLinks.isEmpty()) {
                try {
                    reminders.cancel(original.id)
                    events.delete(original.id)
                    deleted++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Se reintenta en la próxima sincronización.
                }
                continue
            }
            val updated = current.copy(calendarLinks = CalendarExport.formatLinks(newLinks))
            if (updated != original) {
                events.upsert(updated)
                if (updated.startMillis != original.startMillis || updated.title != original.title) {
                    try {
                        reminders.schedule(updated)
                    } catch (e: RuntimeException) {
                        // Límite de alarmas del sistema: se reprograma al reabrir la app.
                    }
                }
            }
        }
        return Outcome(pulled, pushed, deleted)
    }

    /**
     * Lo que la copia del móvil comparte con el evento. [endMillis] es el fin efectivo (el indicado, el inicio más la
     * duración, o una hora si no consta); [rule] la repetición si se puede representar, y [ruleKey] su resumen
     * («» = no se repite, «raw:…» = regla que la app no puede representar).
     */
    private class DeviceFields(
        val title: String, val startMillis: Long, val endMillis: Long, val location: String, val description: String,
        val rule: SeriesRule?, val ruleKey: String, val excluded: Set<Long>, val allDay: Boolean = false,
    ) {
        /** Fin que se guarda en el evento: 0 si es la duración por defecto de una hora. */
        fun pulledEndMillis(current: Event): Long =
            if (endMillis - startMillis == com.wakeagenda.app.domain.model.DEFAULT_EVENT_DURATION_MILLIS) 0L else endMillis
    }

    private fun deviceFields(row: DeviceEventRow, zone: ZoneId): DeviceFields {
        val start = CalendarImport.startMillis(RawInstance(row.id, row.title, row.beginMillis, row.allDay, row.location, row.description), zone)
        val durationMillis = CalendarImport.parseDurationMillis(row.duration)
        val rrule = row.rrule?.takeIf { it.isNotBlank() }
        // En los que se repiten, la duración la da DURATION: el DTEND que traen algunos calendarios no es el fin de cada
        // ocurrencia (con él, un cumpleaños anual «duraba» años y llenaba todos los días de la agenda).
        val deviceEnd = if (rrule != null) 0L else row.endMillis
        val end = when {
            // Todo el día: hasta la medianoche (en tu zona) tras su último día, igual que se guarda en la app.
            row.allDay -> CalendarImport.allDayEndMillis(row.beginMillis, deviceEnd, durationMillis, zone)
            deviceEnd > row.beginMillis -> start + (deviceEnd - row.beginMillis)
            durationMillis > 0 -> start + durationMillis
            else -> start + com.wakeagenda.app.domain.model.DEFAULT_EVENT_DURATION_MILLIS
        }
        val startDate = java.time.Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
        val rule = rrule?.let { CalendarImport.parseRule(it, startDate, zone, row.allDay) }
        val ruleKey = when {
            rrule == null -> ""
            rule != null -> CalendarExport.ruleKey(rule.repeat, rule.every, rule.untilEpochDay)
            else -> "raw:$rrule"
        }
        val excluded = if (rule == null) emptySet() else CalendarImport.parseExdates(row.exdate, zone, row.allDay)
        return DeviceFields(row.title.orEmpty().trim(), start, end, row.location.orEmpty().trim(), row.description.orEmpty().trim(), rule, ruleKey, excluded, row.allDay)
    }

    private suspend fun DeviceCalendarWriter.readSafely(ids: List<Long>): Set<Long> =
        try {
            read(ids).keys
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ids.toSet() // si no se puede leer se supone que sigue ahí: no se duplica
        }

    private companion object {
        const val GAP_GUARD_MIN = 3
    }
}
