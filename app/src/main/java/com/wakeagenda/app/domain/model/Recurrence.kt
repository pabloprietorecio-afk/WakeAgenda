package com.wakeagenda.app.domain.model

import com.wakeagenda.app.i18n.AppLanguage
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.format.TextStyle

val Event.isRecurring: Boolean get() = repeat != EventRepeat.NONE

/** El mismo evento situado en la ocurrencia que empieza en [startMillis] (para avisos y ventanas emergentes). Sin datos del tiempo: son de la primera. */
fun Event.atOccurrence(startMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Event =
    if (startMillis <= 0L || startMillis == this.startMillis) this
    else copy(
        startMillis = startMillis, seriesStartMillis = this.startMillis,
        endMillis = occurrenceEnd(startMillis, zone),
        weatherAdvice = null, weatherCode = null, weatherTempC = null, weatherUpdatedAt = 0L,
    )

/**
 * Fin de la ocurrencia que empieza en [occurrenceStart]. En los de todo el día o de varios días se conserva la hora
 * de reloj del fin (p. ej. «salida a las 12:00», «hasta medianoche») aunque entre medias cambie el horario de verano;
 * en los demás, la misma duración en milisegundos (como hasta ahora).
 */
private fun Event.occurrenceEnd(occurrenceStart: Long, zone: ZoneId): Long {
    if (endMillis <= this.startMillis || hasImpossibleSpan) return 0L
    if (!allDay && !isMultiDay(zone)) return occurrenceStart + (endMillis - this.startMillis)
    val from = Instant.ofEpochMilli(this.startMillis).atZone(zone).toLocalDateTime()
    val to = Instant.ofEpochMilli(endMillis).atZone(zone).toLocalDateTime()
    val wall = java.time.Duration.between(from, to)
    return Instant.ofEpochMilli(occurrenceStart).atZone(zone).toLocalDateTime().plus(wall).atZone(zone).toInstant().toEpochMilli()
}

/**
 * Cálculo de las repeticiones de un evento (lógica pura, sin Android).
 *
 * El evento guardado es la «serie»: su fecha y hora son las de la primera ocurrencia. Cada ocurrencia se obtiene
 * siempre desde esa fecha original (la n-ésima), así que «el día 31 de cada mes» cae el 28 en febrero pero vuelve
 * al 31 en marzo, sin arrastrar el desfase. La hora se conserva en tu zona horaria aunque cambie el horario de verano.
 */
object Recurrence {

    const val MAX_EVERY = 99
    private const val MAX_STEPS = 20_000

    /** Fecha de la ocurrencia número [k] (0 = la original). */
    internal fun dateOf(base: LocalDate, repeat: EventRepeat, every: Int, k: Long): LocalDate = when (repeat) {
        EventRepeat.NONE -> base
        EventRepeat.DAILY -> base.plusDays(k * every)
        EventRepeat.WEEKLY -> base.plusWeeks(k * every)
        EventRepeat.MONTHLY -> base.plusMonths(k * every)
        EventRepeat.YEARLY -> base.plusYears(k * every)
    }

    /** Índice desde el que conviene empezar a buscar para llegar a [from] (siempre por debajo del real). */
    private fun startIndex(base: LocalDate, repeat: EventRepeat, every: Int, from: LocalDate): Long {
        if (!from.isAfter(base)) return 0
        val estimate = when (repeat) {
            EventRepeat.NONE -> 0L
            EventRepeat.DAILY -> ChronoUnit.DAYS.between(base, from) / every
            EventRepeat.WEEKLY -> ChronoUnit.DAYS.between(base, from) / (7L * every)
            EventRepeat.MONTHLY -> ChronoUnit.MONTHS.between(base, from) / every
            EventRepeat.YEARLY -> ChronoUnit.YEARS.between(base, from) / every
        }
        return (estimate - 1).coerceAtLeast(0)
    }

    /** Copia del evento en la fecha de una ocurrencia (misma hora). Sin datos del tiempo: son de la primera. */
    private fun occurrence(event: Event, date: LocalDate, zone: ZoneId, k: Long): Event {
        if (k == 0L) return event
        val time = Instant.ofEpochMilli(event.startMillis).atZone(zone).toLocalTime()
        return event.atOccurrence(date.atTime(time).atZone(zone).toInstant().toEpochMilli(), zone)
    }

    /** Ocurrencias de [event] cuya fecha cae entre [from] y [to] (ambas incluidas), en orden. */
    fun occurrencesBetween(event: Event, from: LocalDate, to: LocalDate, zone: ZoneId): List<Event> {
        val baseDate = Instant.ofEpochMilli(event.startMillis).atZone(zone).toLocalDate()
        // Un evento de varios días cuenta en todo el rango que toca, aunque haya empezado antes de [from].
        val extraDays = (event.dayCount(zone) - 1).toLong()
        if (!event.isRecurring) return if (!baseDate.isAfter(to) && !baseDate.plusDays(extraDays).isBefore(from)) listOf(event) else emptyList()
        val every = event.repeatEvery.coerceIn(1, MAX_EVERY)
        val until = event.repeatUntilEpochDay?.let(LocalDate::ofEpochDay)
        val out = ArrayList<Event>()
        var k = startIndex(baseDate, event.repeat, every, from.minusDays(extraDays))
        var steps = 0
        while (steps++ < MAX_STEPS) {
            val date = dateOf(baseDate, event.repeat, every, k)
            if (date.isAfter(to) || (until != null && date.isAfter(until))) break
            if (!date.plusDays(extraDays).isBefore(from) && date.toEpochDay() !in event.excludedDays) out += occurrence(event, date, zone, k)
            k++
        }
        return out
    }

    /** Primera ocurrencia que empieza en [notBeforeMillis] o después; null si no hay (evento pasado o serie terminada). */
    fun nextOccurrence(event: Event, notBeforeMillis: Long, zone: ZoneId): Event? {
        if (!event.isRecurring) return event.takeIf { it.startMillis >= notBeforeMillis }
        val baseDate = Instant.ofEpochMilli(event.startMillis).atZone(zone).toLocalDate()
        val every = event.repeatEvery.coerceIn(1, MAX_EVERY)
        val until = event.repeatUntilEpochDay?.let(LocalDate::ofEpochDay)
        val fromDate = Instant.ofEpochMilli(notBeforeMillis).atZone(zone).toLocalDate()
        var k = startIndex(baseDate, event.repeat, every, fromDate)
        var steps = 0
        while (steps++ < MAX_STEPS) {
            val date = dateOf(baseDate, event.repeat, every, k)
            if (until != null && date.isAfter(until)) return null
            if (date.toEpochDay() in event.excludedDays) {
                k++
                continue
            }
            val occ = occurrence(event, date, zone, k)
            if (occ.startMillis >= notBeforeMillis) return occ
            k++
        }
        return null
    }

    /** Eventos de [events] que ocurren el día [date] (las repeticiones ya convertidas en su ocurrencia), por hora. */
    fun occurrencesOn(events: List<Event>, date: LocalDate, zone: ZoneId): List<Event> =
        events.flatMap { occurrencesBetween(it, date, date, zone) }.sortedWith(dayOrder(zone))

    /** Lo próximo que ocurre desde [nowMillis] entre todos los eventos. */
    fun next(events: List<Event>, nowMillis: Long, zone: ZoneId): Event? =
        events.mapNotNull { nextOccurrence(it, nowMillis, zone) }.minByOrNull { it.startMillis }

    /**
     * Para pintar un rango: los eventos sueltos tal cual (como siempre) y las series convertidas en sus
     * ocurrencias dentro de [from]..[to].
     */
    fun expandForRange(events: List<Event>, from: LocalDate, to: LocalDate, zone: ZoneId): List<Event> =
        events.flatMap { if (it.isRecurring) occurrencesBetween(it, from, to, zone) else listOf(it) }

    /** «Cada día», «Cada 2 semanas»… según la unidad y el número elegidos. */
    fun everyLabel(repeat: EventRepeat, n: Int): String = when (repeat) {
        EventRepeat.NONE -> repeat.label
        EventRepeat.DAILY -> if (n == 1) tr(
            "Cada día",
            "Every day",
            "Chaque jour",
            "Jeden Tag",
            "Ogni giorno",
            "毎日",
        ) else tr(
            "Cada $n días",
            "Every $n days",
            "Tous les $n jours",
            "Alle $n Tage",
            "Ogni $n giorni",
            "${n} 日ごと",
        )
        EventRepeat.WEEKLY -> if (n == 1) tr(
            "Cada semana",
            "Every week",
            "Chaque semaine",
            "Jede Woche",
            "Ogni settimana",
            "毎週",
        ) else tr(
            "Cada $n semanas",
            "Every $n weeks",
            "Toutes les $n semaines",
            "Alle $n Wochen",
            "Ogni $n settimane",
            "${n} 週間ごと",
        )
        EventRepeat.MONTHLY -> if (n == 1) tr(
            "Cada mes",
            "Every month",
            "Chaque mois",
            "Jeden Monat",
            "Ogni mese",
            "毎月",
        ) else tr(
            "Cada $n meses",
            "Every $n months",
            "Tous les $n mois",
            "Alle $n Monate",
            "Ogni $n mesi",
            "${n} か月ごと",
        )
        EventRepeat.YEARLY -> if (n == 1) tr(
            "Cada año",
            "Every year",
            "Chaque année",
            "Jedes Jahr",
            "Ogni anno",
            "毎年",
        ) else tr(
            "Cada $n años",
            "Every $n years",
            "Tous les $n ans",
            "Alle $n Jahre",
            "Ogni $n anni",
            "${n} 年ごと",
        )
    }

    /**
     * Próxima vez, estrictamente posterior a [now], de algo que se repite a [hour]:[minute] desde [baseDate]
     * (alarmas periódicas). Null si la serie ya terminó.
     */
    fun nextRing(
        baseDate: LocalDate, repeat: EventRepeat, every: Int, untilEpochDay: Long?,
        hour: Int, minute: Int, now: java.time.ZonedDateTime,
    ): java.time.ZonedDateTime? {
        if (repeat == EventRepeat.NONE) return null
        val n = every.coerceIn(1, MAX_EVERY)
        val until = untilEpochDay?.let(LocalDate::ofEpochDay)
        var k = startIndex(baseDate, repeat, n, now.toLocalDate())
        var steps = 0
        while (steps++ < MAX_STEPS) {
            val date = dateOf(baseDate, repeat, n, k)
            if (until != null && date.isAfter(until)) return null
            val candidate = date.atTime(hour, minute).atZone(now.zone)
            if (candidate.isAfter(now)) return candidate
            k++
        }
        return null
    }

    /** Frase que resume la repetición: «Se repite cada 2 semanas (los lunes)». Null si no se repite. */
    fun describe(repeat: EventRepeat, every: Int, date: LocalDate, untilEpochDay: Long? = null): String? {
        if (repeat == EventRepeat.NONE) return null
        val n = every.coerceIn(1, MAX_EVERY)
        val locale = appLocale()
        val day = date.dayOfMonth
        val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
        // Plural del día según el idioma: «los lunes» (invariable) pero «los sábados»; «Mondays»; «les lundis»;
        // «immer montags»; en italiano el día va en singular («ogni lunedì»).
        val weekdays = when (LanguageManager.currentOrDefault()) {
            AppLanguage.ES -> if (weekday.endsWith("s")) weekday else weekday + "s"
            AppLanguage.EN -> weekday + "s"
            AppLanguage.FR, AppLanguage.DE -> weekday.lowercase(locale) + "s"
            AppLanguage.IT -> weekday.lowercase(locale)
            AppLanguage.JA -> weekday
        }
        val month = date.month.getDisplayName(TextStyle.FULL, locale)
        val base = when (repeat) {
            EventRepeat.DAILY ->
                if (n == 1) tr(
                    "Se repite todos los días",
                    "Repeats every day",
                    "Se répète tous les jours",
                    "Wiederholt sich täglich",
                    "Si ripete ogni giorno",
                    "毎日繰り返す",
                )
                else tr(
                    "Se repite cada $n días",
                    "Repeats every $n days",
                    "Se répète tous les $n jours",
                    "Wiederholt sich alle $n Tage",
                    "Si ripete ogni $n giorni",
                    "${n} 日ごとに繰り返す",
                )
            EventRepeat.WEEKLY ->
                if (n == 1) tr(
                    "Se repite cada semana (los $weekdays)",
                    "Repeats every week on $weekdays",
                    "Se répète chaque semaine (les $weekdays)",
                    "Wiederholt sich jede Woche (immer $weekdays)",
                    "Si ripete ogni settimana (ogni $weekdays)",
                    "毎週 ${weekdays} に繰り返す",
                )
                else tr(
                    "Se repite cada $n semanas (los $weekdays)",
                    "Repeats every $n weeks on $weekdays",
                    "Se répète toutes les $n semaines (les $weekdays)",
                    "Wiederholt sich alle $n Wochen (immer $weekdays)",
                    "Si ripete ogni $n settimane (ogni $weekdays)",
                    "${n} 週間ごとの ${weekdays} に繰り返す",
                )
            EventRepeat.MONTHLY -> {
                val short = if (day > 28) tr(
                    " (en los meses más cortos, el último día)",
                    " (on the last day of shorter months)",
                    " (le dernier jour des mois plus courts)",
                    " (in kürzeren Monaten am letzten Tag)",
                    " (nell’ultimo giorno dei mesi più corti)",
                    "（短い月は月末日）",
                ) else ""
                if (n == 1) tr(
                    "Se repite el día $day de cada mes$short",
                    "Repeats on day $day of every month$short",
                    "Se répète le $day de chaque mois$short",
                    "Wiederholt sich am $day. jedes Monats$short",
                    "Si ripete il giorno $day di ogni mese$short",
                    "毎月 ${day} 日に繰り返す${short}",
                )
                else tr(
                    "Se repite el día $day cada $n meses$short",
                    "Repeats on day $day every $n months$short",
                    "Se répète le $day tous les $n mois$short",
                    "Wiederholt sich am $day. alle $n Monate$short",
                    "Si ripete il giorno $day ogni $n mesi$short",
                    "${n} か月ごとの ${day} 日に繰り返す${short}",
                )
            }
            else ->
                if (n == 1) tr(
                    "Se repite cada año, el $day de $month",
                    "Repeats every year on $month $day",
                    "Se répète chaque année, le $day $month",
                    "Wiederholt sich jedes Jahr am $day. $month",
                    "Si ripete ogni anno, il $day $month",
                    "毎年 ${month} ${day} 日に繰り返す",
                )
                else tr(
                    "Se repite cada $n años, el $day de $month",
                    "Repeats every $n years on $month $day",
                    "Se répète tous les $n ans, le $day $month",
                    "Wiederholt sich alle $n Jahre am $day. $month",
                    "Si ripete ogni $n anni, il $day $month",
                    "${n} 年ごとの ${month} ${day} 日に繰り返す",
                )
        }
        val until = untilEpochDay?.let { LocalDate.ofEpochDay(it) }
        return if (until == null) base else base + tr(
            " hasta el ${until.dayOfMonth} de ${until.month.getDisplayName(TextStyle.FULL, locale)} de ${until.year}",
            " until ${until.month.getDisplayName(TextStyle.FULL, locale)} ${until.dayOfMonth}, ${until.year}",
            " jusqu’au ${until.dayOfMonth} ${until.month.getDisplayName(TextStyle.FULL, locale)} ${until.year}",
            " bis ${until.dayOfMonth}. ${until.month.getDisplayName(TextStyle.FULL, locale)} ${until.year}",
            " fino al ${until.dayOfMonth} ${until.month.getDisplayName(TextStyle.FULL, locale)} ${until.year}",
            "（${until.year}年${until.monthValue}月${until.dayOfMonth}日まで）",
        )
    }
}
