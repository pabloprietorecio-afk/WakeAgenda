package com.wakeagenda.app.calendar

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.domain.scheduling.EventReminderScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Resultado de una sincronización con el calendario del móvil. */
sealed interface SyncResult {
    /** [total] eventos al día; [created] nuevos; [removed] borrados por haber desaparecido del móvil; [failed] que no se pudieron guardar. */
    data class Done(val total: Int, val created: Int, val removed: Int, val failed: Int) : SyncResult

    /** La app no tiene (o ya no tiene) permiso para leer el calendario. */
    object NoPermission : SyncResult

    /** El sistema falló al leer el calendario; [detail] es solo para diagnóstico. */
    data class Failed(val detail: String) : SyncResult
}

/**
 * Trae los eventos de los calendarios del móvil a la agenda y los mantiene al día.
 *
 * - Una sola sincronización a la vez ([mutex]): el botón manual y la automática no se pisan.
 * - Cada evento se guarda por separado: si uno falla, los demás siguen (antes un fallo cortaba la importación a medias).
 * - Solo los [CalendarImport.MAX_REMINDERS] eventos más próximos programan aviso, para no agotar el límite de alarmas
 *   de Android; el resto se guarda sin aviso y lo recibe cuando se acerca, en una sincronización posterior.
 * - Lo que ya no está en el calendario del móvil (borrado, movido de hora, calendario desactivado) se quita de la agenda.
 * - Si se activa la sincronización automática: se actualiza SIEMPRE al abrir o volver a la app y, mientras está
 *   abierta, cada vez que el calendario del móvil cambia; con la app cerrada lo hace [CalendarBackgroundSync].
 * - Las peticiones automáticas se atienden de una en una y nunca se cancela una sincronización a medias: si el
 *   calendario cambia mientras se sincroniza, se vuelve a sincronizar al terminar (ningún cambio se queda fuera).
 * - Tras importar se cuadran en los dos sentidos los eventos creados en WakeAgenda y copiados al móvil ([CalendarTwoWay]).
 */
@Singleton
class CalendarSyncer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val source: DeviceCalendarSource,
    private val events: EventRepository,
    private val reminders: EventReminderScheduler,
    private val prefs: UserPrefs,
    private val twoWay: CalendarTwoWay,
) {
    private val mutex = CalendarLock.mutex
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var observer: ContentObserver? = null

    /**
     * Peticiones de sincronización automática (el valor es la espera antes de empezar, en ms). CONFLATED: las que
     * llegan mientras se sincroniza se juntan en UNA sola pasada más, que empieza al acabar la actual.
     */
    private val requests = Channel<Long>(Channel.CONFLATED)

    init {
        scope.launch {
            for (wait in requests) {
                if (wait > 0) delay(wait)
                // Lo que llegó durante la espera ya lo cubre esta misma pasada.
                requests.tryReceive()
                try {
                    syncIfWanted()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Un fallo suelto no para las siguientes: se reintenta en el próximo cambio o al volver a la app.
                }
            }
        }
    }

    suspend fun sync(calendarIds: Set<Long>, zone: ZoneId = ZoneId.systemDefault()): SyncResult = mutex.withLock {
        if (!source.hasPermission()) return@withLock SyncResult.NoPermission
        CalendarBackgroundSync.schedule(context)
        try {
            runSync(calendarIds, zone)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SyncResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    private suspend fun runSync(calendarIds: Set<Long>, zone: ZoneId): SyncResult.Done {
        val now = System.currentTimeMillis()
        val today = LocalDate.now(zone)
        val from = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = today.plusDays(WINDOW_DAYS).atStartOfDay(zone).toInstant().toEpochMilli()

        // Se lee un día de más por cada lado: los eventos de «todo el día» van a medianoche UTC y, según la zona,
        // caen en el día contiguo. Después se filtra por la hora ya convertida a la zona del usuario.
        // Las copias de eventos de WakeAgenda que están en esos calendarios no se importan: ya existen en la agenda.
        val ownCopies = twoWay.linkedDeviceEventIds()
        // Los eventos que se repiten entran como UNA serie con su repetición (no como las ocurrencias del próximo año).
        // Si su regla no se puede representar, se quedan como ocurrencias sueltas, como antes.
        val seriesEvents = source.series(calendarIds)
            .filter { it.eventId !in ownCopies }
            .mapNotNull { raw -> CalendarImport.seriesToEvent(raw, zone)?.let { raw.eventId to it } }
            .filter { (_, e) -> com.wakeagenda.app.domain.model.Recurrence.nextOccurrence(e, from, zone) != null }
        val seriesDeviceIds = seriesEvents.map { it.first }.toSet()
        val raw = source.instances(calendarIds, from - DAY_MILLIS, to + DAY_MILLIS)
            .filter { it.eventId !in ownCopies && it.eventId !in seriesDeviceIds }
        val dismissed = prefs.dismissedImports
        val incoming = (raw.map { CalendarImport.toEvent(it, zone) }.filter { it.startMillis in from until to } +
            seriesEvents.map { it.second }).filter { it.externalId !in dismissed }

        val existing = events.getImported()
        val existingByKey = existing.associateBy { it.externalId }
        val merged = CalendarImport.merge(existing, incoming)
        val withReminder = CalendarImport.reminderBudget(merged, now, zone = zone).mapNotNull { it.externalId }.toSet()

        var failed = 0
        for (event in merged) {
            try {
                // Solo se escribe lo que cambió: cada escritura hace recomponer la agenda.
                val changed = existingByKey[event.externalId] != event
                val id = if (changed) events.upsert(event) else event.id
                updateReminder(event, id, event.externalId in withReminder)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed++
            }
        }

        // Una lectura vacía es más probable que sea un estado pasajero (cuenta resincronizando) que el usuario
        // vaciando su calendario: en ese caso no se borra nada y se reintenta en la próxima sincronización.
        var removed = 0
        if (incoming.isNotEmpty()) {
            for (id in CalendarImport.staleIds(existing, incoming, from, to, seriesDeviceIds)) {
                try {
                    reminders.cancel(id)
                    events.delete(id)
                    removed++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed++
                }
            }
        }

        // Después de importar: los eventos creados en WakeAgenda se cuadran con sus copias del móvil (en los dos sentidos).
        try {
            twoWay.reconcile(zone)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed++
        }

        prefs.markCalendarSynced(System.currentTimeMillis())
        val created = merged.count { existingByKey[it.externalId] == null }
        return SyncResult.Done(total = merged.size, created = created, removed = removed, failed = failed)
    }

    /** Programar o quitar el aviso nunca debe romper la sincronización: el evento ya está guardado. */
    private fun updateReminder(event: Event, id: Long, wanted: Boolean) {
        try {
            if (wanted) reminders.schedule(event.copy(id = id)) else reminders.cancel(id)
        } catch (e: RuntimeException) {
            // Límite de alarmas del sistema o permiso de alarma exacta: el aviso se reintenta en la próxima sincronización.
        }
    }

    // ── Sincronización automática ────────────────────────────────────────────────────────────────────────────────

    /** Llamar al pasar la app a primer plano: se sincroniza siempre (lo que cambió fuera se ve nada más volver). */
    fun onAppStarted() {
        if (!source.hasPermission()) return
        requests.trySend(0L)
        if (observer == null) {
            val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    // Google avisa de muchos cambios seguidos: se espera a que se calme antes de sincronizar.
                    requests.trySend(DEBOUNCE_MILLIS)
                }
            }
            try {
                context.contentResolver.registerContentObserver(CalendarContract.Events.CONTENT_URI, true, obs)
                observer = obs
            } catch (e: SecurityException) {
                // Sin permiso no se vigila el calendario; se sincronizará al abrir la app.
            }
        }
    }

    /** Llamar al salir de primer plano. Lo que ya estaba pedido se termina; desde aquí vigila [CalendarBackgroundSync]. */
    fun onAppStopped() {
        observer?.let { runCatching { context.contentResolver.unregisterContentObserver(it) } }
        observer = null
    }

    /**
     * Sincroniza lo que el usuario pidió: importar los calendarios elegidos (si dejó activada la sincronización
     * automática) y cuadrar los eventos que guardó también en el calendario del móvil. Sin ninguna de las dos cosas no hace nada.
     * Es lo que ejecuta también la tarea en segundo plano, con la app cerrada.
     */
    suspend fun syncIfWanted(): SyncResult? {
        if (!source.hasPermission()) return null
        val importIds = if (prefs.calendarAutoSync) prefs.calendarSyncIds else emptySet()
        if (importIds.isEmpty() && events.getLinked().isEmpty()) return null
        return sync(importIds)
    }

    private companion object {
        const val WINDOW_DAYS = 365L
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
        const val DEBOUNCE_MILLIS = 2_000L
    }
}
