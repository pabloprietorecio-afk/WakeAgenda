package com.wakeagenda.app.assistant

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.weather.HourSample
import com.wakeagenda.app.weather.WeatherService
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Un aviso inteligente guardado: qué se comprueba, hasta cuándo, la próxima comprobación y lo que pasa si se cumple. */
data class StoredSmartAlert(
    val id: Long,
    val check: SmartCheck,
    val topic: String,
    val condition: String,
    val fromMillis: Long,
    val untilMillis: Long,
    val message: String,
    val event: AssistantAction.CreateEvent?,
    val shareWith: String,
    val nextAt: Long,
    val checks: Int = 0,
    val failures: Int = 0,
    val lastSummary: String = "",
)

/** Reglas puras (comprobables sin móvil) de los avisos inteligentes. */
object SmartAlertLogic {
    /** Como mucho 8 comprobaciones por aviso: cada una con búsqueda web cuesta alrededor de un céntimo. */
    const val MAX_CHECKS = 8
    const val RETRY_MS = 30L * 60 * 1000
    private const val MIN_STEP_MS = 30L * 60 * 1000
    private const val MAX_STEP_MS = 6L * 60 * 60 * 1000
    const val MAX_FAILURES = 4

    /** Separación entre comprobaciones: el intervalo repartido en [MAX_CHECKS], entre 30 min y 6 h. 0 = una sola. */
    fun step(fromMillis: Long, untilMillis: Long): Long {
        if (untilMillis <= fromMillis) return 0L
        return ((untilMillis - fromMillis) / (MAX_CHECKS - 1)).coerceIn(MIN_STEP_MS, MAX_STEP_MS)
    }

    /** Próxima comprobación tras una que no se cumplió (ya contada en [alert].checks); null si se acabó. */
    fun nextAfter(alert: StoredSmartAlert, now: Long): Long? {
        if (alert.checks >= MAX_CHECKS) return null
        val step = step(alert.fromMillis, alert.untilMillis)
        if (step == 0L) return null
        val next = maxOf(alert.nextAt + step, now + 15L * 60 * 1000)
        return if (next <= alert.untilMillis + 60_000) next else null
    }

    /** ¿Lloverá ese día desde la hora [from] hasta medianoche? Códigos WMO de lluvia, chubascos o tormenta, o ≥ 50 %. */
    fun isRainy(hours: List<HourSample>, from: LocalDateTime): Boolean {
        val start = from.withMinute(0).withSecond(0).withNano(0)
        return hours.filter { it.time.toLocalDate() == from.toLocalDate() && !it.time.isBefore(start) }
            .any { it.code in 51..67 || it.code in 80..82 || it.code in 95..99 || it.rainPct >= 50 || it.rainMm >= 0.5 }
    }

    fun toStored(a: AssistantAction.SmartAlert, id: Long, zone: ZoneId): StoredSmartAlert {
        val from = a.from.atZone(zone).toInstant().toEpochMilli()
        return StoredSmartAlert(
            id = id,
            check = a.check,
            topic = a.topic,
            condition = a.condition,
            fromMillis = from,
            untilMillis = a.until.atZone(zone).toInstant().toEpochMilli(),
            message = a.message,
            event = a.event,
            shareWith = a.shareWith,
            nextAt = from,
        )
    }
}

/** Los avisos inteligentes activos, como JSON en las preferencias (pocos: como mucho 10). */
@Singleton
class SmartAlertStore @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("wakeagenda_smart_alerts", Context.MODE_PRIVATE)

    @Synchronized
    fun all(): List<StoredSmartAlert> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let(::read) }
        } catch (e: org.json.JSONException) {
            emptyList()
        }
    }

    @Synchronized
    fun add(alert: StoredSmartAlert, max: Int): Boolean {
        val current = all()
        if (current.size >= max) return false
        save(current + alert)
        return true
    }

    @Synchronized
    fun update(alert: StoredSmartAlert) = save(all().map { if (it.id == alert.id) alert else it })

    @Synchronized
    fun remove(id: Long) = save(all().filter { it.id != id })

    private fun read(o: JSONObject): StoredSmartAlert? {
        val message = o.optString("message")
        if (message.isBlank()) return null
        val e = o.optJSONObject("event")
        val event = e?.let {
            AssistantAction.CreateEvent(
                title = it.optString("title"),
                date = LocalDate.parse(it.optString("date")),
                time = it.optString("time").takeIf { t -> t.isNotBlank() }?.let(LocalTime::parse),
                durationMinutes = it.optInt("duration", 60),
                location = it.optString("location"),
                remindBeforeMinutes = listOf(it.optInt("remind", 15)),
                category = AssistantCategory.entries.firstOrNull { c -> c.name == it.optString("category") } ?: AssistantCategory.PERSONAL,
            )
        }
        return StoredSmartAlert(
            id = o.optLong("id"),
            check = if (o.optString("check") == SmartCheck.RAIN.name) SmartCheck.RAIN else SmartCheck.WEB,
            topic = o.optString("topic"),
            condition = o.optString("condition"),
            fromMillis = o.optLong("from"),
            untilMillis = o.optLong("until"),
            message = message,
            event = event,
            shareWith = o.optString("share"),
            nextAt = o.optLong("next"),
            checks = o.optInt("checks"),
            failures = o.optInt("failures"),
            lastSummary = o.optString("summary"),
        )
    }

    private fun save(list: List<StoredSmartAlert>) {
        val array = JSONArray()
        for (a in list) {
            val o = JSONObject()
                .put("id", a.id).put("check", a.check.name).put("topic", a.topic).put("condition", a.condition)
                .put("from", a.fromMillis).put("until", a.untilMillis).put("message", a.message).put("share", a.shareWith)
                .put("next", a.nextAt).put("checks", a.checks).put("failures", a.failures).put("summary", a.lastSummary)
            a.event?.let { e ->
                o.put(
                    "event",
                    JSONObject().put("title", e.title).put("date", e.date.toString()).put("time", e.time?.toString() ?: "")
                        .put("duration", e.durationMinutes).put("location", e.location)
                        .put("remind", e.remindBeforeMinutes.firstOrNull() ?: 15).put("category", e.category.name),
                )
            }
            array.put(o)
        }
        prefs.edit().putString(KEY, array.toString()).apply()
        PendingRequests.touch()
    }

    private companion object {
        const val KEY = "list"
    }
}

/** Una alarma exacta para la próxima comprobación pendiente (la más cercana de todas). */
object SmartAlertScheduler {
    private const val REQUEST = 640_001

    fun arm(context: Context, store: SmartAlertStore) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            context, REQUEST, Intent(context, SmartAlertReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val next = store.all().minOfOrNull { it.nextAt }
        if (next == null) {
            manager.cancel(pending)
            return
        }
        val at = maxOf(next, System.currentTimeMillis() + 5_000)
        try {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        } catch (e: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        }
    }

    /** Lanza ya la comprobación (con red) de lo que toque. */
    fun runNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<SmartAlertWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE, ExistingWorkPolicy.KEEP, request)
    }

    private const val UNIQUE = "smart_alert_check"
}

/** Llega la hora de una comprobación: se encarga al trabajo en segundo plano (necesita red). */
class SmartAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching { SmartAlertScheduler.runNow(context) }
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SmartAlertEntryPoint {
    fun repository(): AssistantRepository
    fun alerts(): SmartAlertStore
    fun executor(): AssistantExecutor
    fun weather(): WeatherService
    fun prefs(): UserPrefs
}

/**
 * Hace las comprobaciones que tocan. Si se cumple, avisa (y crea el evento si lo había) y el aviso se acaba. Si no, se
 * vuelve a mirar más tarde hasta la hora límite; al final avisa de que no se cumplió, con el último dato encontrado.
 */
class SmartAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(applicationContext, SmartAlertEntryPoint::class.java)
        val store = entry.alerts()
        val now = System.currentTimeMillis()
        for (alert in store.all().filter { it.nextAt <= now + 60_000 }) {
            runCatching { process(entry, store, alert, now) }
                .onFailure { store.update(alert.copy(nextAt = now + SmartAlertLogic.RETRY_MS, failures = alert.failures + 1)) }
        }
        SmartAlertScheduler.arm(applicationContext, store)
        return Result.success()
    }

    private suspend fun process(entry: SmartAlertEntryPoint, store: SmartAlertStore, alert: StoredSmartAlert, now: Long) {
        if (alert.check == SmartCheck.RAIN) return processRain(entry, store, alert, now)
        when (val outcome = entry.repository().check(alert.topic, alert.condition)) {
            is AssistantOutcome.Success -> {
                val r = outcome.value
                if (r.met) {
                    store.remove(alert.id)
                    entry.executor().completeSmartAlert(alert, met = true, summary = r.summary)
                    return
                }
                val counted = alert.copy(checks = alert.checks + 1, failures = 0, lastSummary = r.summary.ifBlank { alert.lastSummary })
                val next = if (r.settled) null else SmartAlertLogic.nextAfter(counted, now)
                if (next == null) {
                    store.remove(alert.id)
                    entry.executor().completeSmartAlert(counted, met = false, summary = counted.lastSummary)
                } else {
                    store.update(counted.copy(nextAt = next))
                }
            }
            is AssistantOutcome.Failure -> {
                val failed = alert.copy(failures = alert.failures + 1)
                val tooLate = now > alert.untilMillis + 2 * 60 * 60 * 1000
                if (outcome.kind == FailureKind.NOT_CONFIGURED || failed.failures >= SmartAlertLogic.MAX_FAILURES || tooLate) {
                    store.remove(alert.id)
                    entry.executor().completeSmartAlert(failed, met = false, summary = "", failed = true)
                } else {
                    store.update(failed.copy(nextAt = now + SmartAlertLogic.RETRY_MS))
                }
            }
        }
    }

    /** «Si llueve, recuérdame…»: la previsión del lugar del usuario, sin IA. Si no se puede saber, avisa por si acaso. */
    private suspend fun processRain(entry: SmartAlertEntryPoint, store: SmartAlertStore, alert: StoredSmartAlert, now: Long) {
        val zone = ZoneId.systemDefault()
        val home = entry.prefs().homePlace.value
        val data = home?.let { entry.weather().load(it.latitude, it.longitude, zone) }
        if (data == null && alert.failures + 1 < 2 && home != null) {
            store.update(alert.copy(failures = alert.failures + 1, nextAt = now + 10L * 60 * 1000))
            return
        }
        store.remove(alert.id)
        if (data == null) {
            entry.executor().completeSmartAlert(
                alert, met = true,
                summary = tr(
                    "No he podido consultar el tiempo; te lo recuerdo por si acaso.",
                    "I couldn’t check the weather, so here’s your reminder just in case.",
                    "Je n’ai pas pu consulter la météo ; je te le rappelle au cas où.",
                    "Ich konnte das Wetter nicht abrufen – zur Sicherheit trotzdem die Erinnerung.",
                    "Non sono riuscito a controllare il meteo; te lo ricordo per sicurezza.",
                    "天気を確認できなかったので、念のためお知らせします。",
                ),
            )
            return
        }
        val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(alert.fromMillis), zone)
        val place = home?.name.orEmpty()
        if (SmartAlertLogic.isRainy(data.hours, at)) {
            entry.executor().completeSmartAlert(
                alert, met = true,
                summary = tr(
                    "Hoy se espera lluvia en $place.",
                    "Rain is expected today in $place.",
                    "De la pluie est prévue aujourd’hui à $place.",
                    "Heute wird in $place Regen erwartet.",
                    "Oggi è prevista pioggia a $place.",
                    "今日は${place}で雨の予報です。",
                ),
            )
        }
        // Si no va a llover no se avisa: era la condición.
    }
}
