package com.wakeagenda.app.domain.model

import com.wakeagenda.app.i18n.tr
import java.time.DayOfWeek

enum class RepeatMode(private val es: String, private val en: String) {
    ONCE("Una vez", "Once"),
    DAILY("Diaria", "Daily"),
    WEEKDAYS("Lun a vie", "Mon to Fri"),
    WEEKENDS("Fines de semana", "Weekends"),
    CUSTOM("Personalizada", "Custom"),
    /** Periódica: cada N días/semanas/meses/años desde una fecha (ver [Alarm.repeatUnit]). */
    EVERY("Periódica", "Recurring"),
    ;

    val label: String get() = tr(es, en)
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

enum class EventCategory(private val es: String, private val en: String) {
    PERSONAL("Personal", "Personal"),
    WORK("Trabajo", "Work"),
    HEALTH("Salud", "Health"),
    TRAVEL("Viajes", "Travel"),
    STUDIES("Estudios", "Studies"),
    FAMILY("Familia", "Family"),
    BIRTHDAY("Cumpleaños", "Birthday"),
    ANNIVERSARY("Aniversarios", "Anniversaries"),
    ;

    val label: String get() = tr(es, en)
}

/** Cada cuánto se repite un evento. */
enum class EventRepeat(private val es: String, private val en: String) {
    NONE("No se repite", "Does not repeat"),
    DAILY("Cada N días", "Every N days"),
    WEEKLY("Cada N semanas", "Every N weeks"),
    MONTHLY("Cada N meses", "Every N months"),
    YEARLY("Cada N años", "Every N years"),
    ;

    val label: String get() = tr(es, en)
}

data class Event(
    val id: Long = 0,
    val title: String,
    val startMillis: Long,
    val location: String = "",
    val description: String = "",
    val category: EventCategory = EventCategory.PERSONAL,
    val reminderMinutes: Int = 15,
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
)

/** Opciones de recordatorio previstas en la especificación. */
object ReminderOptions {
    val presets: List<Pair<Int, String>>
        get() = listOf(
            5 to tr("5 minutos antes", "5 minutes before"),
            15 to tr("15 minutos antes", "15 minutes before"),
            30 to tr("30 minutos antes", "30 minutes before"),
            60 to tr("1 hora antes", "1 hour before"),
            1440 to tr("1 día antes", "1 day before"),
        )
}
