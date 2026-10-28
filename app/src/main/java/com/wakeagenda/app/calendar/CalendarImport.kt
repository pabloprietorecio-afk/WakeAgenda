package com.wakeagenda.app.calendar

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.usecase.MAX_EVENT_REMINDERS
import java.text.Normalizer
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
    /**
     * Avisos que tiene el evento en el calendario original, en minutos antes del inicio. Vacío = el original no tiene
     * ningún aviso (y WakeAgenda tampoco debe ponerle uno).
     */
    val reminderMinutes: List<Int> = emptyList(),
)

/**
 * Un calendario del móvil. [syncEnabled] es «sincronizar eventos» en los ajustes de la cuenta: si está apagado,
 * Android no trae sus eventos al teléfono y la importación saldría vacía aunque el calendario aparezca en la lista.
 */
data class DeviceCalendar(
    val id: Long,
    val name: String,
    val account: String,
    val syncEnabled: Boolean = true,
    /** Se pueden crear eventos en él (los de solo lectura, como «Festivos», no). */
    val writable: Boolean = false,
)

/** Conversión (pura y comprobable) de los eventos del calendario del móvil a eventos de WakeAgenda. */
object CalendarImport {

    const val ALL_DAY_HOUR = 9
    /**
     * Minutos que se usan cuando el original dice «aviso por defecto del calendario» sin concretar cuántos
     * (Android no lo resuelve en la tabla de avisos). Solo se aplica a eventos que sí tienen aviso.
     */
    const val DEFAULT_REMINDER_MINUTES = 15

    /**
     * Máximo de avisos que se programan a la vez para eventos importados. Android limita las alarmas de cada app
     * (unas 500 en total); un año de eventos diarios lo supera con facilidad y haría fallar el resto de la importación.
     */
    const val MAX_REMINDERS = MAX_EVENT_REMINDERS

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

    // Palabras del título que delatan la categoría. «prefijos» admite plurales y derivados («reuniones», «viajar»);
    // «exactas» se usan para palabras cortas que, como prefijo, darían falsos positivos («tren», «papa»).
    private class Rule(val category: EventCategory, val prefixes: List<String>, val exact: List<String> = emptyList())

    // El orden importa: gana la primera categoría que coincide.
    private val rules = listOf(
        Rule(EventCategory.BIRTHDAY, listOf("cumple", "birthday", "bday")),
        Rule(EventCategory.ANNIVERSARY, listOf("aniversario", "anniversary")),
        Rule(
            EventCategory.HEALTH,
            listOf("medic", "dentist", "doctor", "hospital", "analitica", "fisio", "oculist", "oftalm", "psicolog", "vacuna",
                "urgencia", "clinica", "enfermer", "cardiolog", "dermat", "ginecolog", "pediatr", "traumat", "rehabilit", "podolog"),
            listOf("cita medica", "medico", "revision medica"),
        ),
        Rule(
            EventCategory.TRAVEL,
            listOf("vuelo", "viaj", "avion", "aeropuerto", "hotel", "vacacion", "flight", "embarque", "billete", "crucero", "excursion"),
            listOf("tren", "trenes", "ave"),
        ),
        Rule(
            EventCategory.STUDIES,
            listOf("clase", "examen", "curso", "tutor", "universid", "colegio", "tesis", "estudi", "academia", "seminario", "oposicion"),
        ),
        Rule(
            EventCategory.WORK,
            listOf("reunion", "meeting", "trabajo", "oficina", "client", "proyecto", "entrevista", "presentacion", "sprint",
                "videollamada", "comite", "empresa", "jefe"),
            listOf("call", "standup"),
        ),
        Rule(
            EventCategory.FAMILY,
            listOf("familia", "abuel", "padres", "sobrin", "suegr", "cunad", "nieto", "hermano", "hermana"),
            listOf("mama", "papa", "madre", "padre", "hijo", "hija", "tio", "tia", "primo", "prima"),
        ),
    )

    private fun normalized(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    /** Adivina la categoría por las palabras del título; sin pistas, «Personal». */
    fun categoryFor(title: String): EventCategory {
        val tokens = normalized(title).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        val text = tokens.joinToString(" ")
        for (rule in rules) {
            if (rule.prefixes.any { p -> tokens.any { it.startsWith(p) } }) return rule.category
            if (rule.exact.any { e -> if (' ' in e) text.contains(e) else e in tokens }) return rule.category
        }
        return EventCategory.PERSONAL
    }

    /**
     * Avisos de WakeAgenda a partir de los del calendario original. Los eventos de «todo el día» se colocan a las
     * 9:00 en vez de a medianoche, así que a sus avisos se les suman esas 9 horas para que suenen a la misma hora
     * que en el original.
     */
    fun remindersFor(raw: RawInstance): List<Int> {
        val shift = if (raw.allDay) ALL_DAY_HOUR * 60 else 0
        return raw.reminderMinutes
            .map { (it + shift).coerceIn(0, com.wakeagenda.app.domain.model.ReminderOptions.MAX_REMINDER_MINUTES) }
            .distinct()
            .sorted()
    }

    fun toEvent(raw: RawInstance, zone: ZoneId): Event = Event(
        title = raw.title?.trim().orEmpty().ifBlank { tr("(Sin título)", "(No title)", "(Sans titre)", "(Ohne Titel)", "(Senza titolo)") },
        category = categoryFor(raw.title.orEmpty()),
        startMillis = startMillis(raw, zone),
        location = raw.location?.trim().orEmpty(),
        description = raw.description?.trim().orEmpty().take(500),
        reminders = remindersFor(raw),
        externalId = externalId(raw),
    )

    /**
     * Ids de los eventos ya importados que han desaparecido del calendario del móvil (borrados, cancelados, movidos
     * de hora o de un calendario que ya no se sincroniza). Solo cuenta lo que cae en la ventana
     * [[fromMillis], [toMillis]) que se acaba de leer: lo anterior o posterior no se toca porque no se ha vuelto a mirar.
     */
    fun staleIds(existing: List<Event>, incoming: List<Event>, fromMillis: Long, toMillis: Long): List<Long> {
        val alive = incoming.mapNotNull { it.externalId }.toSet()
        return existing.filter { e ->
            val key = e.externalId
            key != null && key.startsWith("cal:") && e.id != 0L && key !in alive && e.startMillis >= fromMillis && e.startMillis < toMillis
        }.map { it.id }
    }

    /** Los [max] eventos futuros más próximos: son los únicos que reciben aviso programado (el resto se guarda sin él). */
    fun reminderBudget(events: List<Event>, nowMillis: Long, max: Int = MAX_REMINDERS): List<Event> =
        events.filter { it.startMillis > nowMillis }.sortedBy { it.startMillis }.take(max)

    /**
     * Reimportar no duplica: si ya hay un evento con el mismo [Event.externalId] se actualiza título, hora,
     * lugar, notas y avisos (el calendario original manda: si allí se quita o cambia un aviso, aquí también), pero se
     * conservan su categoría y datos del tiempo. Excepción: un evento que seguía en «Personal» (la de por defecto)
     * toma la categoría que ahora se deduce del título.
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
                reminders = new.reminders,
                category = if (old.category == EventCategory.PERSONAL) new.category else old.category,
                // Si cambió de hora o de lugar, la previsión guardada ya no vale.
                weatherUpdatedAt = if (old.startMillis != new.startMillis || old.location != new.location) 0L else old.weatherUpdatedAt,
            )
        }
    }
}
