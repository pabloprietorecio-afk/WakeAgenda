package com.wakeagenda.app.domain.model

import com.wakeagenda.app.i18n.tr
import java.time.DayOfWeek

enum class RepeatMode(private val es: String, private val en: String, private val fr: String, private val de: String, private val ita: String, private val ja: String) {
    ONCE("Una vez", "Once", "Une fois", "Einmalig", "Una volta", "1 回のみ"),
    DAILY("Diaria", "Daily", "Quotidienne", "Täglich", "Giornaliera", "毎日"),
    WEEKDAYS("Lun a vie", "Mon to Fri", "Lun à ven", "Mo bis Fr", "Lun a ven", "月〜金"),
    WEEKENDS("Fines de semana", "Weekends", "Week-ends", "Wochenenden", "Weekend", "週末"),
    CUSTOM("Personalizada", "Custom", "Personnalisée", "Benutzerdefiniert", "Personalizzata", "カスタム"),
    /** Periódica: cada N días/semanas/meses/años desde una fecha (ver [Alarm.repeatUnit]). */
    EVERY("Periódica", "Recurring", "Périodique", "Regelmäßig", "Periodica", "定期"),
    ;

    val label: String get() = tr(es, en, fr, de, ita, ja)
}

/** Bit 0 = lunes ... bit 6 = domingo. */
object DaysMask {
    const val ALL = 0b1111111
    const val WEEKDAYS = 0b0011111
    const val WEEKENDS = 0b1100000

    fun bitFor(day: DayOfWeek): Int = 1 shl (day.value - 1)
    fun has(mask: Int, day: DayOfWeek): Boolean = (mask and bitFor(day)) != 0
}

data class Alarm(
    val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val soundUri: String? = null, // null = tono de alarma por defecto del sistema
    val volume: Float = 0.8f,
    val vibrate: Boolean = true,
    val repeatMode: RepeatMode = RepeatMode.ONCE,
    val customDaysMask: Int = 0,
    val enabled: Boolean = true,
    /** Día concreto (epoch day) para alarmas de una sola vez; null = la próxima vez que llegue la hora. */
    val dateEpochDay: Long? = null,
    /** El volumen sube poco a poco al sonar, en vez de arrancar al máximo. */
    val gradualVolume: Boolean = true,
    /** Solo con [RepeatMode.EVERY]: unidad, cada cuántas y último día (epoch day) o null. [dateEpochDay] es el día de inicio. */
    val repeatUnit: EventRepeat = EventRepeat.NONE,
    val repeatEvery: Int = 1,
    val repeatUntilEpochDay: Long? = null,
) {
    /** Máscara efectiva de días según el modo de repetición. Para ONCE devuelve 0. */
    val daysMask: Int
        get() = when (repeatMode) {
            RepeatMode.ONCE -> 0
            RepeatMode.DAILY -> DaysMask.ALL
            RepeatMode.WEEKDAYS -> DaysMask.WEEKDAYS
            RepeatMode.WEEKENDS -> DaysMask.WEEKENDS
            RepeatMode.CUSTOM -> customDaysMask
            RepeatMode.EVERY -> 0
        }
}

enum class EventCategory(private val es: String, private val en: String, private val fr: String, private val de: String, private val ita: String, private val ja: String) {
    PERSONAL("Personal", "Personal", "Personnel", "Persönlich", "Personale", "個人"),
    WORK("Trabajo", "Work", "Travail", "Arbeit", "Lavoro", "仕事"),
    HEALTH("Salud", "Health", "Santé", "Gesundheit", "Salute", "健康"),
    TRAVEL("Viajes", "Travel", "Voyages", "Reisen", "Viaggi", "旅行"),
    STUDIES("Estudios", "Studies", "Études", "Studium", "Studi", "勉強"),
    FAMILY("Familia", "Family", "Famille", "Familie", "Famiglia", "家族"),
    BIRTHDAY("Cumpleaños", "Birthday", "Anniversaire", "Geburtstag", "Compleanno", "誕生日"),
    ANNIVERSARY("Aniversarios", "Anniversaries", "Anniversaires de couple", "Jahrestage", "Anniversari", "記念日"),
    ;

    val label: String get() = tr(es, en, fr, de, ita, ja)
}

/** Cada cuánto se repite un evento. */
enum class EventRepeat(private val es: String, private val en: String, private val fr: String, private val de: String, private val ita: String, private val ja: String) {
    NONE("No se repite", "Does not repeat", "Ne se répète pas", "Wiederholt sich nicht", "Non si ripete", "繰り返さない"),
    DAILY("Cada N días", "Every N days", "Tous les N jours", "Alle N Tage", "Ogni N giorni", "N 日ごと"),
    WEEKLY("Cada N semanas", "Every N weeks", "Toutes les N semaines", "Alle N Wochen", "Ogni N settimane", "N 週間ごと"),
    MONTHLY("Cada N meses", "Every N months", "Tous les N mois", "Alle N Monate", "Ogni N mesi", "N か月ごと"),
    YEARLY("Cada N años", "Every N years", "Tous les N ans", "Alle N Jahre", "Ogni N anni", "N 年ごと"),
    ;

    val label: String get() = tr(es, en, fr, de, ita, ja)
}

data class Event(
    val id: Long = 0,
    val title: String,
    val startMillis: Long,
    val location: String = "",
    val description: String = "",
    val category: EventCategory = EventCategory.PERSONAL,
    /** Cuántos minutos antes avisa cada recordatorio (puede haber varios; vacío = sin aviso). */
    val reminders: List<Int> = listOf(15),
    val weatherAdvice: String? = null,
    /** Coordenadas del lugar elegido; permiten renovar la previsión sin volver a buscar el nombre. */
    val latitude: Double? = null,
    val longitude: Double? = null,
    /** Código WMO del tiempo previsto a la hora del evento y temperatura en °C (null = sin datos). */
    val weatherCode: Int? = null,
    val weatherTempC: Int? = null,
    /** Cuándo se consultó la previsión por última vez (0 = nunca). */
    val weatherUpdatedAt: Long = 0L,
    /** Si viene del calendario del móvil: «cal:<id del evento>:<inicio>». Sirve para no duplicar al reimportar. */
    val externalId: String? = null,
    /** Copias en calendarios del móvil: «calendario:evento:huella» separadas por comas (ver CalendarExport). Vacío = ninguna. */
    val calendarLinks: String = "",
    /** Repetición: unidad, «cada N» y último día (epoch day) en que puede ocurrir; null = sin fin. */
    val repeat: EventRepeat = EventRepeat.NONE,
    val repeatEvery: Int = 1,
    val repeatUntilEpochDay: Long? = null,
    /** Solo en las ocurrencias de una serie (no se guarda): inicio de la primera, para describir la repetición. */
    val seriesStartMillis: Long = 0L,
    /** Hora de fin (ms); 0 = sin indicar, se toma una hora desde el inicio (ver [durationMillis]). */
    val endMillis: Long = 0L,
    /** Días (epoch day) de la serie que se han borrado: esa ocurrencia ya no sale, el resto sí. */
    val excludedDays: Set<Long> = emptySet(),
    /** «Recordatorio con alarma»: los avisos suenan como una alarma (con el reto de preguntas) en vez de como notificación. */
    val alarmReminder: Boolean = false,
    /**
     * Evento de todo el día. Se guarda con inicio a las [ALL_DAY_START_HOUR]:00 del primer día (así los avisos «x antes»
     * suenan a una hora razonable, igual que los importados del calendario del móvil) y con fin a la medianoche que
     * cierra el último día (exclusivo). Puede abarcar varios días.
     */
    val allDay: Boolean = false,
    /** Color elegido para el evento (ARGB); null = el de su categoría. */
    val colorArgb: Int? = null,
    /**
     * Zona horaria del evento (IANA, p. ej. «Atlantic/Canary»), la que tiene en el calendario original; null = la del
     * móvil. El inicio y el fin son instantes ([startMillis]); la zona solo decide en qué hora local se muestran, para
     * que un vuelo que sale de Tenerife a las 16:20 se vea a las 16:20 aunque el móvil esté en hora de Madrid.
     */
    val timeZone: String? = null,
    /**
     * Zona horaria del fin, si en el calendario es otra que la del inicio (un vuelo: la del aeropuerto de llegada);
     * null = la misma que el inicio.
     */
    val endTimeZone: String? = null,
)

/** Hora a la que se coloca el inicio de un evento de todo el día (y los avisos se cuentan desde ella). */
const val ALL_DAY_START_HOUR = 9

/** Duración que se da a un evento sin hora de fin. */
const val DEFAULT_EVENT_DURATION_MILLIS = 60L * 60 * 1000

/**
 * Fines imposibles que llegan de algunos calendarios del móvil: cumpleaños de contactos que empiezan el día del
 * cumpleaños y «acaban» el 1 de enero siguiente (o años después). Pintados tal cual, llenan días o meses de la agenda.
 * Se tratan como si no tuvieran fin (un día si es de todo el día; una hora si no):
 *
 * - Cumpleaños y aniversarios importados del móvil de todo el día (o de 24 h o más) que ocupan más de un día.
 * - Repetidos que ocupan tanto como lo que tardan en repetirse, o casi: diario, más de 24 horas; semanal, la semana
 *   entera; mensual, 28 días; anual, más de un mes (32 días o más).
 */
val Event.hasImpossibleSpan: Boolean
    get() {
        if (endMillis <= startMillis) return false
        val span = endMillis - startMillis
        val dayMillis = 24L * 60 * 60 * 1000
        val every = repeatEvery.coerceAtLeast(1).toLong()
        if (repeat == EventRepeat.DAILY) return span > every * dayMillis
        val imported = externalId?.startsWith("cal:") == true
        val birthdayLike = imported && (category == EventCategory.BIRTHDAY || category == EventCategory.ANNIVERSARY)
        if (repeat == EventRepeat.NONE && !birthdayLike) return false
        val zone = java.time.ZoneId.systemDefault()
        val first = java.time.Instant.ofEpochMilli(startMillis).atZone(zone).toLocalDate()
        val last = java.time.Instant.ofEpochMilli(endMillis - 1).atZone(zone).toLocalDate()
        val days = java.time.temporal.ChronoUnit.DAYS.between(first, last) + 1
        if (birthdayLike && (allDay || span >= dayMillis) && days >= 2) return true
        return when (repeat) {
            EventRepeat.WEEKLY -> days >= 7L * every
            EventRepeat.MONTHLY -> days >= 28L * every
            EventRepeat.YEARLY -> days >= 32L
            else -> false
        }
    }

/** El mismo evento sin un fin imposible (ver [hasImpossibleSpan]); si no lo tiene, el mismo. */
fun Event.withSaneEnd(): Event = if (hasImpossibleSpan) copy(endMillis = 0L) else this

/** Duración del evento: de la hora de inicio a la de fin, o una hora si no se indicó fin (o el fin es imposible). */
val Event.durationMillis: Long
    get() = if (endMillis > startMillis && !hasImpossibleSpan) endMillis - startMillis else DEFAULT_EVENT_DURATION_MILLIS

/** Hora de fin efectiva (la indicada o una hora después del inicio). */
val Event.endTimeMillis: Long get() = startMillis + durationMillis

/** Opciones de recordatorio previstas en la especificación. */
/** Unidad de un aviso personalizado. Un mes son 30 días. */
enum class ReminderUnit(val minutes: Int, private val es: String, private val en: String, private val fr: String, private val de: String, private val ita: String, private val ja: String) {
    MINUTES(1, "Minutos", "Minutes", "Minutes", "Minuten", "Minuti", "分"),
    HOURS(60, "Horas", "Hours", "Heures", "Stunden", "Ore", "時間"),
    DAYS(24 * 60, "Días", "Days", "Jours", "Tage", "Giorni", "日"),
    MONTHS(30 * 24 * 60, "Meses", "Months", "Mois", "Monate", "Mesi", "か月"),
    ;

    val label: String get() = tr(es, en, fr, de, ita, ja)
}

object ReminderOptions {
    val presets: List<Pair<Int, String>>
        get() = listOf(
            5 to tr("5 minutos antes", "5 minutes before", "5 minutes avant", "5 Minuten vorher", "5 minuti prima", "5 分前"),
            15 to tr("15 minutos antes", "15 minutes before", "15 minutes avant", "15 Minuten vorher", "15 minuti prima", "15 分前"),
            30 to tr("30 minutos antes", "30 minutes before", "30 minutes avant", "30 Minuten vorher", "30 minuti prima", "30 分前"),
            60 to tr("1 hora antes", "1 hour before", "1 heure avant", "1 Stunde vorher", "1 ora prima", "1 時間前"),
            1440 to tr("1 día antes", "1 day before", "1 jour avant", "1 Tag vorher", "1 giorno prima", "1 日前"),
        )

    /** Minutos de un aviso «[count] [unit] antes» (como máximo un año). */
    fun minutesOf(count: Int, unit: ReminderUnit): Int =
        (count.coerceAtLeast(0).toLong() * unit.minutes).coerceAtMost(MAX_REMINDER_MINUTES.toLong()).toInt()

    const val MAX_REMINDER_MINUTES = 365 * 24 * 60

    /** Minutos de un aviso a partir de horas y minutos escritos por el usuario. */
    fun minutesOf(hours: Int, minutes: Int): Int = (hours.coerceIn(0, 24 * 30) * 60 + minutes.coerceIn(0, 59)).coerceAtMost(60 * 24 * 30)

    /** «30 minutos antes», «1 hora antes», «2 h 15 min antes»... */
    fun label(minutes: Int): String {
        presets.firstOrNull { it.first == minutes }?.let { return it.second }
        if (minutes <= 0) return tr("A la hora del evento", "At the time of the event", "À l’heure de l’événement", "Zum Beginn des Termins", "All’ora dell’evento", "予定の時刻")
        val h = minutes / 60
        val m = minutes % 60
        if (minutes % ReminderUnit.MONTHS.minutes == 0) {
            val n = minutes / ReminderUnit.MONTHS.minutes
            return if (n == 1) tr("1 mes antes", "1 month before", "1 mois avant", "1 Monat vorher", "1 mese prima", "1 か月前")
            else tr("$n meses antes", "$n months before", "$n mois avant", "$n Monate vorher", "$n mesi prima", "${n} か月前")
        }
        if (minutes % ReminderUnit.DAYS.minutes == 0) {
            val n = minutes / ReminderUnit.DAYS.minutes
            return tr("$n días antes", "$n days before", "$n jours avant", "$n Tage vorher", "$n giorni prima", "${n} 日前")
        }
        return when {
            h == 0 -> tr("$m min antes", "$m min before", "$m min avant", "$m Min. vorher", "$m min prima", "${m} 分前")
            m == 0 -> tr("$h h antes", "$h h before", "$h h avant", "$h Std. vorher", "$h h prima", "${h} 時間前")
            else -> tr("$h h $m min antes", "$h h $m min before", "$h h $m min avant", "$h Std. $m Min. vorher", "$h h $m min prima", "${h} 時間 ${m} 分前")
        }
    }

    /** Lista legible de avisos, del más lejano al más cercano. */
    fun summary(reminders: List<Int>): String =
        if (reminders.isEmpty()) tr("Sin aviso", "No reminder", "Pas de rappel", "Keine Erinnerung", "Nessun promemoria", "リマインダーなし")
        else reminders.distinct().sortedDescending().joinToString(" · ") { label(it) }
}
