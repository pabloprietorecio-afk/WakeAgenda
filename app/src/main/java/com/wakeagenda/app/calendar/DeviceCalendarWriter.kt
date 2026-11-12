package com.wakeagenda.app.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.durationMillis
import com.wakeagenda.app.domain.model.endTimeMillis
import com.wakeagenda.app.domain.model.dayCount
import com.wakeagenda.app.domain.model.startDate
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/** Una copia de un evento tal como está ahora en el calendario del móvil. */
data class DeviceEventRow(
    val id: Long,
    val calendarId: Long,
    val title: String?,
    val beginMillis: Long,
    val allDay: Boolean,
    val location: String?,
    val description: String?,
    /** Fin (DTEND) y duración de la copia; la regla de repetición y las fechas excluidas (null = no se repite / ninguna). */
    val endMillis: Long = 0L,
    val duration: String? = null,
    val rrule: String? = null,
    val exdate: String? = null,
    /** Si es una ocurrencia modificada de una serie: el id de la serie (local o de sincronización). */
    val originalId: Long? = null,
    val originalSyncId: String? = null,
) {
    /** Ocurrencia modificada de una serie (una «excepción»): no se puede borrar sin más, se cancela. */
    val isException: Boolean get() = originalId != null || !originalSyncId.isNullOrBlank()
}

/** Campos de la copia del móvil que se pueden escribir por separado (ver [DeviceCalendarWriter.update]). */
enum class DeviceField { TITLE, LOCATION, DESCRIPTION, TIMING, REPEAT }

/**
 * Crea, actualiza y borra en los calendarios del móvil las copias de los eventos de WakeAgenda. Android se encarga de
 * subirlas a la cuenta (Google, Outlook…) con el sincronizador de esa cuenta.
 *
 * Los fallos de escritura devuelven null/false (quien llama conserva el enlace y reintenta más tarde); los de lectura
 * se propagan como excepción para no confundir «no se pudo leer» con «el evento ya no existe».
 */
@Singleton
class DeviceCalendarWriter @Inject constructor(@ApplicationContext private val context: Context) {

    fun hasWritePermission(): Boolean =
        granted(Manifest.permission.READ_CALENDAR) && granted(Manifest.permission.WRITE_CALENDAR)

    private fun granted(permission: String) = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Crea la copia en el calendario [calendarId]; devuelve el id del evento del móvil o null si no se pudo. */
    suspend fun insert(calendarId: Long, event: Event): Long? = withContext(Dispatchers.IO) {
        if (!hasWritePermission()) return@withContext null
        try {
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values(event, calendarId))
            uri?.let { ContentUris.parseId(it) }?.takeIf { it > 0 }?.also { writeReminders(it, event) }
        } catch (e: RuntimeException) {
            null
        }
    }

    /**
     * Actualiza la copia; false si no existe ya o no se pudo escribir. Con [fields] solo se escriben esos campos (el
     * resto se queda como está en el calendario) y con [withReminders] = false no se tocan sus avisos.
     */
    suspend fun update(
        deviceEventId: Long,
        event: Event,
        fields: Set<DeviceField>? = null,
        withReminders: Boolean = true,
    ): Boolean = withContext(Dispatchers.IO) {
        if (!hasWritePermission()) return@withContext false
        try {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, deviceEventId)
            val all = values(event, null)
            val values = if (fields == null) all else ContentValues(all).apply {
                val wanted = keysFor(fields)
                all.keySet().filterNot { it in wanted }.forEach(::remove)
            }
            val updated = if (values.size() == 0) {
                // Nada que escribir en el evento (p. ej. solo cambiaron los avisos): basta con que la copia siga ahí.
                read(listOf(deviceEventId)).containsKey(deviceEventId)
            } else {
                context.contentResolver.update(uri, values, null, null) > 0
            }
            updated.also { if (it && withReminders) writeReminders(deviceEventId, event) }
        } catch (e: RuntimeException) {
            false
        }
    }

    /** Columnas del calendario que corresponden a cada grupo de [DeviceField]. */
    private fun keysFor(fields: Set<DeviceField>): Set<String> = buildSet {
        if (DeviceField.TITLE in fields) add(CalendarContract.Events.TITLE)
        if (DeviceField.LOCATION in fields) add(CalendarContract.Events.EVENT_LOCATION)
        if (DeviceField.DESCRIPTION in fields) add(CalendarContract.Events.DESCRIPTION)
        if (DeviceField.TIMING in fields || DeviceField.REPEAT in fields) {
            addAll(
                listOf(
                    CalendarContract.Events.DTSTART, CalendarContract.Events.DTEND, CalendarContract.Events.DURATION,
                    CalendarContract.Events.EVENT_TIMEZONE, CalendarContract.Events.EVENT_END_TIMEZONE, CalendarContract.Events.ALL_DAY,
                ),
            )
        }
        // La regla solo se reescribe si cambió la repetición; las fechas excluidas del original nunca se tocan.
        if (DeviceField.REPEAT in fields) add(CalendarContract.Events.RRULE)
    }

    /**
     * Deja en la copia exactamente los avisos del evento, ni más ni menos. Sin esto, un evento sin aviso en WakeAgenda
     * podía acabar con el aviso por defecto del calendario de destino. Los avisos que el calendario no admite
     * (más de [CalendarExport.MAX_DEVICE_REMINDERS] o con más de [CalendarExport.MAX_DEVICE_REMINDER_MINUTES] minutos)
     * se omiten.
     */
    private fun writeReminders(deviceEventId: Long, event: Event) {
        val resolver = context.contentResolver
        resolver.delete(CalendarContract.Reminders.CONTENT_URI, "${CalendarContract.Reminders.EVENT_ID} = ?", arrayOf(deviceEventId.toString()))
        for (minutes in CalendarExport.deviceReminders(event.reminders, event.allDay)) {
            resolver.insert(
                CalendarContract.Reminders.CONTENT_URI,
                ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, deviceEventId)
                    put(CalendarContract.Reminders.MINUTES, minutes)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                },
            )
        }
    }

    suspend fun delete(deviceEventId: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasWritePermission()) return@withContext false
        try {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, deviceEventId)
            context.contentResolver.delete(uri, null, null) > 0
        } catch (e: RuntimeException) {
            false
        }
    }

    /**
     * Cancela una sola ocurrencia de una serie del calendario del móvil, como hace la app de Google Calendar: se crea
     * una «excepción» cancelada para la ocurrencia que empieza en [instanceBeginMillis] (el BEGIN de la tabla de
     * ocurrencias). Google la sube como «esta ocurrencia eliminada».
     */
    suspend fun cancelInstance(seriesDeviceId: Long, instanceBeginMillis: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasWritePermission()) return@withContext false
        try {
            val uri = CalendarContract.Events.CONTENT_EXCEPTION_URI.buildUpon().also { ContentUris.appendId(it, seriesDeviceId) }.build()
            val values = ContentValues().apply {
                put(CalendarContract.Events.ORIGINAL_INSTANCE_TIME, instanceBeginMillis)
                put(CalendarContract.Events.STATUS, CalendarContract.Events.STATUS_CANCELED)
            }
            context.contentResolver.insert(uri, values) != null
        } catch (e: RuntimeException) {
            false
        }
    }

    /** Cancela una ocurrencia modificada (excepción) de una serie: borrarla sin más haría reaparecer la original. */
    suspend fun cancelException(deviceEventId: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasWritePermission()) return@withContext false
        try {
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, deviceEventId)
            val values = ContentValues().apply { put(CalendarContract.Events.STATUS, CalendarContract.Events.STATUS_CANCELED) }
            context.contentResolver.update(uri, values, null, null) > 0
        } catch (e: RuntimeException) {
            false
        }
    }

    /**
     * Inicio (BEGIN, ms) de la ocurrencia de la serie [deviceEventId] que cae en el día [epochDay] (en tu zona; en las
     * de todo el día, en UTC, que es como las guarda Android), o null si ese día no tiene ninguna.
     */
    suspend fun instanceBegin(deviceEventId: Long, epochDay: Long, zone: ZoneId = ZoneId.systemDefault()): Long? = withContext(Dispatchers.IO) {
        val day = java.time.LocalDate.ofEpochDay(epochDay)
        // Se mira un día de más por cada lado: las de todo el día van a medianoche UTC.
        val from = day.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = day.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()
        val projection = arrayOf(CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY)
        val selection = "${CalendarContract.Instances.EVENT_ID} = ?"
        context.contentResolver.query(uri, projection, selection, arrayOf(deviceEventId.toString()), null)?.use { c ->
            while (c.moveToNext()) {
                val begin = c.getLong(0)
                val instantZone = if (c.getInt(1) == 1) java.time.ZoneOffset.UTC else zone
                if (java.time.Instant.ofEpochMilli(begin).atZone(instantZone).toLocalDate() == day) return@withContext begin
            }
        }
        null
    }

    /**
     * Añade [epochDay] a las fechas excluidas (EXDATE) de un evento que se repite del móvil, conservando las que ya
     * tuviera: esa ocurrencia desaparece del calendario original y el resto de la serie sigue igual.
     */
    suspend fun excludeDay(deviceEventId: Long, epochDay: Long): Boolean = withContext(Dispatchers.IO) {
        if (!hasWritePermission()) return@withContext false
        try {
            val row = read(listOf(deviceEventId))[deviceEventId] ?: return@withContext false
            // Los eventos de «todo el día» van a medianoche UTC; los demás, a su hora de inicio.
            val zone = if (row.allDay) java.time.ZoneOffset.UTC else ZoneId.systemDefault()
            val added = CalendarExport.exdate(setOf(epochDay), row.beginMillis, zone) ?: return@withContext false
            val merged = listOfNotNull(row.exdate?.takeIf { it.isNotBlank() }, added).joinToString(",")
            val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, deviceEventId)
            val values = ContentValues().apply { put(CalendarContract.Events.EXDATE, merged) }
            context.contentResolver.update(uri, values, null, null) > 0
        } catch (e: RuntimeException) {
            false
        }
    }

    /** Las copias que siguen existiendo (no borradas) entre [ids]. Lanza excepción si el sistema no responde. */
    suspend fun read(ids: Collection<Long>): Map<Long, DeviceEventRow> = withContext(Dispatchers.IO) {
        val found = HashMap<Long, DeviceEventRow>()
        val projection = arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.CALENDAR_ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.ALL_DAY,
            CalendarContract.Events.EVENT_LOCATION,
            CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.DTEND,
            CalendarContract.Events.DURATION,
            CalendarContract.Events.RRULE,
            CalendarContract.Events.EXDATE,
            CalendarContract.Events.ORIGINAL_ID,
            CalendarContract.Events.ORIGINAL_SYNC_ID,
        )
        for (chunk in ids.distinct().chunked(400)) {
            val selection = "${CalendarContract.Events._ID} IN (${chunk.joinToString(",") { "?" }}) AND ${CalendarContract.Events.DELETED} = 0"
            val args = chunk.map { it.toString() }.toTypedArray()
            val cursor = context.contentResolver.query(CalendarContract.Events.CONTENT_URI, projection, selection, args, null)
                ?: throw IllegalStateException("El calendario del móvil no responde")
            cursor.use { c ->
                while (c.moveToNext()) {
                    val row = DeviceEventRow(
                        c.getLong(0), c.getLong(1), c.getString(2), c.getLong(3), c.getInt(4) == 1, c.getString(5), c.getString(6),
                        endMillis = c.getLong(7), duration = c.getString(8), rrule = c.getString(9), exdate = c.getString(10),
                        originalId = if (c.isNull(11)) null else c.getLong(11), originalSyncId = c.getString(12),
                    )
                    found[row.id] = row
                }
            }
        }
        found
    }

    private fun values(event: Event, calendarId: Long?): ContentValues = ContentValues().apply {
        if (calendarId != null) put(CalendarContract.Events.CALENDAR_ID, calendarId)
        put(CalendarContract.Events.TITLE, event.title)
        put(CalendarContract.Events.EVENT_LOCATION, event.location)
        put(CalendarContract.Events.DESCRIPTION, event.description)
        val zone = ZoneId.systemDefault()
        if (event.allDay) {
            // Android exige que los de todo el día vayan a medianoche UTC y con zona UTC (de su primer día al siguiente
            // del último, que no se incluye).
            val first = event.startDate(zone)
            val days = event.dayCount(zone).toLong()
            val startUtc = first.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
            put(CalendarContract.Events.DTSTART, startUtc)
            put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
            put(CalendarContract.Events.ALL_DAY, 1)
            val rule = CalendarExport.rrule(event.repeat, event.repeatEvery, event.repeatUntilEpochDay, zone, allDay = true)
            if (rule == null) {
                put(CalendarContract.Events.DTEND, first.plusDays(days).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli())
                putNull(CalendarContract.Events.DURATION)
                putNull(CalendarContract.Events.RRULE)
            } else {
                putNull(CalendarContract.Events.DTEND)
                put(CalendarContract.Events.DURATION, "P${days}D")
                put(CalendarContract.Events.RRULE, rule)
            }
            val exdate = if (rule == null) null else CalendarExport.exdate(event.excludedDays, startUtc, java.time.ZoneOffset.UTC)
            if (exdate != null) put(CalendarContract.Events.EXDATE, exdate) else putNull(CalendarContract.Events.EXDATE)
            return@apply
        }
        put(CalendarContract.Events.DTSTART, event.startMillis)
        // La zona del evento (la de su calendario original, p. ej. la del aeropuerto de un vuelo) en vez de la del
        // móvil: si no, Google Calendar pasaría a mostrarlo en hora de Madrid.
        put(CalendarContract.Events.EVENT_TIMEZONE, event.timeZone ?: TimeZone.getDefault().id)
        // Y la del fin si es otra (la llegada de un vuelo); si no, ninguna (= la del inicio).
        put(CalendarContract.Events.EVENT_END_TIMEZONE, event.endTimeZone)
        put(CalendarContract.Events.ALL_DAY, 0)
        val rule = CalendarExport.rrule(event.repeat, event.repeatEvery, event.repeatUntilEpochDay, zone)
        if (rule == null) {
            put(CalendarContract.Events.DTEND, event.endTimeMillis)
            putNull(CalendarContract.Events.DURATION)
            putNull(CalendarContract.Events.RRULE)
        } else {
            // Android exige DURATION (y no DTEND) en los eventos que se repiten.
            putNull(CalendarContract.Events.DTEND)
            put(CalendarContract.Events.DURATION, "P${(event.durationMillis / 1000).coerceAtLeast(60)}S")
            put(CalendarContract.Events.RRULE, rule)
        }
        // Las ocurrencias borradas de la serie en WakeAgenda también desaparecen de la copia.
        val exdate = if (rule == null) null else CalendarExport.exdate(event.excludedDays, event.startMillis, zone)
        if (exdate != null) put(CalendarContract.Events.EXDATE, exdate) else putNull(CalendarContract.Events.EXDATE)
    }
}
