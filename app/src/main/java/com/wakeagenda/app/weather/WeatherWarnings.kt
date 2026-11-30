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
import com.wakeagenda.app.alarm.AlarmConstants
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventTime
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.i18n.tr
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlin.math.cos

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

    /** Horas hacia delante que se vigilan en la zona del usuario. */
    const val AREA_HOURS = 12L

    /** Distancia a la que se miran los puntos cercanos (Pozuelo → Madrid está a unos 12 km). */
    const val AREA_RADIUS_KM = 20.0

    /** Puntos que se consultan: donde vive el usuario y cuatro a [AREA_RADIUS_KM] hacia cada punto cardinal. */
    enum class AreaSpot { HOME, NORTH, EAST, SOUTH, WEST }

    data class AreaAlert(val severe: SevereWeather, val atHome: Boolean, val time: LocalDateTime)

    /** Coordenadas de los cinco puntos de la zona alrededor de ([lat], [lon]). */
    fun areaPoints(lat: Double, lon: Double): Map<AreaSpot, Pair<Double, Double>> {
        val dLat = AREA_RADIUS_KM / 111.0
        val dLon = AREA_RADIUS_KM / (111.0 * cos(Math.toRadians(lat)).coerceAtLeast(0.2))
        return mapOf(
            AreaSpot.HOME to (lat to lon),
            AreaSpot.NORTH to (lat + dLat to lon),
            AreaSpot.SOUTH to (lat - dLat to lon),
            AreaSpot.EAST to (lat to lon + dLon),
            AreaSpot.WEST to (lat to lon - dLon),
        )
    }

    /** Gravedad para elegir qué avisar si hay varios fenómenos (mayor = peor). */
    private fun rank(severe: SevereWeather) = when (severe) {
        SevereWeather.STORM -> 4
        SevereWeather.FREEZING -> 3
        SevereWeather.SNOW -> 2
        SevereWeather.HEAVY_RAIN -> 1
    }

    /**
     * Aviso de la zona: mira las próximas [AREA_HOURS] horas de cada punto. Si en el punto del usuario hay mal tiempo
     * avisa de él; si no, avisa del que se espera en los puntos cercanos. Siempre el más grave y, entre iguales, el que
     * llega antes. null si no se espera nada.
     */
    fun areaAlert(forecasts: Map<AreaSpot, List<HourSample>>, now: LocalDateTime): AreaAlert? {
        val from = now.withMinute(0).withSecond(0).withNano(0)
        val until = now.plusHours(AREA_HOURS)
        fun worst(spots: Collection<AreaSpot>): Pair<SevereWeather, LocalDateTime>? =
            spots.flatMap { forecasts[it].orEmpty() }
                .filter { !it.time.isBefore(from) && !it.time.isAfter(until) }
                .mapNotNull { sample -> classify(sample.code)?.let { it to sample.time } }
                .sortedWith(compareByDescending<Pair<SevereWeather, LocalDateTime>> { rank(it.first) }.thenBy { it.second })
                .firstOrNull()
        worst(listOf(AreaSpot.HOME))?.let { return AreaAlert(it.first, true, it.second) }
        worst(AreaSpot.values().filter { it != AreaSpot.HOME })?.let { return AreaAlert(it.first, false, it.second) }
        return null
    }

    /** Clave del aviso de zona de un día, para no repetir el mismo fenómeno. */
    fun areaKey(epochDay: Long, severe: SevereWeather) = "$epochDay:${severe.name}"

    fun areaTitle(atHome: Boolean): String = if (atHome) tr(
        "Mal tiempo en tu zona", "Bad weather in your area", "Mauvais temps près de chez toi",
        "Schlechtes Wetter in deiner Gegend", "Maltempo nella tua zona", "お住まいの地域は悪天候の予報",
    ) else tr(
        "Mal tiempo cerca de ti", "Bad weather near you", "Mauvais temps près de toi",
        "Schlechtes Wetter in deiner Nähe", "Maltempo vicino a te", "近くで悪天候の予報",
    )

    fun areaText(severe: SevereWeather, atHome: Boolean, place: String, time: LocalDateTime): String {
        val hour = String.format(java.util.Locale.US, "%02d:%02d", time.hour, time.minute)
        val where = if (atHome) place else tr(
            "cerca de $place", "near $place", "près de $place", "in der Nähe von $place", "vicino a $place", "$place 周辺",
        )
        val what = when (severe) {
            SevereWeather.STORM -> tr("Tormentas", "Thunderstorms", "Orages", "Gewitter", "Temporali", "雷雨")
            SevereWeather.HEAVY_RAIN -> tr("Lluvia fuerte", "Heavy rain", "Fortes pluies", "Starker Regen", "Pioggia forte", "強い雨")
            SevereWeather.SNOW -> tr("Nieve", "Snow", "Neige", "Schnee", "Neve", "雪")
            SevereWeather.FREEZING -> tr("Lluvia helada", "Freezing rain", "Pluie verglaçante", "Gefrierender Regen", "Pioggia gelata", "着氷性の雨")
        }
        return tr(
            "$what previstas ${where} hacia las $hour.",
            "$what expected $where around $hour.",
            "$what prévu(es) $where vers $hour.",
            "$what erwartet $where gegen $hour.",
            "$what previsti $where verso le $hour.",
            "$where で $hour ごろに$what の予報。",
        )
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
    fun weather(): WeatherService
    fun prefs(): UserPrefs
    fun locator(): HomeLocator
}

/** Cada 3 horas (con red) renueva la previsión de los eventos próximos y avisa si viene mal tiempo. */
class WeatherWarningWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(applicationContext, WeatherWarningsEntryPoint::class.java)
        val now = System.currentTimeMillis()
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        runCatching { warnEvents(entry, prefs, now) }
        runCatching { warnArea(entry, prefs, now) }
        return Result.success()
    }

    /** Eventos con ubicación de las próximas horas cuyo tiempo previsto es malo. */
    private suspend fun warnEvents(entry: WeatherWarningsEntryPoint, prefs: android.content.SharedPreferences, now: Long) {
        val window = runCatching { entry.events().getUpcoming(now) }.getOrDefault(emptyList())
            .filter { it.location.isNotBlank() && it.startMillis <= now + WeatherWarnings.WINDOW_HOURS * 3_600_000 }
        if (window.isEmpty()) return
        runCatching { entry.refresher().refresh(window, now) }
        val fresh = window.mapNotNull { runCatching { entry.events().getEvent(it.id) }.getOrNull() }
        // Se olvidan las claves de eventos ya pasados para que la lista no crezca sin fin.
        val warned = prefs.getStringSet(KEY_WARNED, emptySet()).orEmpty()
            .filter { k -> k.substringAfter('@').substringBefore(':').toLongOrNull()?.let { it > now - 86_400_000 } ?: false }
            .toMutableSet()
        for ((event, severe) in WeatherWarnings.pending(fresh, now, warned)) {
            if (notify(event, severe)) warned += WeatherWarnings.key(event, severe)
        }
        prefs.edit().putStringSet(KEY_WARNED, warned).apply()
    }

    /**
     * Mal tiempo en la zona del usuario o cerca (unos 20 km) en las próximas 12 horas, aunque no haya ningún evento:
     * desde Pozuelo avisa también de la tormenta que viene sobre Madrid. Un aviso al día por fenómeno. La zona es la
     * ciudad del usuario (la que detecta el GPS o la que eligió en «Mi ciudad»); si no hay ninguna, no se avisa.
     */
    private suspend fun warnArea(entry: WeatherWarningsEntryPoint, prefs: android.content.SharedPreferences, now: Long) {
        runCatching { entry.locator().detect() }
        val home = entry.prefs().homePlace.value ?: return
        val zone = java.time.ZoneId.systemDefault()
        val forecasts = WeatherWarnings.areaPoints(home.latitude, home.longitude).mapValues { (_, point) ->
            runCatching { entry.weather().load(point.first, point.second, zone) }.getOrNull()?.hours.orEmpty()
        }
        val alert = WeatherWarnings.areaAlert(forecasts, LocalDateTime.now(zone)) ?: return
        val today = java.time.LocalDate.now(zone).toEpochDay()
        val warned = prefs.getStringSet(KEY_AREA_WARNED, emptySet()).orEmpty()
            .filter { it.substringBefore(':').toLongOrNull()?.let { day -> day >= today - 1 } ?: false }
            .toMutableSet()
        val key = WeatherWarnings.areaKey(today, alert.severe)
        if (key !in warned && notifyArea(alert, home.name)) warned += key
        prefs.edit().putStringSet(KEY_AREA_WARNED, warned).apply()
    }

    private fun notifyArea(alert: WeatherWarnings.AreaAlert, place: String): Boolean {
        val manager = NotificationManagerCompat.from(applicationContext)
        if (!manager.areNotificationsEnabled()) return false
        val text = WeatherWarnings.areaText(alert.severe, alert.atHome, place, alert.time) + "\n" + WeatherWarnings.message(alert.severe)
        val open = PendingIntent.getActivity(
            applicationContext, REQUEST_AREA,
            com.wakeagenda.app.assistant.AiNoticeActivity.intent(applicationContext, WeatherWarnings.areaTitle(alert.atHome), text, NOTIFICATION_AREA, weather = true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(applicationContext, AlarmConstants.CHANNEL_EVENTS)
            .setSmallIcon(R.drawable.ic_stat_wakeagenda)
            .setContentTitle(WeatherWarnings.areaTitle(alert.atHome))
            .setContentText(WeatherWarnings.areaText(alert.severe, alert.atHome, place, alert.time))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(open)
            .setAutoCancel(true)
            .let {
                com.wakeagenda.app.alarm.CustomNotificationViews.apply(
                    it, applicationContext, com.wakeagenda.app.alarm.CustomNotificationViews.Look.EVENT,
                    title = WeatherWarnings.areaTitle(alert.atHome),
                    text = WeatherWarnings.areaText(alert.severe, alert.atHome, place, alert.time),
                    pill = tr("Ver", "View", "Voir", "Ansehen", "Vedi", "表示"),
                    detail = WeatherWarnings.message(alert.severe),
                )
            }
            .build()
        return try {
            manager.notify(NOTIFICATION_AREA, notification)
            true
        } catch (_: SecurityException) {
            false
        }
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
            applicationContext, REQUEST_BASE + event.id.toInt(),
            com.wakeagenda.app.assistant.AiNoticeActivity.intent(applicationContext, title, text, NOTIFICATION_BASE + event.id.toInt(), eventId = event.id, weather = true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(applicationContext, AlarmConstants.CHANNEL_EVENTS)
            .setSmallIcon(R.drawable.ic_stat_wakeagenda)
            .setContentTitle(title)
            .setContentText(WeatherWarnings.message(severe))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .let {
                com.wakeagenda.app.alarm.CustomNotificationViews.apply(
                    it, applicationContext, com.wakeagenda.app.alarm.CustomNotificationViews.Look.EVENT,
                    title = title,
                    text = WeatherWarnings.message(severe),
                    pill = tr("Ver", "View", "Voir", "Ansehen", "Vedi", "表示"),
                    detail = text,
                )
            }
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
        const val KEY_AREA_WARNED = "area_warned"
        const val REQUEST_AREA = 619_999
        const val NOTIFICATION_AREA = 629_999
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
