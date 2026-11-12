package com.wakeagenda.app.calendar

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.withSaneEnd
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.Recurrence
import java.time.LocalDate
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
    /** Fin de esta ocurrencia (ms); 0 = no consta. En eventos de «todo el día» no se usa. */
    val endMillis: Long = 0L,
    /** Zona horaria del evento en el calendario (IANA); null = no consta. */
    val timeZone: String? = null,
    /** Zona horaria del fin, si el calendario la trae (la de llegada de un vuelo). */
    val endTimeZone: String? = null,
)

/**
 * Un evento que se repite, tal como está en el calendario del móvil (una sola vez, no una ocurrencia). [rrule] es la
 * regla RFC 2445; [exdate] las fechas excluidas; [exceptionTimes] los inicios originales (ms) de las ocurrencias
 * modificadas o canceladas, que ya no pertenecen a la serie.
 */
data class RawSeries(
    val eventId: Long,
    val title: String?,
    val beginMillis: Long,
    val allDay: Boolean,
    val location: String?,
    val description: String?,
    val rrule: String,
    /** Duración de cada ocurrencia (ms); 0 = no consta. */
    val durationMillis: Long = 0L,
    val exdate: String? = null,
    val exceptionTimes: List<Long> = emptyList(),
    val reminderMinutes: List<Int> = emptyList(),
    /** Zona horaria del evento en el calendario (IANA); null = no consta. */
    val timeZone: String? = null,
    /** Zona horaria del fin, si el calendario la trae (la de llegada de un vuelo). */
    val endTimeZone: String? = null,
)

/** Repetición de un evento de WakeAgenda: unidad, «cada N» y último día (epoch day) o null. */
data class SeriesRule(val repeat: EventRepeat, val every: Int, val untilEpochDay: Long?)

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

    /**
     * Fin de un evento de todo el día del móvil tal como se guarda en la app: la medianoche, en tu zona, del día
     * siguiente al último (Android lo da a medianoche UTC; sin fin ni duración se toma un solo día).
     */
    fun allDayEndMillis(beginMillis: Long, endMillis: Long, durationMillis: Long, zone: ZoneId): Long {
        val first = Instant.ofEpochMilli(beginMillis).atZone(ZoneOffset.UTC).toLocalDate()
        val after = when {
            endMillis > beginMillis -> Instant.ofEpochMilli(endMillis).atZone(ZoneOffset.UTC).toLocalDate()
            durationMillis > 0 -> first.plusDays(((durationMillis + DAY_MILLIS - 1) / DAY_MILLIS).coerceAtLeast(1))
            else -> first.plusDays(1)
        }
        return maxOf(after, first.plusDays(1)).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    private const val DAY_MILLIS = 86_400_000L

    // Palabras del título que delatan la categoría. «prefijos» admite plurales y derivados («reuniones», «viajar»);
    // «exactas» se usan para palabras cortas que, como prefijo, darían falsos positivos («tren», «papa»).
    private class Rule(val category: EventCategory, val prefixes: List<String>, val exact: List<String> = emptyList())

    // El orden importa: gana la primera categoría que coincide.
    private val rules = listOf(
        Rule(EventCategory.BIRTHDAY, listOf("cumple", "birthday", "bday", "geburtstag", "compleanno", "anniversaire")),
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
        val all = raw.reminderMinutes
            .map { (it + shift).coerceIn(0, com.wakeagenda.app.domain.model.ReminderOptions.MAX_REMINDER_MINUTES) }
            .distinct()
        // Los avisos que coinciden con las opciones de la app (5 min, 15 min, 30 min, 1 h, 1 día) se mantienen todos;
        // de los que no (los «personalizados», p. ej. 10 minutos) se conserva solo el primero, en el orden del original.
        val presets = com.wakeagenda.app.domain.model.ReminderOptions.presets.map { it.first }.toSet()
        val firstCustom = all.firstOrNull { it !in presets }
        return all.filter { it in presets || it == firstCustom }.sorted()
    }

    fun toEvent(raw: RawInstance, zone: ZoneId): Event = Event(
        title = raw.title?.trim().orEmpty().ifBlank { tr("(Sin título)", "(No title)", "(Sans titre)", "(Ohne Titel)", "(Senza titolo)", "（タイトルなし）") },
        category = categoryFor(raw.title.orEmpty()),
        startMillis = startMillis(raw, zone),
        location = raw.location?.trim().orEmpty(),
        description = raw.description?.trim().orEmpty().take(500),
        reminders = remindersFor(raw),
        // La hora de fin del original (sin ella todo duraba una hora). Los de «todo el día» ocupan sus días enteros.
        endMillis = when {
            raw.allDay -> allDayEndMillis(raw.beginMillis, raw.endMillis, 0L, zone)
            raw.endMillis > raw.beginMillis -> raw.endMillis
            else -> 0L
        },
        allDay = raw.allDay,
        externalId = externalId(raw),
        timeZone = eventZone(raw.timeZone, raw.allDay),
        endTimeZone = endZone(raw.timeZone, raw.endTimeZone, raw.allDay),
    )

    /** La zona del fin solo si es válida y distinta de la del inicio (si no, sobra: el fin va en la del inicio). */
    fun endZone(timeZone: String?, endTimeZone: String?, allDay: Boolean): String? {
        val end = eventZone(endTimeZone, allDay) ?: return null
        return end.takeIf { it != eventZone(timeZone, allDay) }
    }

    /**
     * La zona del evento tal como viene del calendario, si sirve: válida y no en uno de «todo el día» (esos van por
     * fechas, sin hora, y Android los guarda en UTC).
     */
    fun eventZone(timeZone: String?, allDay: Boolean): String? {
        if (allDay) return null
        val id = timeZone?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { ZoneId.of(id).id }.getOrNull()
    }

    // ── Eventos que se repiten ───────────────────────────────────────────────────────────────────────────────────

    /** Identificador de una serie importada (la serie entera, no una ocurrencia): «cal:<id>:series». */
    fun seriesExternalId(eventId: Long): String = "cal:$eventId:series"

    fun isSeriesKey(key: String?): Boolean = key != null && key.startsWith("cal:") && key.endsWith(":series")

    /** Id del evento del móvil al que corresponde un identificador «cal:<id>:<inicio|series>», o null. */
    fun deviceEventIdOf(key: String?): Long? {
        if (key == null || !key.startsWith("cal:")) return null
        return key.split(':').getOrNull(1)?.toLongOrNull()
    }

    /** Inicio (ms) de la ocurrencia a la que se refiere «cal:<id>:<inicio>», o null si es una serie u otra cosa. */
    fun instanceBeginOf(key: String?): Long? {
        if (key == null || !key.startsWith("cal:") || isSeriesKey(key)) return null
        return key.split(':').getOrNull(2)?.toLongOrNull()
    }

    private fun parseDate(text: String): LocalDate? =
        text.take(8).takeIf { it.length == 8 && it.all(Char::isDigit) }?.let {
            runCatching { LocalDate.of(it.substring(0, 4).toInt(), it.substring(4, 6).toInt(), it.substring(6, 8).toInt()) }.getOrNull()
        }

    /** Fecha local de un valor RFC 2445 (`20261102`, `20261102T090000`, `20261102T080000Z`). Con «Z» se pasa a la zona local. */
    private fun localDateOf(value: String, zone: ZoneId, allDay: Boolean): LocalDate? {
        val v = value.substringAfter(':').trim()
        if (!allDay && v.endsWith("Z") && v.length >= 15) {
            val date = parseDate(v) ?: return null
            val hour = v.substring(9, 11).toIntOrNull() ?: 0
            val minute = v.substring(11, 13).toIntOrNull() ?: 0
            val second = v.substring(13, 15).toIntOrNull() ?: 0
            return date.atTime(hour, minute, second).atZone(ZoneOffset.UTC).withZoneSameInstant(zone).toLocalDate()
        }
        return parseDate(v)
    }

    /**
     * Traduce una regla RFC 2445 a la repetición de WakeAgenda, o null si no se puede representar sin perder
     * información (varios días de la semana, «el segundo martes del mes», etc.): en ese caso se importan las
     * ocurrencias sueltas, como antes. [start] es el primer día de la serie.
     */
    fun parseRule(rrule: String, start: LocalDate, zone: ZoneId, allDay: Boolean): SeriesRule? {
        val parts = rrule.trim().removePrefix("RRULE:").split(';').filter { it.contains('=') }
            .associate { it.substringBefore('=').uppercase() to it.substringAfter('=') }
        val repeat = when (parts["FREQ"]?.uppercase()) {
            "DAILY" -> EventRepeat.DAILY
            "WEEKLY" -> EventRepeat.WEEKLY
            "MONTHLY" -> EventRepeat.MONTHLY
            "YEARLY" -> EventRepeat.YEARLY
            else -> return null
        }
        val unsupported = setOf("BYSECOND", "BYMINUTE", "BYHOUR", "BYSETPOS", "BYWEEKNO", "BYYEARDAY")
        if (parts.keys.any { it in unsupported }) return null
        val every = (parts["INTERVAL"]?.toIntOrNull() ?: 1)
        if (every < 1 || every > Recurrence.MAX_EVERY) return null
        val byDay = parts["BYDAY"]?.split(',')?.map { it.trim().uppercase() }.orEmpty()
        val byMonthDay = parts["BYMONTHDAY"]?.split(',')?.map { it.trim() }.orEmpty()
        val byMonth = parts["BYMONTH"]?.split(',')?.map { it.trim() }.orEmpty()
        val weekdayCode = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")[start.dayOfWeek.value - 1]
        when (repeat) {
            EventRepeat.DAILY -> if (byDay.isNotEmpty() || byMonthDay.isNotEmpty() || byMonth.isNotEmpty()) return null
            EventRepeat.WEEKLY -> {
                if (byMonthDay.isNotEmpty() || byMonth.isNotEmpty()) return null
                if (byDay.isNotEmpty() && byDay != listOf(weekdayCode)) return null
            }
            EventRepeat.MONTHLY -> {
                if (byDay.isNotEmpty() || byMonth.isNotEmpty()) return null
                if (byMonthDay.isNotEmpty() && byMonthDay != listOf(start.dayOfMonth.toString())) return null
            }
            EventRepeat.YEARLY -> {
                if (byDay.isNotEmpty()) return null
                if (byMonth.isNotEmpty() && byMonth != listOf(start.monthValue.toString())) return null
                if (byMonthDay.isNotEmpty() && byMonthDay != listOf(start.dayOfMonth.toString())) return null
            }
            EventRepeat.NONE -> return null
        }
        val untilDay = parts["UNTIL"]?.let { localDateOf(it, zone, allDay) ?: return null }?.toEpochDay()
        val countDay = parts["COUNT"]?.toIntOrNull()?.takeIf { it >= 1 }?.let {
            // La última ocurrencia de las COUNT indicadas.
            Recurrence.dateOf(start, repeat, every, (it - 1).toLong()).toEpochDay()
        }
        val until = listOfNotNull(untilDay, countDay).minOrNull()
        return SeriesRule(repeat, every, until)
    }

    /** Duración RFC 2445 (`P3600S`, `PT1H`, `P1D`, `P1W`, `PT1H30M`) en milisegundos; 0 si no se entiende. */
    fun parseDurationMillis(text: String?): Long {
        val m = Regex("^P(?:(\\d+)W)?(?:(\\d+)D)?T?(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?$").matchEntire(text.orEmpty().trim()) ?: return 0L
        val (w, d, h, min, s) = m.destructured
        val seconds = (w.toLongOrNull() ?: 0) * 7 * 86_400 + (d.toLongOrNull() ?: 0) * 86_400 +
            (h.toLongOrNull() ?: 0) * 3_600 + (min.toLongOrNull() ?: 0) * 60 + (s.toLongOrNull() ?: 0)
        return seconds * 1000
    }

    /** Días (epoch day, en [zone]) que lista un EXDATE: `20261102T080000Z,20271102T080000Z`. */
    fun parseExdates(exdate: String?, zone: ZoneId, allDay: Boolean): Set<Long> =
        exdate.orEmpty().split(',').mapNotNull { localDateOf(it, zone, allDay)?.toEpochDay() }.toSet()

    /**
     * Una serie del móvil como un solo evento de WakeAgenda con su repetición, o null si la regla no se puede
     * representar. Los días excluidos salen del EXDATE y de las ocurrencias modificadas o canceladas (las modificadas
     * se importan aparte, como eventos sueltos).
     */
    fun seriesToEvent(raw: RawSeries, zone: ZoneId): Event? {
        val asInstance = RawInstance(raw.eventId, raw.title, raw.beginMillis, raw.allDay, raw.location, raw.description, raw.reminderMinutes)
        val start = startMillis(asInstance, zone)
        val startDate = Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
        val rule = parseRule(raw.rrule, startDate, zone, raw.allDay) ?: return null
        val exceptionDays = raw.exceptionTimes.map {
            if (raw.allDay) Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
            else Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay()
        }
        return Event(
            title = raw.title?.trim().orEmpty().ifBlank { tr("(Sin título)", "(No title)", "(Sans titre)", "(Ohne Titel)", "(Senza titolo)", "（タイトルなし）") },
            category = categoryFor(raw.title.orEmpty()),
            startMillis = start,
            location = raw.location?.trim().orEmpty(),
            description = raw.description?.trim().orEmpty().take(500),
            reminders = remindersFor(asInstance),
            endMillis = when {
                raw.allDay -> allDayEndMillis(raw.beginMillis, 0L, raw.durationMillis, zone)
                raw.durationMillis > 0 -> start + raw.durationMillis
                else -> 0L
            },
            allDay = raw.allDay,
            repeat = rule.repeat,
            repeatEvery = rule.every,
            repeatUntilEpochDay = rule.untilEpochDay,
            excludedDays = parseExdates(raw.exdate, zone, raw.allDay) + exceptionDays,
            externalId = seriesExternalId(raw.eventId),
            timeZone = eventZone(raw.timeZone, raw.allDay),
            endTimeZone = endZone(raw.timeZone, raw.endTimeZone, raw.allDay),
        ).withSaneEnd()
    }

    /**
     * Ids de los eventos ya importados que han desaparecido del calendario del móvil (borrados, cancelados, movidos
     * de hora o de un calendario que ya no se sincroniza). Solo cuenta lo que cae en la ventana
     * [[fromMillis], [toMillis]) que se acaba de leer: lo anterior o posterior no se toca porque no se ha vuelto a mirar.
     */
    fun staleIds(
        existing: List<Event>,
        incoming: List<Event>,
        fromMillis: Long,
        toMillis: Long,
        seriesDeviceIds: Set<Long> = emptySet(),
    ): List<Long> {
        val alive = incoming.mapNotNull { it.externalId }.toSet()
        return existing.filter { e ->
            val key = e.externalId
            when {
                key == null || !key.startsWith("cal:") || e.id == 0L || key in alive -> false
                // Una serie entera: su inicio es el de la primera ocurrencia (puede ser muy anterior a la ventana leída).
                isSeriesKey(key) -> true
                // Ocurrencias sueltas que ahora forman parte de una serie importada como tal: sobran, estén donde estén.
                deviceEventIdOf(key) in seriesDeviceIds -> true
                else -> e.startMillis >= fromMillis && e.startMillis < toMillis
            }
        }.map { it.id }
    }

    /** Los [max] eventos futuros más próximos: son los únicos que reciben aviso programado (el resto se guarda sin él). */
    fun reminderBudget(events: List<Event>, nowMillis: Long, max: Int = MAX_REMINDERS, zone: ZoneId = ZoneId.systemDefault()): List<Event> =
        events
            .mapNotNull { e -> Recurrence.nextOccurrence(e, nowMillis + 1, zone)?.let { e to it.startMillis } }
            .sortedBy { it.second }
            .take(max)
            .map { it.first }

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
                endMillis = new.endMillis,
                allDay = new.allDay,
                timeZone = new.timeZone,
                endTimeZone = new.endTimeZone,
                repeat = new.repeat,
                repeatEvery = new.repeatEvery,
                repeatUntilEpochDay = new.repeatUntilEpochDay,
                // Los días que el usuario quitó en WakeAgenda se conservan aunque el calendario original siga teniéndolos.
                excludedDays = new.excludedDays + old.excludedDays,
                category = if (old.category == EventCategory.PERSONAL) new.category else old.category,
                // Si cambió de hora o de lugar, la previsión guardada ya no vale.
                weatherUpdatedAt = if (old.startMillis != new.startMillis || old.location != new.location) 0L else old.weatherUpdatedAt,
            ).withSaneEnd()
        }
    }
}
