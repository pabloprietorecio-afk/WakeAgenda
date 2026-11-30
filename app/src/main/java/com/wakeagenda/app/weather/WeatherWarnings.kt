package com.wakeagenda.app.weather

import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wakeagenda.app.R
import com.wakeagenda.app.agenda.openEventIntent
import com.wakeagenda.app.alarm.AlarmConstants
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventTime
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.i18n.tr
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

/** Tiempo que merece un aviso antes de un evento de la agenda. */
enum class SevereWeather { STORM, HEAVY_RAIN, SNOW, FREEZING }

/**
 * Cruza la previsión de cada evento con ubicación de las próximas horas con su hora: si se esperan tormentas, lluvia
 * fuerte, nieve o lluvia helada, avisa una vez («Tienes pádel a las 18:00 y se esperan tormentas»). No usa IA ni envía
 * nada: la previsión es la que ya guarda la agenda (EventWeatherRefresher) y el cruce se hace en el móvil.
 */
object WeatherWarnings {
    /** Horas hacia delante que se vigilan. */
    const val WINDOW_HOURS = 30L

    /** Clasifica un código WMO (el que usa toda la app); null si no merece aviso. */
    fun classify(code: Int?): SevereWeather? = when (code) {
        95, 96, 99 -> SevereWeather.STORM
        65, 82 -> SevereWeather.HEAVY_RAIN
        73, 75, 86 -> SevereWeather.SNOW
        56, 57, 66, 67 -> SevereWeather.FREEZING
        else -> null
    }

    /** Eventos que necesitan aviso, con su motivo. [alreadyWarned] son claves de avisos ya enviados. */
    fun pending(events: List<Event>, nowMillis: Long, alreadyWarned: Set<String>): List<Pair<Event, SevereWeather>> =
        events.mapNotNull { event ->
            if (event.location.isBlank()) return@mapNotNull null
            if (event.startMillis < nowMillis || event.startMillis > nowMillis + WINDOW_HOURS * 3_600_000) return@mapNotNull null
            val severe = classify(event.weatherCode) ?: return@mapNotNull null
            if (key(event, severe) in alreadyWarned) null else event to severe
        }

    fun key(event: Event, severe: SevereWeather) = "${event.id}@${event.startMillis}:${severe.name}"

    fun message(severe: SevereWeather): String = when (severe) {
        SevereWeather.STORM -> tr(
            "Se esperan tormentas. Quizá te convenga un plan B a cubierto.",
            "Thunderstorms are expected. You may want an indoor plan B.",
            "Des orages sont prévus. Prévois peut-être un plan B à l’abri.",
            "Es werden Gewitter erwartet. Vielleicht lieber einen Plan B drinnen.",
            "Sono previsti temporali. Forse conviene un piano B al coperto.",
            "雷雨の予報です。屋内のプランBを考えておきましょう。",
        )
        SevereWeather.HEAVY_RAIN -> tr(
            "Se espera lluvia fuerte. Sal con tiempo y lleva paraguas.",
            "Heavy rain is expected. Leave early and take an umbrella.",
            "De fortes pluies sont prévues. Pars en avance et prends un parapluie.",
            "Starker Regen wird erwartet. Fahr früher los und nimm einen Schirm mit.",
            "È prevista pioggia forte. Parti prima e porta l’ombrello.",
            "強い雨の予報です。早めに出発し、傘を持って行きましょう。",
        )
        SevereWeather.SNOW -> tr(
            "Se espera nieve. Revisa cómo llegar y sal con margen.",
            "Snow is expected. Check how to get there and leave with time to spare.",
            "De la neige est prévue. Vérifie le trajet et pars avec de la marge.",
            "Es wird Schnee erwartet. Prüfe den Weg und plane Zeit ein.",
            "È prevista neve. Controlla il percorso e parti con margine.",
            "雪の予報です。行き方を確認し、余裕をもって出発しましょう。",
        )
        SevereWeather.FREEZING -> tr(
            "Se espera lluvia helada: cuidado con el hielo en el camino.",
            "Freezing rain is expected: watch out for ice on the way.",
            "Pluie verglaçante prévue : attention au verglas en route.",
            "Gefrierender Regen erwartet: Vorsicht vor Glätte unterwegs.",
            "Prevista pioggia gelata: attenzione al ghiaccio lungo la strada.",
            "着氷性の雨の予報です。道中の凍結に注意してください。",
        )
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WeatherWarningsEntryPoint {
    fun events(): EventRepository
    fun refresher(): EventWeatherRefresher
}

/** Cada 3 horas (con red) renueva la previsión de los eventos próximos y avisa si viene mal tiempo. */
class WeatherWarningWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(applicationContext, WeatherWarningsEntryPoint::class.java)
        val now = System.currentTimeMillis()
        val window = runCatching { entry.events().getUpcoming(now) }.getOrDefault(emptyList())
            .filter { it.location.isNotBlank() && it.startMillis <= now + WeatherWarnings.WINDOW_HOURS * 3_600_000 }
        if (window.isEmpty()) return Result.success()
        runCatching { entry.refresher().refresh(window, now) }
        val fresh = window.mapNotNull { runCatching { entry.events().getEvent(it.id) }.getOrNull() }
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Se olvidan las claves de eventos ya pasados para que la lista no crezca sin fin.
        val warned = prefs.getStringSet(KEY_WARNED, emptySet()).orEmpty()
            .filter { k -> k.substringAfter('@').substringBefore(':').toLongOrNull()?.let { it > now - 86_400_000 } ?: false }
            .toMutableSet()
        for ((event, severe) in WeatherWarnings.pending(fresh, now, warned)) {
            if (notify(event, severe)) warned += WeatherWarnings.key(event, severe)
        }
        prefs.edit().putStringSet(KEY_WARNED, warned).apply()
        return Result.success()
    }

    private fun notify(event: Event, severe: SevereWeather): Boolean {
        val manager = NotificationManagerCompat.from(applicationContext)
        if (!manager.areNotificationsEnabled()) return false
        val time = EventTime.start(event)
        val title = tr(
            "Mal tiempo para «${event.title}»",
            "Bad weather for “${event.title}”",
            "Mauvais temps pour « ${event.title} »",
            "Schlechtes Wetter für „${event.title}“",
            "Maltempo per «${event.title}»",
            "「${event.title}」は悪天候の予報",
        )
        val text = tr("A las $time", "At $time", "À $time", "Um $time", "Alle $time", "${time} に") +
            " · ${event.location}\n${WeatherWarnings.message(severe)}"
        val open = PendingIntent.getActivity(
            applicationContext, REQUEST_BASE + event.id.toInt(), openEventIntent(applicationContext, event.id, event.startMillis),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(applicationContext, AlarmConstants.CHANNEL_EVENTS)
            .setSmallIcon(R.drawable.ic_stat_wakeagenda)
            .setContentTitle(title)
            .setContentText(WeatherWarnings.message(severe))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        return try {
            manager.notify(NOTIFICATION_BASE + event.id.toInt(), notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private companion object {
        const val PREFS = "wakeagenda_weather_warnings"
        const val KEY_WARNED = "warned"
        const val REQUEST_BASE = 610_000
        const val NOTIFICATION_BASE = 620_000
    }
}

object WeatherWarningScheduler {
    private const val UNIQUE = "weather_warnings"

    fun ensure(context: Context) {
        runCatching {
            val request = PeriodicWorkRequestBuilder<WeatherWarningWorker>(3, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(UNIQUE, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
