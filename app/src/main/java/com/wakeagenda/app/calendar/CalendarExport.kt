package com.wakeagenda.app.calendar

import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventRepeat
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
    fun deviceReminders(minutes: List<Int>): List<Int> =
        minutes.filter { it in 0..MAX_DEVICE_REMINDER_MINUTES }.distinct().sorted().take(MAX_DEVICE_REMINDERS)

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

    /** Regla de repetición (RFC 2445) equivalente a la del evento, o null si no se repite. */
    fun rrule(repeat: EventRepeat, every: Int, untilEpochDay: Long?, zone: ZoneId): String? {
        val frequency = when (repeat) {
            EventRepeat.NONE -> return null
            EventRepeat.DAILY -> "DAILY"
            EventRepeat.WEEKLY -> "WEEKLY"
            EventRepeat.MONTHLY -> "MONTHLY"
            EventRepeat.YEARLY -> "YEARLY"
        }
        val rule = StringBuilder("FREQ=$frequency;INTERVAL=${every.coerceAtLeast(1)}")
        if (untilEpochDay != null) {
            // Último segundo del último día, en la zona del usuario, expresado en UTC.
            val end = LocalDate.ofEpochDay(untilEpochDay).plusDays(1).atStartOfDay(zone).toInstant().minusSeconds(1)
            rule.append(";UNTIL=").append(untilFormat.format(end))
        }
        return rule.toString()
    }
}
