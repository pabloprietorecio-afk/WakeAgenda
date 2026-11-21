package com.wakeagenda.app.assistant

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/** Programa la comprobación diaria de las fechas vigiladas (cada una se consulta como mucho una vez por semana). */
object WatchScheduler {
    private const val UNIQUE = "assistant_watch_check"

    fun ensure(context: Context) {
        runCatching {
            val request = PeriodicWorkRequestBuilder<WatchCheckWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(UNIQUE, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }

    fun cancel(context: Context) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork(UNIQUE) }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AssistantEntryPoint {
    fun repository(): AssistantRepository
    fun watches(): WatchStore
    fun executor(): AssistantExecutor
}

/**
 * Cada día mira las vigilancias que llevan una semana sin comprobarse. Si Claude encuentra una fecha oficial y
 * confirmada, crea el evento con su aviso y notifica; si no, la deja para la semana siguiente. A los 14 meses sin fecha
 * se olvida.
 */
class WatchCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(applicationContext, AssistantEntryPoint::class.java)
        val store = entry.watches()
        val now = System.currentTimeMillis()
        for (watch in store.all()) {
            if (now - watch.createdAt > MAX_AGE_MS) {
                store.remove(watch.id)
                continue
            }
            if (now - watch.lastCheckedAt < MIN_GAP_MS) continue
            val outcome = entry.repository().checkWatch(watch.topic)
            if (outcome is AssistantOutcome.Success) {
                val result = outcome.value
                val date = result.date
                if (result.found && date != null) {
                    runCatching { entry.executor().completeWatch(watch, date, result.note) }
                        .onSuccess { store.remove(watch.id) }
                } else {
                    store.update(watch.copy(lastCheckedAt = now, lastNote = result.note))
                }
            } else if (outcome is AssistantOutcome.Failure && outcome.kind == FailureKind.NOT_CONFIGURED) {
                break
            }
        }
        if (store.all().isEmpty()) WatchScheduler.cancel(applicationContext)
        return Result.success()
    }

    private companion object {
        const val MIN_GAP_MS = 6L * 24 * 60 * 60 * 1000
        const val MAX_AGE_MS = 425L * 24 * 60 * 60 * 1000
    }
}
