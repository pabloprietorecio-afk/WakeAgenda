package com.wakeagenda.app.calendar

import com.wakeagenda.app.domain.model.Event
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Una ocurrencia de evento leída del calendario del móvil. */
data class RawInstance(
    val eventId: Long,
    val title: String?,
    val beginMillis: Long,
    val allDay: Boolean,
    val location: String?,
    val description: String?,
)

data class DeviceCalendar(val id: Long, val name: String, val account: String)

/** Conversión (pura y comprobable) de los eventos del calendario del móvil a eventos de WakeAgenda. */
object CalendarImport {

    const val ALL_DAY_HOUR = 9
    const val DEFAULT_REMINDER_MINUTES = 15

    /**
     * Los eventos de «todo el día» vienen a medianoche UTC del día en cuestión (no de tu zona). Se pasan a
     * ese mismo día en tu zona a las 9:00 para que salgan en la fecha correcta y con un aviso razonable.
     */
    fun startMillis(raw: RawInstance, zone: ZoneId): Long =
        if (raw.allDay) {
            Instant.ofEpochMilli(raw.beginMillis).atZone(ZoneOffset.UTC).toLocalDate()
                .atTime(LocalTime.of(ALL_DAY_HOUR, 0)).atZone(zone).toInstant().toEpochMilli()
        } else raw.beginMillis

    fun externalId(raw: RawInstance): String = "cal:${raw.eventId}:${raw.beginMillis}"

    fun toEvent(raw: RawInstance, zone: ZoneId): Event = Event(
        title = raw.title?.trim().orEmpty().ifBlank { "(Sin título)" },
        startMillis = startMillis(raw, zone),
        location = raw.location?.trim().orEmpty(),
        description = raw.description?.trim().orEmpty().take(500),
        reminderMinutes = DEFAULT_REMINDER_MINUTES,
        externalId = externalId(raw),
    )

    /**
     * Reimportar no duplica: si ya hay un evento con el mismo [Event.externalId] se actualiza título, hora,
     * lugar y notas, pero se conservan su categoría, recordatorio y datos del tiempo.
     */
    fun merge(existingImported: List<Event>, incoming: List<Event>): List<Event> {
        val byExternal = existingImported.filter { it.externalId != null }.associateBy { it.externalId }
        return incoming.distinctBy { it.externalId }.map { new ->
            val old = byExternal[new.externalId]
            if (old == null) new
            else old.copy(
                title = new.title,
                startMillis = new.startMillis,
                location = new.location,
                description = new.description,
                // Si cambió de hora o de lugar, la previsión guardada ya no vale.
                weatherUpdatedAt = if (old.startMillis != new.startMillis || old.location != new.location) 0L else old.weatherUpdatedAt,
            )
        }
    }
}
