package com.wakeagenda.app.calendar

import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.endTimeMillis
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Enlace entre un evento de WakeAgenda y su copia en un calendario del móvil.
 * [fingerprint] resume título, hora, lugar y notas tal como estaban en la última sincronización: sirve para saber
 * quién cambió después (la app, el calendario del móvil o los dos).
 */
data class CalendarLink(val calendarId: Long, val deviceEventId: Long, val fingerprint: String)

/** Qué hacer con un evento enlazado cuando se compara con su copia del móvil. */
enum class SyncAction {
    /** Iguales: no hay nada que copiar. */
    NONE,

    /** Solo cambió la app: se actualiza la copia del móvil. */
    PUSH,

    /** Cambió el calendario del móvil (o los dos a la vez): se actualiza el evento de la app. */
    PULL,
}

/** Lógica pura (comprobable sin Android) de la sincronización en los dos sentidos. */
object CalendarExport {

    /** Duración de la copia en el móvil: los eventos de WakeAgenda solo tienen hora de inicio. */
    const val DEFAULT_DURATION_MILLIS = 60L * 60 * 1000

    /** Google Calendar admite hasta 5 avisos por evento y como máximo 4 semanas antes. */
    const val MAX_DEVICE_REMINDERS = 5
    const val MAX_DEVICE_REMINDER_MINUTES = 40_320

    /** Avisos de un evento que se pueden escribir en la copia del móvil (los más cercanos al inicio, sin repetidos). */
    fun deviceReminders(minutes: List<Int>, allDay: Boolean = false): List<Int> =
        if (allDay) {
            // En la copia de «todo el día» los avisos se cuentan desde la medianoche, no desde las 9:00 de la app:
            // «a la hora del evento» (0) es -540 («el mismo día a las 9:00»), como los guarda Google Calendar.
            minutes.map { it - com.wakeagenda.app.domain.model.ALL_DAY_START_HOUR * 60 }
                .filter { it in -(24 * 60 - 1)..MAX_DEVICE_REMINDER_MINUTES }.distinct().sorted().take(MAX_DEVICE_REMINDERS)
        } else minutes.filter { it in 0..MAX_DEVICE_REMINDER_MINUTES }.distinct().sorted().take(MAX_DEVICE_REMINDERS)

    /** Duración en formato RFC 2445, el que usa Android para eventos que se repiten (3600 s = 1 h). */
    const val DEFAULT_DURATION_RFC = "P3600S"

    private val untilFormat = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    fun parseLinks(text: String): List<CalendarLink> = text.split(',').mapNotNull { part ->
        val fields = part.split(':')
        if (fields.size != 3) return@mapNotNull null
        val calendar = fields[0].toLongOrNull() ?: return@mapNotNull null
        val device = fields[1].toLongOrNull() ?: return@mapNotNull null
        CalendarLink(calendar, device, fields[2])
    }

    fun formatLinks(links: List<CalendarLink>): String =
        links.joinToString(",") { "${it.calendarId}:${it.deviceEventId}:${it.fingerprint}" }

    /** Huella de lo que se comparte con el calendario del móvil. Ignora espacios sobrantes y nulos. */
    fun fingerprint(title: String?, startMillis: Long, location: String?, description: String?): String {
        val joined = listOf(title.orEmpty().trim(), startMillis.toString(), location.orEmpty().trim(), description.orEmpty().trim())
            .joinToString("\u0000")
        return "%08x".format(joined.hashCode())
    }

    fun fingerprint(event: Event): String = fingerprint(event.title, event.startMillis, event.location, event.description)

    /**
     * [stored] es la huella de la última sincronización, [device] la de la copia del móvil ahora y [app] la del evento
     * de la app ahora. Si los dos cambiaron, gana el calendario del móvil.
     */
    fun decide(stored: String, device: String, app: String): SyncAction = when {
        device == app -> SyncAction.NONE
        device != stored -> SyncAction.PULL
        else -> SyncAction.PUSH
    }

    // ── Huella ampliada (v2): además de título, hora, lugar y notas, incluye la hora de fin, la repetición y los días
    // excluidos. Las huellas antiguas (8 caracteres) se siguen entendiendo y se renuevan en la primera sincronización.

    private const val V2 = "v2"

    /** Las huellas de la primera versión no llevan prefijo. */
    fun isLegacy(fingerprint: String): Boolean = !fingerprint.startsWith(V2)

    /** Resumen estable de una repetición, igual para el evento de la app y para la regla leída del móvil. */
    fun ruleKey(repeat: EventRepeat, every: Int, untilEpochDay: Long?): String =
        if (repeat == EventRepeat.NONE) "" else "${repeat.name}/${every.coerceAtLeast(1)}/${untilEpochDay ?: ""}"

    fun fingerprintV2(
        title: String?, startMillis: Long, endMillis: Long, location: String?, description: String?,
        ruleKey: String, excludedDays: Set<Long>, allDay: Boolean = false,
    ): String {
        // «Todo el día» solo se añade cuando es cierto: así las huellas ya guardadas de los demás eventos no cambian.
        val joined = (listOf(
            title.orEmpty().trim(), startMillis.toString(), endMillis.toString(), location.orEmpty().trim(),
            description.orEmpty().trim(), ruleKey, excludedDays.sorted().joinToString(","),
        ) + if (allDay) listOf("allday") else emptyList()).joinToString("\u0000")
        return V2 + "%08x".format(joined.hashCode())
    }

    fun fingerprintV2(event: Event): String = fingerprintV2(
        event.title, event.startMillis, event.endTimeMillis, event.location, event.description,
        ruleKey(event.repeat, event.repeatEvery, event.repeatUntilEpochDay),
        if (event.repeat == EventRepeat.NONE) emptySet() else event.excludedDays,
        event.allDay,
    )

    /** La huella del formato en que está guardada la anterior ([stored]), para poder compararlas. */
    fun fingerprintLike(stored: String, event: Event): String = if (isLegacy(stored)) fingerprint(event) else fingerprintV2(event)

    /**
     * EXDATE (RFC 2445) con los días excluidos de una serie: cada uno a la hora de inicio del evento, en UTC. Null si no
     * hay ninguno. Sin esto, una ocurrencia borrada en WakeAgenda seguía saliendo en la copia del móvil.
     */
    fun exdate(excludedDays: Set<Long>, startMillis: Long, zone: ZoneId): String? {
        if (excludedDays.isEmpty()) return null
        val time = java.time.Instant.ofEpochMilli(startMillis).atZone(zone).toLocalTime()
        return excludedDays.sorted().joinToString(",") {
            untilFormat.format(LocalDate.ofEpochDay(it).atTime(time).atZone(zone).toInstant())
        }
    }

    /** Regla de repetición (RFC 2445) equivalente a la del evento, o null si no se repite. */
    fun rrule(repeat: EventRepeat, every: Int, untilEpochDay: Long?, zone: ZoneId, allDay: Boolean = false): String? {
        val frequency = when (repeat) {
            EventRepeat.NONE -> return null
            EventRepeat.DAILY -> "DAILY"
            EventRepeat.WEEKLY -> "WEEKLY"
            EventRepeat.MONTHLY -> "MONTHLY"
            EventRepeat.YEARLY -> "YEARLY"
        }
        val rule = StringBuilder("FREQ=$frequency;INTERVAL=${every.coerceAtLeast(1)}")
        if (untilEpochDay != null && allDay) {
            // En los de todo el día el fin de la regla es una fecha sin hora (RFC 2445: del mismo tipo que DTSTART).
            rule.append(";UNTIL=").append(DateTimeFormatter.BASIC_ISO_DATE.format(LocalDate.ofEpochDay(untilEpochDay)))
        } else if (untilEpochDay != null) {
            // Último segundo del último día, en la zona del usuario, expresado en UTC.
            val end = LocalDate.ofEpochDay(untilEpochDay).plusDays(1).atStartOfDay(zone).toInstant().minusSeconds(1)
            rule.append(";UNTIL=").append(untilFormat.format(end))
        }
        return rule.toString()
    }
}
