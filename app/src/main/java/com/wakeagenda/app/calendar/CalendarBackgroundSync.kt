package com.wakeagenda.app.calendar

import android.content.Context
import android.provider.CalendarContract
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

@EntryPoint
@InstallIn(SingletonComponent::class)
interface CalendarWorkerEntryPoint {
    fun syncer(): CalendarSyncer
}

private suspend fun runBackgroundSync(context: Context) {
    val syncer = EntryPointAccessors.fromApplication(context, CalendarWorkerEntryPoint::class.java).syncer()
    try {
        syncer.syncIfWanted()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Un fallo suelto no debe parar las siguientes ejecuciones: se vuelve a intentar en la próxima.
    }
}

/** Sincronización periódica con la app cerrada (red de seguridad: Android permite como mínimo cada 15 minutos). */
class CalendarSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runBackgroundSync(applicationContext)
        return Result.success()
    }
}

/**
 * Se despierta cuando cambia el calendario del móvil (también con la app cerrada) y sincroniza. Hay dos «vigilantes»
 * que se relevan: nada más empezar, este arma el otro, así un cambio que llegue MIENTRAS se sincroniza también
 * despierta una sincronización (antes se perdía hasta la tarea periódica). Al terminar se vuelve a armar a sí mismo.
 */
class CalendarChangeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val slot = inputData.getInt(CalendarBackgroundSync.KEY_SLOT, 0)
        runCatching { CalendarBackgroundSync.armChangeTrigger(applicationContext, 1 - slot, ExistingWorkPolicy.KEEP) }
        try {
            runBackgroundSync(applicationContext)
        } finally {
            runCatching { CalendarBackgroundSync.armChangeTrigger(applicationContext, slot) }
        }
        return Result.success()
    }
}

/**
 * Mantiene la agenda y los calendarios del móvil al día aunque la app esté cerrada:
 * una tarea periódica y otra que salta cuando el calendario del móvil cambia. Ambas solo hacen algo si el
 * usuario pidió sincronizar (calendarios importados con «Mantener sincronizado» o eventos copiados al móvil).
 */
object CalendarBackgroundSync {
    private const val PERIODIC_NAME = "wakeagenda-calendar-periodic"
    private const val CHANGE_NAME = "wakeagenda-calendar-change"
    internal const val KEY_SLOT = "slot"
    private val scheduled = AtomicBoolean(false)

    /** Idempotente: se puede llamar cuantas veces haga falta; solo encola la primera vez por proceso. */
    fun schedule(context: Context) {
        if (!scheduled.compareAndSet(false, true)) return
        try {
            val manager = WorkManager.getInstance(context)
            manager.enqueueUniquePeriodicWork(
                PERIODIC_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CalendarSyncWorker>(15, TimeUnit.MINUTES).build(),
            )
            armChangeTrigger(context, 0, ExistingWorkPolicy.KEEP)
        } catch (e: RuntimeException) {
            scheduled.set(false) // WorkManager no disponible ahora: se reintenta en la próxima llamada
        }
    }

    /** El primer vigilante se llama como antes, para que las instalaciones que ya lo tenían armado sigan con él. */
    private fun changeName(slot: Int) = if (slot == 0) CHANGE_NAME else "$CHANGE_NAME-$slot"

    internal fun armChangeTrigger(context: Context, slot: Int, policy: ExistingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE) {
        val constraints = Constraints.Builder()
            .addContentUriTrigger(CalendarContract.Events.CONTENT_URI, true)
            // Google avisa de muchos cambios seguidos: se espera a que se calmen, pero poco (antes 15 s / 2 min).
            .setTriggerContentUpdateDelay(5, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(1, TimeUnit.MINUTES)
            .build()
        val request = OneTimeWorkRequestBuilder<CalendarChangeWorker>()
            .setConstraints(constraints)
            .setInputData(Data.Builder().putInt(KEY_SLOT, slot).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(changeName(slot), policy, request)
    }
}
