package com.wakeagenda.app.calendar

import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventRepeat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/**
 * Lo que otra app pide añadir al calendario (el «Añadir al calendario» de Android, `ACTION_INSERT`/`ACTION_EDIT` con
 * los extras de `CalendarContract`), ya traducido a un evento de WakeAgenda. Solo rellena el formulario: no se guarda
 * nada hasta que el usuario pulsa «Guardar evento».
 */
data class ExternalEventDraft(
    val title: String = "",
    val description: String = "",
    val location: String = "",
    /** null = la otra app no dice cuándo: se usan el día y la hora por defecto de un evento nuevo. */
    val date: LocalDate? = null,
    val start: LocalTime? = null,
    val end: LocalTime? = null,
    /** Era de «todo el día» (en el formulario se marca así; [date]..[endDate] son sus días). */
    val allDay: Boolean = false,
    /** Último día del evento (los de varios días); null = el mismo que [date]. */
    val endDate: LocalDate? = null,
    val category: EventCategory = EventCategory.PERSONAL,
    val repeat: EventRepeat = EventRepeat.NONE,
    val repeatEvery: Int = 1,
    val repeatUntil: LocalDate? = null,
    /** La otra app pedía una repetición que WakeAgenda no puede representar (se deja sin repetir y se avisa). */
    val repeatDropped: Boolean = false,
    /** Invitados (correos) que manda la otra app; WakeAgenda no tiene invitados, así que se anotan en la descripción. */
    val attendees: List<String> = emptyList(),
)

object ExternalEventRequest {
    const val MAX_TITLE = 200
    const val MAX_TEXT = 4000
    const val MAX_ATTENDEES = 20
    /** Duración cuando la otra app no indica el fin (o es anterior al inicio): una hora, como un evento nuevo. */
    const val DEFAULT_MINUTES = 60L
    /** Un evento de WakeAgenda dura menos de un día (el fin es el mismo día o el siguiente). */
    const val MAX_MINUTES = 24 * 60L - 1
    private const val DAY_MILLIS = 86_400_000L
    /** Un evento de varios días que manda otra app puede durar como mucho un año. */
    private const val MAX_SPAN_DAYS = 366L

    fun draft(
        title: String?,
        description: String?,
        location: String?,
        beginMillis: Long?,
        endMillis: Long?,
        allDay: Boolean,
        rrule: String?,
        attendees: List<String>,
        zone: ZoneId,
        today: LocalDate,
    ): ExternalEventDraft {
        val cleanTitle = oneLine(title, MAX_TITLE)
        val begin = beginMillis?.takeIf { it > 0 && plausible(it) }

        var date: LocalDate? = null
        var start: LocalTime? = null
        var end: LocalTime? = null
        var endDate: LocalDate? = null
        if (begin != null) {
            if (allDay) {
                // Android pide la medianoche UTC para los de todo el día, pero hay apps que mandan la medianoche local.
                val utc = begin % DAY_MILLIS == 0L
                date = if (utc) Instant.ofEpochMilli(begin).atZone(ZoneOffset.UTC).toLocalDate()
                else Instant.ofEpochMilli(begin).atZone(zone).toLocalDate()
                start = LocalTime.of(CalendarImport.ALL_DAY_HOUR, 0)
                end = start.plusMinutes(DEFAULT_MINUTES)
                // El fin de los de todo el día es la medianoche tras el último día (no se incluye).
                if (endMillis != null && endMillis > begin && plausible(endMillis)) {
                    val after = Instant.ofEpochMilli(endMillis).atZone(if (utc) ZoneOffset.UTC else zone).toLocalDate()
                    endDate = after.minusDays(1).takeIf { it.isAfter(date) && ChronoUnit.DAYS.between(date, it) <= MAX_SPAN_DAYS }
                }
            } else {
                val at = Instant.ofEpochMilli(begin).atZone(zone)
                date = at.toLocalDate()
                start = at.toLocalTime().truncatedTo(ChronoUnit.MINUTES)
                end = start.plusMinutes(durationMinutes(begin, endMillis))
                // De varios días (p. ej. una reserva de hotel): el fin real, con su fecha.
                if (endMillis != null && endMillis - begin > MAX_MINUTES * 60_000L && plausible(endMillis)) {
                    val until = Instant.ofEpochMilli(endMillis).atZone(zone)
                    if (ChronoUnit.DAYS.between(date, until.toLocalDate()) <= MAX_SPAN_DAYS) {
                        endDate = until.toLocalDate()
                        end = until.toLocalTime().truncatedTo(ChronoUnit.MINUTES)
                    }
                }
            }
        }

        var repeat = EventRepeat.NONE
        var every = 1
        var until: LocalDate? = null
        var dropped = false
        val rule = rrule?.trim().orEmpty()
        if (rule.isNotEmpty()) {
            val parsed = CalendarImport.parseRule(rule, date ?: today, zone, allDay)
            if (parsed != null) {
                repeat = parsed.repeat
                every = parsed.every
                until = parsed.untilEpochDay?.let(LocalDate::ofEpochDay)
            } else {
                dropped = true
            }
        }

        return ExternalEventDraft(
            title = cleanTitle,
            description = text(description),
            location = oneLine(location, MAX_TITLE),
            date = date,
            start = start,
            end = end,
            allDay = allDay && begin != null,
            endDate = endDate,
            category = CalendarImport.categoryFor(cleanTitle),
            repeat = repeat,
            repeatEvery = every,
            repeatUntil = until,
            repeatDropped = dropped,
            attendees = attendees
                .flatMap { it.split(',', ';') }
                .map { it.trim() }
                .filter { '@' in it && it.length <= 254 }
                .distinct()
                .take(MAX_ATTENDEES),
        )
    }

    /** Minutos entre inicio y fin; sin fin válido, una hora; más de un día no cabe en un evento de WakeAgenda. */
    fun durationMinutes(beginMillis: Long, endMillis: Long?): Long {
        val minutes = if (endMillis != null && endMillis > beginMillis) (endMillis - beginMillis) / 60_000 else 0L
        return if (minutes >= 1) minutes.coerceAtMost(MAX_MINUTES) else DEFAULT_MINUTES
    }

    /** Fechas absurdas (0, negativas, años lejanos) se tratan como «sin fecha». */
    private fun plausible(millis: Long): Boolean {
        val year = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).year
        return year in 1970..2200
    }

    /** Título y lugar: una sola línea, sin espacios repetidos y con un tope de longitud. */
    private fun oneLine(value: String?, max: Int): String =
        value.orEmpty().replace(Regex("\\s+"), " ").trim().take(max)

    private fun text(value: String?): String =
        value.orEmpty().replace("\r\n", "\n").replace('\r', '\n').trim().take(MAX_TEXT)
}
