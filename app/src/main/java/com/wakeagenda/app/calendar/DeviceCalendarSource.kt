package com.wakeagenda.app.calendar

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lee los calendarios que ya tiene el móvil (Google, Outlook/Hotmail, Exchange... los que el usuario haya
 * añadido en los ajustes del teléfono). Esta clase solo lee; escribir es cosa de [DeviceCalendarWriter].
 *
 * Los fallos del sistema (permiso retirado, proveedor caído...) se propagan como excepción: quien llama decide qué
 * decirle al usuario. Antes se convertían en una lista vacía y la app anunciaba «no hay eventos» sin ser cierto.
 */
@Singleton
class DeviceCalendarSource @Inject constructor(@ApplicationContext private val context: Context) {

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    suspend fun calendars(): List<DeviceCalendar> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.SYNC_EVENTS,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
        )
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI, projection, null, null,
            "${CalendarContract.Calendars.ACCOUNT_NAME} ASC, ${CalendarContract.Calendars.CALENDAR_DISPLAY_NAME} ASC",
        )?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(DeviceCalendar(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getInt(3) == 1, c.getInt(4) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR))
                }
            }
        }.orEmpty()
    }

    /**
     * Cuántos eventos (ocurrencias) tiene cada calendario del móvil entre [fromMillis] y [toMillis], sin tener en cuenta
     * qué calendarios están marcados. Sirve para ver si un evento llega al móvil y en qué calendario está.
     */
    suspend fun instanceCounts(fromMillis: Long, toMillis: Long): Map<Long, Int> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyMap()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, fromMillis)
            ContentUris.appendId(it, toMillis)
        }.build()
        val counts = HashMap<Long, Int>()
        context.contentResolver.query(uri, arrayOf(CalendarContract.Instances.CALENDAR_ID), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                counts[id] = (counts[id] ?: 0) + 1
            }
        }
        counts
    }

    suspend fun instances(calendarIds: Set<Long>, fromMillis: Long, toMillis: Long): List<RawInstance> = withContext(Dispatchers.IO) {
        if (!hasPermission() || calendarIds.isEmpty()) return@withContext emptyList()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, fromMillis)
            ContentUris.appendId(it, toMillis)
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DESCRIPTION,
            CalendarContract.Instances.END,
            CalendarContract.Instances.EVENT_TIMEZONE,
            CalendarContract.Instances.EVENT_END_TIMEZONE,
        )
        val ids = calendarIds.toList()
        val selection = "${CalendarContract.Instances.CALENDAR_ID} IN (${ids.joinToString(",") { "?" }})"
        val args = ids.map { it.toString() }.toTypedArray()
        val rows = context.contentResolver.query(uri, projection, selection, args, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        RawInstance(
                            c.getLong(0), c.getString(1), c.getLong(2), c.getInt(3) == 1, c.getString(4), c.getString(5),
                            endMillis = c.getLong(6), timeZone = c.getString(7), endTimeZone = c.getString(8),
                        ),
                    )
                }
            }
        }.orEmpty()
        // Los avisos del original: sin ellos WakeAgenda inventaba uno por defecto en eventos que no lo tenían.
        val reminders = reminders(rows.map { it.eventId }.toSet())
        rows.map { it.copy(reminderMinutes = reminders[it.eventId].orEmpty()) }
    }

    /**
     * Los eventos que se repiten de los calendarios [calendarIds], cada uno una sola vez con su regla (no sus
     * ocurrencias), con las fechas excluidas y las ocurrencias modificadas o canceladas. Lanza excepción si el sistema
     * no responde, para no confundir un fallo con «ya no hay series» y borrar lo importado.
     */
    suspend fun series(calendarIds: Set<Long>): List<RawSeries> = withContext(Dispatchers.IO) {
        if (!hasPermission() || calendarIds.isEmpty()) return@withContext emptyList()
        val projection = arrayOf(
            CalendarContract.Events._ID,
            CalendarContract.Events.TITLE,
            CalendarContract.Events.DTSTART,
            CalendarContract.Events.ALL_DAY,
            CalendarContract.Events.EVENT_LOCATION,
            CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.RRULE,
            CalendarContract.Events.DURATION,
            CalendarContract.Events.EXDATE,
            CalendarContract.Events._SYNC_ID,
            CalendarContract.Events.EVENT_TIMEZONE,
            CalendarContract.Events.EVENT_END_TIMEZONE,
        )
        val ids = calendarIds.toList()
        val selection = "${CalendarContract.Events.CALENDAR_ID} IN (${ids.joinToString(",") { "?" }}) AND " +
            "${CalendarContract.Events.RRULE} IS NOT NULL AND ${CalendarContract.Events.DELETED} = 0"
        class Row(val s: RawSeries, val syncId: String?)
        val rows = ArrayList<Row>()
        val cursor = context.contentResolver.query(CalendarContract.Events.CONTENT_URI, projection, selection, ids.map { it.toString() }.toTypedArray(), null)
            ?: throw IllegalStateException("El calendario del móvil no responde")
        cursor.use { c ->
            while (c.moveToNext()) {
                val rule = c.getString(6)?.takeIf { it.isNotBlank() } ?: continue
                rows += Row(
                    RawSeries(
                        eventId = c.getLong(0), title = c.getString(1), beginMillis = c.getLong(2), allDay = c.getInt(3) == 1,
                        location = c.getString(4), description = c.getString(5), rrule = rule,
                        durationMillis = CalendarImport.parseDurationMillis(c.getString(7)), exdate = c.getString(8),
                        timeZone = c.getString(10), endTimeZone = c.getString(11),
                    ),
                    c.getString(9),
                )
            }
        }
        if (rows.isEmpty()) return@withContext emptyList()
        // Ocurrencias modificadas o canceladas: apuntan a la serie por su id o, en cuentas sincronizadas, por el id de sincronización.
        val exceptions = HashMap<Long, MutableList<Long>>()
        val bySync = rows.mapNotNull { r -> r.syncId?.let { it to r.s.eventId } }.toMap()
        val exProjection = arrayOf(
            CalendarContract.Events.ORIGINAL_ID,
            CalendarContract.Events.ORIGINAL_SYNC_ID,
            CalendarContract.Events.ORIGINAL_INSTANCE_TIME,
        )
        val exSelection = "${CalendarContract.Events.CALENDAR_ID} IN (${ids.joinToString(",") { "?" }}) AND " +
            "(${CalendarContract.Events.ORIGINAL_ID} IS NOT NULL OR ${CalendarContract.Events.ORIGINAL_SYNC_ID} IS NOT NULL) AND " +
            "${CalendarContract.Events.DELETED} = 0"
        context.contentResolver.query(CalendarContract.Events.CONTENT_URI, exProjection, exSelection, ids.map { it.toString() }.toTypedArray(), null)?.use { c ->
            while (c.moveToNext()) {
                val seriesId = (if (c.isNull(0)) null else c.getLong(0)) ?: c.getString(1)?.let { bySync[it] } ?: continue
                exceptions.getOrPut(seriesId) { mutableListOf() }.add(c.getLong(2))
            }
        }
        val reminders = reminders(rows.map { it.s.eventId }.toSet())
        rows.map { it.s.copy(exceptionTimes = exceptions[it.s.eventId].orEmpty(), reminderMinutes = reminders[it.s.eventId].orEmpty()) }
    }

    /**
     * Avisos de cada evento (minutos antes). Solo los que avisan en el móvil (notificación o el valor por defecto del
     * calendario): los de correo o SMS no se tienen en cuenta. Un aviso «por defecto» sin minutos concretos cuenta
     * como [CalendarImport.DEFAULT_REMINDER_MINUTES].
     */
    private fun reminders(eventIds: Set<Long>): Map<Long, List<Int>> {
        if (eventIds.isEmpty()) return emptyMap()
        val out = HashMap<Long, MutableList<Int>>()
        val projection = arrayOf(
            CalendarContract.Reminders.EVENT_ID,
            CalendarContract.Reminders.MINUTES,
            CalendarContract.Reminders.METHOD,
        )
        for (chunk in eventIds.toList().chunked(400)) {
            val selection = "${CalendarContract.Reminders.EVENT_ID} IN (${chunk.joinToString(",") { "?" }})"
            context.contentResolver.query(
                CalendarContract.Reminders.CONTENT_URI, projection, selection, chunk.map { it.toString() }.toTypedArray(),
                "${CalendarContract.Reminders._ID} ASC", // el orden en que se crearon en el calendario original
            )?.use { c ->
                while (c.moveToNext()) {
                    val method = c.getInt(2)
                    if (method != CalendarContract.Reminders.METHOD_ALERT && method != CalendarContract.Reminders.METHOD_DEFAULT) continue
                    // Solo -1 significa «el aviso por defecto del calendario»; otros negativos son avisos DESPUÉS del inicio, que en
                    // los eventos de todo el día es como Google guarda «el mismo día a las 9:00» (-540).
                    val minutes = c.getInt(1).let { if (it == CalendarContract.Reminders.MINUTES_DEFAULT) CalendarImport.DEFAULT_REMINDER_MINUTES else it }
                    out.getOrPut(c.getLong(0)) { mutableListOf() }.add(minutes)
                }
            }
        }
        return out
    }
}
