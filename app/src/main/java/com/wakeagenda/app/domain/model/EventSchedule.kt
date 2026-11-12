package com.wakeagenda.app.domain.model

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Una fila de la lista de eventos con formato «Programación»: cabecera de mes, semana o día con sus eventos. */
sealed interface ScheduleRow {
    /** Cabecera ilustrada del mes. */
    data class Month(val month: YearMonth) : ScheduleRow

    /** Rótulo de una semana («16 – 22 nov»), o de varias semanas seguidas sin eventos agrupadas en una sola fila. */
    data class Week(val start: LocalDate, val end: LocalDate) : ScheduleRow

    /**
     * Un día con eventos (los de todo el día primero, luego por hora). En el día de hoy, [nowIndex] dice delante de qué
     * evento va la línea de «ahora» (igual al número de eventos si todos han empezado ya); en los demás días es null.
     */
    data class Day(val date: LocalDate, val events: List<Event>, val nowIndex: Int? = null) : ScheduleRow
}

/** Lógica pura (comprobable) de la lista de eventos en formato «Programación», al estilo de Google Calendar. */
object EventSchedule {

    /** Más semanas vacías seguidas que estas se agrupan en un solo rótulo («16 nov – 13 dic»). */
    const val MAX_SEPARATE_EMPTY_WEEKS = 4

    /**
     * Filas para [events] (ya filtrados y ordenados, como los da [EventListing.build]). Cada evento sale el día en que
     * empieza. Antes del primer día de cada semana va su rótulo; las semanas sin nada salen como rótulos sueltos. Cada
     * mes empieza con su cabecera.
     */
    fun build(events: List<Event>, zone: ZoneId, today: LocalDate, nowMillis: Long): List<ScheduleRow> {
        if (events.isEmpty()) return emptyList()
        val byDay = events.groupBy { Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() }.toSortedMap()
        val rows = mutableListOf<ScheduleRow>()
        var month: YearMonth? = null
        var week: LocalDate? = null
        fun ensureMonth(m: YearMonth) {
            if (m != month) {
                rows += ScheduleRow.Month(m)
                month = m
            }
        }
        for ((date, dayEvents) in byDay) {
            val monday = mondayOf(date)
            if (monday != week) {
                val previous = week
                if (previous != null) {
                    val gap = ChronoUnit.WEEKS.between(previous, monday) - 1
                    if (gap in 1..MAX_SEPARATE_EMPTY_WEEKS) {
                        for (k in 1..gap) {
                            val start = previous.plusWeeks(k)
                            ensureMonth(YearMonth.from(start))
                            rows += ScheduleRow.Week(start, start.plusDays(6))
                        }
                    } else if (gap > MAX_SEPARATE_EMPTY_WEEKS) {
                        val start = previous.plusWeeks(1)
                        ensureMonth(YearMonth.from(start))
                        rows += ScheduleRow.Week(start, monday.minusDays(1))
                    }
                }
                // La semana con eventos va en el mes de su primer evento (no en el del lunes, que puede ser el anterior).
                ensureMonth(YearMonth.from(date))
                rows += ScheduleRow.Week(monday, monday.plusDays(6))
                week = monday
            }
            ensureMonth(YearMonth.from(date))
            val sorted = dayEvents.sortedWith(compareBy<Event>({ !it.allDay }, { it.startMillis }))
            val nowIndex = if (date == today) {
                sorted.indexOfFirst { !it.allDay && it.startMillis > nowMillis }.let { if (it < 0) sorted.size else it }
            } else null
            rows += ScheduleRow.Day(date, sorted, nowIndex)
        }
        return rows
    }

    fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}

/** Ilustración que acompaña a un evento en la lista, según lo que dice su título o, si no, su categoría. */
enum class EventArt { DELIVERY, BIRTHDAY, DINNER, FEAST, TRAVEL, HEALTH, WORK }

object EventArtPicker {

    private fun normalized(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    // Prefijos de palabra (admiten plurales y derivados) en los idiomas de la app.
    private val delivery = listOf(
        "entrega", "pedido", "paquet", "envio", "recogida", "mensajer", "delivery", "parcel", "package", "shipment",
        "livraison", "colis", "lieferung", "paket", "consegna", "pacco", "spedizion", "amazon", "correos",
    )
    // Palabras cortas que como prefijo darían falsos positivos («dinero», «Noelia»): solo exactas.
    private val deliveryExact = listOf("dhl", "seur", "mrw", "gls", "fedex")
    private val dinner = listOf(
        "reserva", "restaura", "cena", "comida", "almuerzo", "desayuno", "tapeo", "dinner", "lunch", "brunch", "breakfast",
        "dejeuner", "abendessen", "mittagessen", "fruhstuck", "pranzo", "ristorante", "colazione",
    )
    private val dinnerExact = listOf("diner", "cenar")
    private val feast = listOf(
        "fiesta", "celebra", "thanksgiving", "party", "feier", "festa", "navidad", "nochebuena", "nochevieja",
        "christmas", "weihnacht", "natale", "boda", "wedding", "mariage", "hochzeit", "matrimonio",
    )
    private val feastExact = listOf("fete", "noel")
    private val japanese = listOf(
        "配達" to EventArt.DELIVERY, "荷物" to EventArt.DELIVERY, "宅配" to EventArt.DELIVERY,
        "ディナー" to EventArt.DINNER, "ランチ" to EventArt.DINNER, "レストラン" to EventArt.DINNER, "予約" to EventArt.DINNER,
        "パーティ" to EventArt.FEAST, "クリスマス" to EventArt.FEAST, "結婚式" to EventArt.FEAST,
    )

    /** La ilustración de un evento, o null si no encaja con ninguna (entonces la tarjeta va lisa, en su color). */
    fun pick(title: String, category: EventCategory): EventArt? {
        if (category == EventCategory.BIRTHDAY) return EventArt.BIRTHDAY
        val tokens = normalized(title).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        fun any(prefixes: List<String>) = prefixes.any { p -> tokens.any { it.startsWith(p) } }
        // «Entrega» en trabajo o estudios es una fecha de entrega, no un paquete.
        val deliveryAllowed = category != EventCategory.WORK && category != EventCategory.STUDIES
        when {
            deliveryAllowed && (any(delivery) || deliveryExact.any { it in tokens }) -> return EventArt.DELIVERY
            any(dinner) || dinnerExact.any { it in tokens } -> return EventArt.DINNER
            any(feast) || feastExact.any { it in tokens } || ("accion" in tokens && "gracias" in tokens) -> return EventArt.FEAST
        }
        japanese.firstOrNull { (word, _) -> title.contains(word) }?.let { return it.second }
        return when (category) {
            EventCategory.TRAVEL -> EventArt.TRAVEL
            EventCategory.HEALTH -> EventArt.HEALTH
            EventCategory.WORK -> EventArt.WORK
            EventCategory.ANNIVERSARY -> EventArt.FEAST
            else -> null
        }
    }
}

/** Estación (hemisferio norte) de un mes, para la ilustración de su cabecera. */
enum class Season { WINTER, SPRING, SUMMER, AUTUMN }

fun seasonOf(month: YearMonth): Season = when (month.monthValue) {
    12, 1, 2 -> Season.WINTER
    3, 4, 5 -> Season.SPRING
    6, 7, 8 -> Season.SUMMER
    else -> Season.AUTUMN
}
