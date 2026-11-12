package com.wakeagenda.app.calendar

import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.endTimeMillis

/**
 * Lógica pura (comprobable sin Android) para llevar al calendario original lo que se edita en WakeAgenda de un evento
 * importado: qué campos cambiaron y cuáles se pueden escribir sin estropear el original.
 */
object ImportedEdits {

    /** Las notas se importan recortadas a este largo (ver [CalendarImport.toEvent]). */
    const val IMPORTED_DESCRIPTION_MAX = 500

    /** Campos que el usuario cambió. Las horas se comparan al minuto: el editor no maneja segundos. */
    fun changedFields(previous: Event, edited: Event): Set<DeviceField> = buildSet {
        if (edited.title.trim() != previous.title.trim()) add(DeviceField.TITLE)
        if (edited.location.trim() != previous.location.trim()) add(DeviceField.LOCATION)
        if (edited.description.trim() != previous.description.trim()) add(DeviceField.DESCRIPTION)
        val timing = minute(edited.startMillis) != minute(previous.startMillis) ||
            minute(edited.endTimeMillis) != minute(previous.endTimeMillis) ||
            edited.allDay != previous.allDay
        if (timing) add(DeviceField.TIMING)
        if (repeatKey(edited) != repeatKey(previous)) add(DeviceField.REPEAT)
    }

    fun remindersChanged(previous: Event, edited: Event): Boolean =
        previous.reminders.distinct().sorted() != edited.reminders.distinct().sorted()

    /** Las notas guardadas en la app están recortadas: escribirlas en el original borraría lo que no se trajo. */
    fun descriptionWasCut(previous: Event): Boolean = previous.description.length >= IMPORTED_DESCRIPTION_MAX

    /** Lo que se escribe en el original; [skipped] = algún cambio se queda solo en WakeAgenda. */
    data class Plan(val fields: Set<DeviceField>, val skipped: Boolean)

    /**
     * Qué cambios se pueden escribir en la fila del calendario original, o null si ninguno:
     * - [rowRecurring] y no es una serie importada como tal ([seriesKey] falso): el evento de la app es UNA ocurrencia
     *   de una serie que no se sabe representar; tocar la fila cambiaría todas las fechas.
     * - Una ocurrencia modificada ([rowIsException]) no puede pasar a repetirse.
     * - Unas notas recortadas al importar no se reescriben (se perdería el resto del texto original).
     */
    fun plan(
        changed: Set<DeviceField>,
        rowRecurring: Boolean,
        rowIsException: Boolean,
        seriesKey: Boolean,
        descriptionWasCut: Boolean,
    ): Plan? {
        if (rowRecurring && !seriesKey) return null
        if (rowIsException && DeviceField.REPEAT in changed) return null
        var fields = changed
        var skipped = false
        if (descriptionWasCut && DeviceField.DESCRIPTION in fields) {
            fields = fields - DeviceField.DESCRIPTION
            skipped = true
        }
        // Al cambiar la repetición también hay que reescribir las horas (DTEND / DURATION según se repita o no).
        if (DeviceField.REPEAT in fields) fields = fields + DeviceField.TIMING
        return Plan(fields, skipped)
    }

    private fun minute(millis: Long): Long = Math.floorDiv(millis, 60_000L)

    private fun repeatKey(e: Event): String =
        if (e.repeat == EventRepeat.NONE) "" else "${e.repeat.name}/${e.repeatEvery.coerceAtLeast(1)}/${e.repeatUntilEpochDay ?: ""}"
}
