package com.wakeagenda.app.domain.model

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Días que ocupa un evento (lógica pura, sin Android).
 *
 * Un evento con hora ocupa desde el día de su inicio hasta el día en que acaba; si acaba justo a medianoche, ese
 * último día no cuenta (23:00–00:00 es un evento de un solo día). Uno de todo el día se guarda con fin exclusivo a la
 * medianoche que cierra su último día.
 */
object EventSpan {
    /** Tope de días que se pintan de un mismo evento (evita bucles enormes con datos corruptos). */
    const val MAX_DAYS = 732
}

fun Event.startDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(startMillis).atZone(zone).toLocalDate()

/** Último día (incluido) que ocupa el evento. */
fun Event.lastDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate {
    val start = startDate(zone)
    val last = Instant.ofEpochMilli(endTimeMillis - 1).atZone(zone).toLocalDate()
    return if (last.isBefore(start)) start else minOf(last, start.plusDays(EventSpan.MAX_DAYS.toLong()))
}

/** Número de días que ocupa (1 = un solo día). */
fun Event.dayCount(zone: ZoneId = ZoneId.systemDefault()): Int =
    (ChronoUnit.DAYS.between(startDate(zone), lastDate(zone)) + 1).toInt()

fun Event.isMultiDay(zone: ZoneId = ZoneId.systemDefault()): Boolean = lastDate(zone).isAfter(startDate(zone))

/**
 * Se pinta como franja continua (barra de día completo, como Google Calendar): los de todo el día y los que duran
 * 24 horas o más y pasan de un día a otro. Uno nocturno más corto (22:00–06:00) sale como evento con hora en los dos días.
 */
fun Event.isBanner(zone: ZoneId = ZoneId.systemDefault()): Boolean =
    allDay || (isMultiDay(zone) && durationMillis >= 24L * 60 * 60 * 1000)

fun Event.covers(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Boolean =
    !date.isBefore(startDate(zone)) && !date.isAfter(lastDate(zone))

/** Días del evento que caen entre [from] y [to] (ambos incluidos). */
fun Event.daysWithin(from: LocalDate, to: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<LocalDate> {
    val first = maxOf(startDate(zone), from)
    val last = minOf(lastDate(zone), to)
    if (last.isBefore(first)) return emptyList()
    return generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(last) }.toList()
}

/** Orden dentro de un día: primero las franjas (las más largas antes), después los eventos con hora. */
fun dayOrder(zone: ZoneId = ZoneId.systemDefault()): Comparator<Event> =
    compareBy<Event>({ if (it.isBanner(zone)) 0 else 1 }, { if (it.isBanner(zone)) -it.dayCount(zone) else 0 }, { it.startMillis }, { it.id })

/**
 * Inicio y fin guardados de un rango elegido en el formulario. En los de todo el día la hora no se usa: el inicio es
 * a las [ALL_DAY_START_HOUR]:00 del primer día y el fin, la medianoche tras el último.
 */
object EventStorage {
    fun startMillis(range: EventRange, zone: ZoneId): Long =
        if (range.allDay) range.startDate.atTime(ALL_DAY_START_HOUR, 0).atZone(zone).toInstant().toEpochMilli()
        else range.start.atZone(zone).toInstant().toEpochMilli()

    fun endMillis(range: EventRange, zone: ZoneId): Long =
        if (range.allDay) range.endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        else range.end.atZone(zone).toInstant().toEpochMilli()

    /** Rango de un evento guardado, tal como se edita. */
    fun rangeOf(event: Event, zone: ZoneId): EventRange {
        val start = Instant.ofEpochMilli(event.startMillis).atZone(zone).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)
        return if (event.allDay) {
            val first = start.toLocalDate()
            val last = event.lastDate(zone)
            // Al quitar «todo el día» se ofrece una hora por defecto de una hora de duración.
            EventRange(first.atTime(ALL_DAY_START_HOUR, 0), last.atTime(ALL_DAY_START_HOUR + 1, 0), allDay = true)
        } else {
            val end = Instant.ofEpochMilli(event.endTimeMillis).atZone(zone).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)
            EventRange(start, if (end.isAfter(start)) end else start.plusHours(1), allDay = false)
        }
    }
}

/** Atajos de fechas del formulario. */
enum class QuickRange { TODAY, TOMORROW, WEEKEND, THIS_WEEK, NEXT_WEEK }

/**
 * Rango de un evento mientras se edita: inicio y fin con fecha y hora, y si es de todo el día (entonces la hora no
 * se muestra ni se usa, y el fin es el último día incluido).
 */
data class EventRange(val start: LocalDateTime, val end: LocalDateTime, val allDay: Boolean = false) {
    val startDate: LocalDate get() = start.toLocalDate()
    val endDate: LocalDate get() = end.toLocalDate()
    val duration: Duration get() = Duration.between(start, end)
    val dayCount: Int get() = (ChronoUnit.DAYS.between(startDate, endDate) + 1).toInt().coerceAtLeast(1)
}

/**
 * Reglas automáticas de fechas del formulario (lógica pura y comprobable). Nunca dejan un fin anterior al inicio y no
 * muestran errores: corrigen en silencio de la forma más previsible.
 */
object EventRangeRules {
    val DEFAULT_DURATION: Duration = Duration.ofHours(1)
    private val MIN_DURATION: Duration = Duration.ofMinutes(5)

    /** Evento nuevo: empieza en la próxima hora en punto (en [date]) y dura una hora; el fin es el mismo día si cabe. */
    fun newEvent(date: LocalDate, now: LocalTime): EventRange {
        val startTime = LocalTime.of(now.hour, 0).plusHours(1)
        // A las 23:xx la «próxima hora» sería las 00:00 del día siguiente: se queda en las 23:00 del día elegido.
        val start = if (startTime.hour == 0) date.atTime(23, 0) else date.atTime(startTime)
        // El fin, el mismo día (a las 23:00 dura hasta las 23:59 en vez de pasar al día siguiente).
        return EventRange(start, minOf(start.plus(DEFAULT_DURATION), date.atTime(23, 59)))
    }

    /** Duración que se conserva al mover el inicio (si la actual no es válida, la de por defecto). */
    private fun keptDuration(range: EventRange): Duration =
        range.duration.takeIf { !it.isNegative && !it.isZero } ?: if (range.allDay) Duration.ZERO else DEFAULT_DURATION

    /**
     * El usuario cambia el inicio. Si [endLinked] (aún no ha tocado el fin) el fin se mueve igual, conservando la
     * duración. Si no, el fin solo se corrige cuando queda antes del nuevo inicio (o igual): entonces se coloca a la
     * misma distancia que tenía, de modo que nunca hay un rango imposible.
     */
    fun withStart(range: EventRange, newStart: LocalDateTime, endLinked: Boolean): EventRange {
        val kept = keptDuration(range)
        if (range.allDay) {
            val days = ChronoUnit.DAYS.between(range.startDate, range.endDate).coerceAtLeast(0)
            val newEndDate = if (endLinked || newStart.toLocalDate().isAfter(range.endDate)) newStart.toLocalDate().plusDays(days) else range.endDate
            return range.copy(start = newStart, end = newEndDate.atTime(range.end.toLocalTime()))
        }
        val newEnd = if (endLinked || !range.end.isAfter(newStart)) newStart.plus(kept) else range.end
        return range.copy(start = newStart, end = newEnd)
    }

    /** El usuario cambia el fin. Si quedaría antes del inicio (o igual), se corrige sin avisar. */
    fun withEnd(range: EventRange, newEnd: LocalDateTime): EventRange {
        if (range.allDay) {
            val endDate = maxOf(newEnd.toLocalDate(), range.startDate)
            return range.copy(end = endDate.atTime(newEnd.toLocalTime()))
        }
        return if (newEnd.isBefore(range.start.plus(MIN_DURATION))) {
            // Mismo día y hora anterior: se respeta el día elegido si es posterior, si no, una hora tras el inicio.
            range.copy(end = range.start.plus(DEFAULT_DURATION))
        } else range.copy(end = newEnd)
    }

    /** Activa o quita «todo el día». Al quitarlo, si el fin no queda después del inicio se le da una hora. */
    fun withAllDay(range: EventRange, allDay: Boolean): EventRange {
        if (allDay == range.allDay) return range
        if (allDay) {
            val endDate = maxOf(range.endDate, range.startDate)
            // Un evento con hora que acaba justo a medianoche no ocupa el día siguiente.
            val lastDay = if (range.end.toLocalTime() == LocalTime.MIDNIGHT && range.endDate.isAfter(range.startDate)) endDate.minusDays(1) else endDate
            return range.copy(end = lastDay.atTime(range.end.toLocalTime()), allDay = true)
        }
        val timed = range.copy(allDay = false)
        return if (timed.end.isAfter(timed.start)) timed else timed.copy(end = timed.start.plus(DEFAULT_DURATION))
    }

    /** Rango que propone cada atajo. Hoy y Mañana conservan las horas; los de varios días pasan a todo el día. */
    fun quick(kind: QuickRange, today: LocalDate, current: EventRange): EventRange {
        fun singleDay(day: LocalDate): EventRange {
            val days = ChronoUnit.DAYS.between(current.startDate, current.endDate).coerceAtLeast(0)
            val start = day.atTime(current.start.toLocalTime())
            return if (current.allDay) current.copy(start = start, end = day.atTime(current.end.toLocalTime()))
            else current.copy(start = start, end = start.plus(keptDuration(current))).let {
                // Un evento de un día con hora que pasaba de medianoche conserva su duración; uno de varios días se queda en uno.
                if (days > 0 && it.endDate.isAfter(day)) it.copy(end = start.plus(DEFAULT_DURATION)) else it
            }
        }
        fun days(first: LocalDate, last: LocalDate) = EventRange(
            first.atTime(current.start.toLocalTime()), last.atTime(current.end.toLocalTime()), allDay = true,
        )
        return when (kind) {
            QuickRange.TODAY -> singleDay(today)
            QuickRange.TOMORROW -> singleDay(today.plusDays(1))
            QuickRange.WEEKEND -> {
                // Sábado y domingo de este fin de semana (si ya es domingo, solo queda hoy).
                val saturday = when (today.dayOfWeek) {
                    DayOfWeek.SATURDAY -> today
                    DayOfWeek.SUNDAY -> today
                    else -> today.with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.SATURDAY))
                }
                val sunday = if (today.dayOfWeek == DayOfWeek.SUNDAY) today else saturday.plusDays(1)
                days(saturday, sunday)
            }
            // De hoy al domingo (los días ya pasados de la semana no tienen sentido para algo nuevo).
            QuickRange.THIS_WEEK -> days(today, today.with(java.time.temporal.TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)))
            QuickRange.NEXT_WEEK -> {
                val monday = today.with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.MONDAY))
                days(monday, monday.plusDays(6))
            }
        }
    }

    /** El atajo que coincide con el rango actual (para resaltarlo), o null. */
    fun matching(range: EventRange, today: LocalDate): QuickRange? = QuickRange.entries.firstOrNull { kind ->
        val q = quick(kind, today, range)
        when (kind) {
            QuickRange.TODAY, QuickRange.TOMORROW -> range.startDate == q.startDate && range.endDate == q.startDate
            else -> range.allDay && range.startDate == q.startDate && range.endDate == q.endDate
        }
    }
}

/**
 * Un trozo de franja dentro de una semana (columnas 0 = lunes … 6 = domingo). [startsHere]/[endsHere] dicen si el
 * evento empieza o acaba en ese trozo (extremo redondeado) o sigue desde/hacia otra semana (borde recto).
 */
data class BannerSegment(val event: Event, val startCol: Int, val endCol: Int, val startsHere: Boolean, val endsHere: Boolean) {
    val span: Int get() = endCol - startCol + 1
}

object BannerLanes {
    /**
     * Reparte en carriles las franjas ([isBanner]) de la semana que empieza en [weekStart], recortadas a los días
     * visibles [firstVisible]..[lastVisible]. Cada carril es una fila sin solapes; las franjas más largas van arriba.
     */
    fun layout(
        events: Collection<Event>,
        weekStart: LocalDate,
        firstVisible: LocalDate = weekStart,
        lastVisible: LocalDate = weekStart.plusDays(6),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<List<BannerSegment>> {
        val from = maxOf(weekStart, firstVisible)
        val to = minOf(weekStart.plusDays(6), lastVisible)
        if (to.isBefore(from)) return emptyList()
        val segments = events
            .filter { it.isBanner(zone) }
            .distinctBy { it.id to it.startMillis }
            .mapNotNull { e ->
                val first = e.startDate(zone)
                val last = e.lastDate(zone)
                val a = maxOf(first, from)
                val b = minOf(last, to)
                if (b.isBefore(a)) null
                else BannerSegment(
                    e,
                    ChronoUnit.DAYS.between(weekStart, a).toInt(),
                    ChronoUnit.DAYS.between(weekStart, b).toInt(),
                    startsHere = a == first,
                    endsHere = b == last,
                )
            }
            .sortedWith(compareBy<BannerSegment>({ it.startCol }, { -it.span }, { it.event.startMillis }, { it.event.id }))
        val lanes = mutableListOf<MutableList<BannerSegment>>()
        for (seg in segments) {
            val lane = lanes.firstOrNull { lane -> lane.last().endCol < seg.startCol }
            if (lane != null) lane += seg else lanes += mutableListOf(seg)
        }
        return lanes
    }
}
