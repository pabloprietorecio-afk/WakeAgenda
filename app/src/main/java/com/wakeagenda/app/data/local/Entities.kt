package com.wakeagenda.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.RepeatMode

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val label: String,
    val soundUri: String?,
    val volume: Float,
    val vibrate: Boolean,
    val repeatMode: String,
    val customDaysMask: Int,
    val enabled: Boolean,
    val dateEpochDay: Long? = null,
    val gradualVolume: Boolean = true,
    val repeatUnit: String = "NONE",
    val repeatEvery: Int = 1,
    val repeatUntilEpochDay: Long? = null,
)

@Entity(tableName = "events")
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val startMillis: Long,
    val location: String,
    val description: String,
    val category: String,
    val reminderMinutes: Int,
    val weatherAdvice: String?,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val weatherCode: Int? = null,
    val weatherTempC: Int? = null,
    val weatherUpdatedAt: Long = 0L,
    /** Identificador del evento en el calendario del móvil si se importó de allí (null = creado en la app). */
    val externalId: String? = null,
    /** Copias del evento en calendarios del móvil («calendario:evento:huella», separadas por comas). */
    val calendarLinks: String = "",
    /** Repetición: unidad («NONE», «DAILY»…), cada cuántas unidades y último día (epoch day) o null. */
    val repeatUnit: String = "NONE",
    val repeatEvery: Int = 1,
    val repeatUntilEpochDay: Long? = null,
    /** Hora de fin (ms); 0 = sin indicar. */
    val endMillis: Long = 0L,
    /** Avisos: minutos antes, separados por comas («5,1440»). Vacío = sin aviso. */
    val reminders: String = "",
    /** Días (epoch day) de la serie borrados, separados por comas. */
    val excludedDays: String = "",
    /** «Recordatorio con alarma»: los avisos suenan como una alarma. */
    val alarmReminder: Boolean = false,
    /** Evento de todo el día (puede abarcar varios días). */
    val allDay: Boolean = false,
    /** Color propio del evento (ARGB); null = el de la categoría. */
    val colorArgb: Int? = null,
    /** Zona horaria del evento en su calendario original (v11); null = la del móvil. */
    val timeZone: String? = null,
    /** Zona horaria del fin si es otra (v12; la llegada de un vuelo); null = la del inicio. */
    val endTimeZone: String? = null,
)

fun parseMinutesList(text: String): List<Int> =
    text.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it >= 0 }.distinct().sorted()

fun parseDaysSet(text: String): Set<Long> = text.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()

/** Una respuesta a una pregunta (de la alarma o del Trivial), para XP y estadísticas. */
@Entity(tableName = "answer_records")
data class AnswerRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val category: String,
    val correct: Boolean,
    val source: String,
    val points: Int,
)

/** Nota sin fecha (pósit). [color] es el índice de su color en la paleta de pósits. */
@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val color: Int,
    val pinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)

fun AlarmEntity.toDomain() = Alarm(
    id = id, hour = hour, minute = minute, label = label, soundUri = soundUri,
    volume = volume, vibrate = vibrate,
    repeatMode = runCatching { RepeatMode.valueOf(repeatMode) }.getOrDefault(RepeatMode.ONCE),
    customDaysMask = customDaysMask, enabled = enabled, dateEpochDay = dateEpochDay,
    gradualVolume = gradualVolume,
    repeatUnit = runCatching { EventRepeat.valueOf(repeatUnit) }.getOrDefault(EventRepeat.NONE),
    repeatEvery = repeatEvery.coerceAtLeast(1), repeatUntilEpochDay = repeatUntilEpochDay,
)

fun Alarm.toEntity() = AlarmEntity(
    id = id, hour = hour, minute = minute, label = label, soundUri = soundUri,
    volume = volume, vibrate = vibrate, repeatMode = repeatMode.name,
    customDaysMask = customDaysMask, enabled = enabled, dateEpochDay = dateEpochDay,
    gradualVolume = gradualVolume,
    repeatUnit = repeatUnit.name, repeatEvery = repeatEvery, repeatUntilEpochDay = repeatUntilEpochDay,
)

fun EventEntity.toDomain() = Event(
    id = id, title = title, startMillis = startMillis, location = location,
    description = description,
    category = runCatching { EventCategory.valueOf(category) }.getOrDefault(EventCategory.PERSONAL),
    reminders = parseMinutesList(reminders), weatherAdvice = weatherAdvice,
    latitude = latitude, longitude = longitude, weatherCode = weatherCode,
    weatherTempC = weatherTempC, weatherUpdatedAt = weatherUpdatedAt,
    externalId = externalId, calendarLinks = calendarLinks,
    repeat = runCatching { EventRepeat.valueOf(repeatUnit) }.getOrDefault(EventRepeat.NONE),
    repeatEvery = repeatEvery.coerceAtLeast(1), repeatUntilEpochDay = repeatUntilEpochDay,
    endMillis = endMillis, excludedDays = parseDaysSet(excludedDays), alarmReminder = alarmReminder,
    allDay = allDay, colorArgb = colorArgb, timeZone = timeZone, endTimeZone = endTimeZone,
)

fun Event.toEntity() = EventEntity(
    id = id, title = title, startMillis = startMillis, location = location,
    description = description, category = category.name,
    // La columna «reminderMinutes» es anterior a los avisos múltiples: se mantiene con el primero por compatibilidad.
    reminderMinutes = reminders.minOrNull() ?: 15, weatherAdvice = weatherAdvice,
    latitude = latitude, longitude = longitude, weatherCode = weatherCode,
    weatherTempC = weatherTempC, weatherUpdatedAt = weatherUpdatedAt,
    externalId = externalId, calendarLinks = calendarLinks,
    repeatUnit = repeat.name, repeatEvery = repeatEvery, repeatUntilEpochDay = repeatUntilEpochDay,
    endMillis = endMillis,
    reminders = reminders.distinct().sorted().joinToString(","),
    excludedDays = excludedDays.sorted().joinToString(","),
    alarmReminder = alarmReminder,
    allDay = allDay,
    colorArgb = colorArgb,
    timeZone = timeZone,
    endTimeZone = endTimeZone,
)
