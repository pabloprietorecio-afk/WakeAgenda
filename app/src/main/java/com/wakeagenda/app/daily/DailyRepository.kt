package com.wakeagenda.app.daily

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wakeagenda.app.BuildConfig
import com.wakeagenda.app.alarm.BankInstaller
import com.wakeagenda.app.i18n.LanguageManager
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Copia guardada del último lote de cada idioma (funciona sin conexión). Lectura síncrona y barata. */
object DailyStore {
    private fun file(context: Context, language: String) = File(context.filesDir, "daily_$language.json")

    fun read(context: Context, language: String): DailyBatch? =
        runCatching { file(context, language).takeIf { it.exists() }?.readText()?.let(DailyParser::parse) }.getOrNull()

    fun write(context: Context, language: String, json: String) {
        runCatching {
            val target = file(context, language)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeText(json)
            tmp.renameTo(target)
        }
    }

    /** Preguntas de actualidad del lote guardado, para sumarlas al banco de la alarma. */
    fun questionLines(context: Context, language: String): List<String> = read(context, language)?.questionLines.orEmpty()
}

/**
 * Descarga el lote diario del servidor (GET {AI_ENDPOINT}/diario?lang=xx). Sin servidor configurado no hace nada y la
 * app sigue con sus portadas RSS y su banco de preguntas de siempre.
 */
@Singleton
class DailyRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val isAvailable: Boolean get() = BuildConfig.AI_ENDPOINT.isNotBlank()

    private fun language(): String = LanguageManager.currentOrDefault().tag

    /** Lote del idioma actual si es de hoy o de ayer (más viejo ya no se enseña como «noticias del día»). */
    fun current(today: LocalDate = LocalDate.now()): DailyBatch? =
        DailyStore.read(context, language())?.takeIf { !it.date.isBefore(today.minusDays(1)) && !it.date.isAfter(today.plusDays(1)) }

    /** Descarga el lote si el guardado no es de hoy. Devuelve true si hay uno nuevo. */
    suspend fun refresh(today: LocalDate = LocalDate.now()): Boolean = withContext(Dispatchers.IO) {
        if (!isAvailable) return@withContext false
        val language = language()
        val saved = DailyStore.read(context, language)
        if (saved != null && !saved.date.isBefore(today)) return@withContext false
        val text = download("${BuildConfig.AI_ENDPOINT.trim().trimEnd('/')}/diario?lang=$language") ?: return@withContext false
        val batch = DailyParser.parse(text) ?: return@withContext false
        if (saved != null && !batch.date.isAfter(saved.date)) return@withContext false
        DailyStore.write(context, language, text)
        // Las preguntas nuevas entran ya en el banco de la alarma.
        runCatching { BankInstaller.load(context) }
        true
    }

    private fun download(url: String): String? {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (c.responseCode !in 200..299) null else c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            c.disconnect()
        }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DailyEntryPoint {
    fun daily(): DailyRepository
}

/** Cada pocas horas (con red) mira si ya hay lote nuevo; así suele estar descargado antes de que suene la alarma. */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val daily = EntryPointAccessors.fromApplication(applicationContext, DailyEntryPoint::class.java).daily()
        runCatching { daily.refresh() }
        return Result.success()
    }
}

object DailyScheduler {
    private const val UNIQUE = "daily_batch_refresh"

    fun ensure(context: Context) {
        if (BuildConfig.AI_ENDPOINT.isBlank()) return
        runCatching {
            val request = PeriodicWorkRequestBuilder<DailyWorker>(4, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(UNIQUE, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
