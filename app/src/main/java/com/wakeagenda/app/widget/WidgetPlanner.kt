package com.wakeagenda.app.widget

import com.wakeagenda.app.alarm.NextAlarmCalculator
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventTime
import com.wakeagenda.app.domain.model.Recurrence
import com.wakeagenda.app.domain.model.durationMillis
import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.alarms.repeatSummary
import com.wakeagenda.app.ui.alarms.timeText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** La próxima alarma, ya con los textos que pinta el widget. */
data class NextAlarmInfo(
    val alarmId: Long,
    val atMillis: Long,
    /** «06:45». */
    val time: String,
    /** «Hoy», «Mañana» o «Mié 11». */
    val dayLabel: String,
    /** «Lun a vie · Trabajo»: repetición y nombre (si tiene). */
    val detail: String,
)

/** Un evento de hoy en el widget «Mi día». */
data class WidgetEvent(
    val eventId: Long,
    /** Inicio de esta ocurrencia (en una serie, la de hoy): para abrir la app justo en ella. */
    val occurrenceMillis: Long,
    val title: String,
    /** «09:00», «16:20 (Canarias)» o «Todo el día». */
    val time: String,
    val place: String,
    val category: EventCategory,
    val colorArgb: Int?,
    val allDay: Boolean,
)

/** Lo que muestran los widgets de alarma y agenda. */
data class WidgetPlan(
    val nextAlarm: NextAlarmInfo?,
    /** Eventos de hoy que aún no han terminado: primero los de todo el día y después por hora. */
    val todayEvents: List<WidgetEvent>,
)

/** Cálculo puro (sin Android) de lo que enseñan los widgets, para poder probarlo. */
object WidgetPlanner {

    fun build(alarms: List<Alarm>, events: List<Event>, now: ZonedDateTime): WidgetPlan =
        WidgetPlan(nextAlarm(alarms, now), todayEvents(events, now))

    /** La alarma activa que antes va a sonar (estrictamente después de [now]); null si no hay ninguna. */
    fun nextAlarm(alarms: List<Alarm>, now: ZonedDateTime): NextAlarmInfo? {
        val next = alarms.filter { it.enabled }
            .mapNotNull { alarm -> NextAlarmCalculator.next(alarm, now)?.let { alarm to it } }
            .minByOrNull { it.second.toInstant().toEpochMilli() }
            ?: return null
        val (alarm, at) = next
        val detail = listOf(alarm.repeatSummary(), alarm.label.trim()).filter { it.isNotBlank() }.joinToString(" · ")
        return NextAlarmInfo(
            alarmId = alarm.id,
            atMillis = at.toInstant().toEpochMilli(),
            time = alarm.timeText(),
            dayLabel = dayLabel(at.toLocalDate(), now.toLocalDate()),
            detail = detail,
        )
    }

    /** Eventos de hoy que no han terminado, en el orden del resumen del día (todo el día primero, luego por hora). */
    fun todayEvents(events: List<Event>, now: ZonedDateTime): List<WidgetEvent> {
        val zone = now.zone
        val today = now.toLocalDate()
        val nowMillis = now.toInstant().toEpochMilli()
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return Recurrence.occurrencesOn(events, today, zone).mapNotNull { event ->
            val wholeDay = event.allDay || event.startMillis < dayStart
            val until = if (wholeDay) dayEnd else minOf(event.startMillis + event.durationMillis, dayEnd)
            if (until <= nowMillis) return@mapNotNull null
            WidgetEvent(
                eventId = event.id,
                occurrenceMillis = event.startMillis,
                title = event.title.ifBlank { tr("Evento", "Event", "Événement", "Termin", "Evento", "予定") },
                time = if (wholeDay) allDayText() else timeOf(event.startMillis, event.timeZone, zone),
                place = event.location.substringBefore('\n').trim(),
                category = event.category,
                colorArgb = event.colorArgb,
                allDay = wholeDay,
            )
        }.sortedWith(compareBy<WidgetEvent>({ !it.allDay }, { it.occurrenceMillis }, { it.title }))
    }

    /** «Hoy», «Mañana» o el día abreviado con su número («Mié 11»). */
    fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
        today -> tr("Hoy", "Today", "Aujourd’hui", "Heute", "Oggi", "今日")
        today.plusDays(1) -> tr("Mañana", "Tomorrow", "Demain", "Morgen", "Domani", "明日")
        // Abreviaturas sin punto («mié.» → «Mié 11», «Mi.» → «Mi 11»).
        else -> date.format(DateTimeFormatter.ofPattern(tr("EEE d", "EEE d", "EEE d", "EEE d", "EEE d", "d日(E)"), appLocale()))
            .replace(".", "")
            .replaceFirstChar { it.titlecase(appLocale()) }
    }

    /** Cabecera de «Mi día»: «Lunes, 9 nov», «Monday, 9 Nov», «11月9日 月曜日»… */
    fun headerDate(date: LocalDate): String =
        date.format(
            DateTimeFormatter.ofPattern(
                tr("EEEE, d MMM", "EEEE, d MMM", "EEEE d MMM", "EEEE, d. MMM", "EEEE d MMM", "M月d日 EEEE"),
                appLocale(),
            ),
        ).replaceFirstChar { it.titlecase(appLocale()) }

    private fun allDayText() = tr("Todo el día", "All day", "Toute la journée", "Ganztägig", "Tutto il giorno", "終日")

    /** Hora de inicio; en la hora local del evento si va en otra zona («16:20 (Canarias)»), como en el resumen del día. */
    private fun timeOf(startMillis: Long, timeZone: String?, device: ZoneId): String {
        val foreign = EventTime.foreignZone(timeZone, startMillis, device)
        val text = Instant.ofEpochMilli(startMillis).atZone(foreign ?: device).format(TIME)
        return if (foreign == null) text else "$text (${EventTime.zoneLabel(foreign)})"
    }

    private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
}
