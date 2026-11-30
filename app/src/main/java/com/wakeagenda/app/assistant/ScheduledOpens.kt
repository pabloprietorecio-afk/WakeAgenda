package com.wakeagenda.app.assistant

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wakeagenda.app.R
import com.wakeagenda.app.alarm.AlarmConstants
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.morning.RadioLibrary
import com.wakeagenda.app.morning.RadioPlayer
import com.wakeagenda.app.morning.RadioStation
import com.wakeagenda.app.morning.RadioStations
import com.wakeagenda.app.widget.WidgetLinks
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/** Cómo se abre cada cosa de la app que puede pedir el asistente. */
object AppOpener {

    /** La pantalla o ventana que corresponde (la radio se pone aparte con [findStation]). */
    fun intent(context: Context, target: AppTarget, value: String): Intent = when (target) {
        AppTarget.TV -> WidgetLinks.popup(context, WidgetLinks.TV).apply {
            if (value.isNotBlank()) putExtra(WidgetLinks.EXTRA_TV_CHANNEL, value)
        }
        AppTarget.RADIO -> WidgetLinks.popup(context, WidgetLinks.RADIO)
        AppTarget.PODCAST -> WidgetLinks.popup(context, WidgetLinks.PODCAST).apply {
            if (value.isNotBlank()) putExtra(WidgetLinks.EXTRA_PODCAST_QUERY, value)
        }
        AppTarget.NEWS -> WidgetLinks.popup(context, WidgetLinks.NEWS)
        AppTarget.WEATHER -> WidgetLinks.popup(context, WidgetLinks.WEATHER)
        AppTarget.TRIVIA -> WidgetLinks.open(context, WidgetLinks.TRIVIA)
        AppTarget.NOTES -> WidgetLinks.open(context, WidgetLinks.NOTES)
        AppTarget.AGENDA -> WidgetLinks.open(context, WidgetLinks.AGENDA)
        AppTarget.ALARMS -> WidgetLinks.open(context, WidgetLinks.ALARMS)
        AppTarget.NAVIGATE -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(value)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        AppTarget.PLACES -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(value)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** La emisora pedida por su nombre («la SER» → «Cadena SER»), entre favoritas, las del país y el catálogo. */
    fun findStation(name: String, favorites: List<RadioStation>, country: String?): RadioStation? {
        if (name.isBlank()) return null
        val catalog = (favorites + RadioStations.forCountry(country).orEmpty() + RadioStations.everywhere()).distinctBy { it.name }
        val wanted = key(name)
        return catalog.firstOrNull { key(it.name) == wanted }
            ?: catalog.firstOrNull { key(it.name).contains(wanted) || wanted.contains(key(it.name)) }
    }

    private fun key(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
            .replace(Regex("^(la|el|los|las|radio|cadena)\\s+"), "")
            .replace(Regex("[^a-z0-9]"), "")

    fun label(target: AppTarget, value: String): String {
        val base = when (target) {
            AppTarget.TV -> tr("Tele", "TV", "Télé", "TV", "TV", "テレビ")
            AppTarget.RADIO -> tr("Radio", "Radio", "Radio", "Radio", "Radio", "ラジオ")
            AppTarget.PODCAST -> tr("Pódcast", "Podcast", "Podcast", "Podcast", "Podcast", "ポッドキャスト")
            AppTarget.NEWS -> tr("Noticias", "News", "Actualités", "Nachrichten", "Notizie", "ニュース")
            AppTarget.WEATHER -> tr("El tiempo", "Weather", "Météo", "Wetter", "Meteo", "天気")
            AppTarget.TRIVIA -> "Trivial"
            AppTarget.NOTES -> tr("Notas", "Notes", "Notes", "Notizen", "Note", "メモ")
            AppTarget.AGENDA -> tr("Agenda", "Calendar", "Agenda", "Kalender", "Agenda", "予定")
            AppTarget.ALARMS -> tr("Alarmas", "Alarms", "Alarmes", "Wecker", "Sveglie", "アラーム")
            AppTarget.NAVIGATE -> tr("Ruta", "Directions", "Itinéraire", "Route", "Percorso", "ルート")
            AppTarget.PLACES -> tr("Buscar cerca", "Search nearby", "Chercher à proximité", "In der Nähe suchen", "Cerca vicino", "近くを検索")
        }
        return if (value.isBlank()) base else "$base · $value"
    }
}

/** Algo de la app que se abrirá a una hora («abre La 1 mañana a las 07:00»). */
data class ScheduledOpen(val id: Long, val target: AppTarget, val value: String, val atMillis: Long)

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ScheduledOpenEntryPoint {
    fun radio(): RadioPlayer
    fun config(): AssistantConfig
    fun prefs(): UserPrefs
}

/**
 * Guarda y programa lo que se abre a una hora. A esa hora salta una notificación que se abre a pantalla completa (como una
 * alarma) en lo pedido; la radio, además, empieza a sonar sola.
 */
object ScheduledOpens {
    private const val PREFS = "wakeagenda_scheduled_opens"
    private const val KEY = "list"
    const val EXTRA_ID = "scheduled_open_id"

    @Synchronized
    fun all(context: Context): List<ScheduledOpen> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val target = AppTarget.entries.firstOrNull { it.name == o.optString("target") } ?: return@mapNotNull null
                ScheduledOpen(o.optLong("id"), target, o.optString("value"), o.optLong("at"))
            }
        } catch (e: org.json.JSONException) {
            emptyList()
        }
    }

    @Synchronized
    fun add(context: Context, item: ScheduledOpen) {
        save(context, all(context).filter { it.id != item.id } + item)
        arm(context, item)
    }

    @Synchronized
    fun remove(context: Context, id: Long) {
        save(context, all(context).filter { it.id != id })
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, id))
    }

    /** Tras reiniciar el móvil: se vuelven a programar los que quedan por llegar. */
    fun restore(context: Context) {
        val now = System.currentTimeMillis()
        val list = all(context)
        save(context, list.filter { it.atMillis > now - 60_000 })
        list.filter { it.atMillis > now - 60_000 }.forEach { arm(context, it) }
    }

    private fun arm(context: Context, item: ScheduledOpen) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val at = maxOf(item.atMillis, System.currentTimeMillis() + 2_000)
        try {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, item.id))
        } catch (e: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, item.id))
        }
    }

    private fun pending(context: Context, id: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_BASE + (id % 100_000L).toInt(),
        Intent(context, ScheduledOpenReceiver::class.java).setData(Uri.parse("wakeagenda://open/$id")).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun save(context: Context, list: List<ScheduledOpen>) {
        val array = JSONArray()
        list.forEach { array.put(JSONObject().put("id", it.id).put("target", it.target.name).put("value", it.value).put("at", it.atMillis)) }
        prefs(context).edit().putString(KEY, array.toString()).apply()
        PendingRequests.touch()
    }

    /** Pone la emisora pedida si se encuentra y se puede (las internacionales son Premium). Devuelve su nombre o null. */
    fun playRadio(context: Context, name: String): String? {
        val entry = EntryPointAccessors.fromApplication(context, ScheduledOpenEntryPoint::class.java)
        val radio = entry.radio()
        val station = AppOpener.findStation(name, radio.favoriteStations(), entry.prefs().homePlace.value?.countryCode)
            ?: if (name.isBlank()) radio.lastStation() ?: radio.favoriteStations().firstOrNull() else null
        if (station == null || !RadioLibrary.isAllowed(station, entry.config().isPremium)) return null
        radio.play(station)
        return station.name
    }

    private const val REQUEST_BASE = 650_000
    const val NOTIFICATION_BASE = 660_000
}

/** Llega la hora: notificación a pantalla completa que abre lo pedido (y la radio, que suene ya). */
class ScheduledOpenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(ScheduledOpens.EXTRA_ID, -1L)
        val item = ScheduledOpens.all(context).firstOrNull { it.id == id } ?: return
        ScheduledOpens.remove(context, id)
        val playing = if (item.target == AppTarget.RADIO) runCatching { ScheduledOpens.playRadio(context, item.value) }.getOrNull() else null
        val open = PendingIntent.getActivity(
            context, ScheduledOpens.NOTIFICATION_BASE + (id % 100_000L).toInt(),
            AppOpener.intent(context, item.target, item.value),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val manager = NotificationManagerCompat.from(context)
        val title = if (playing != null) {
            tr("Sonando: $playing", "Now playing: $playing", "En cours : $playing", "Läuft: $playing", "In onda: $playing", "再生中：$playing")
        } else {
            AppOpener.label(item.target, item.value)
        }
        val text = tr(
            "Lo que me pediste para esta hora. Toca para abrirlo.",
            "What you asked me for this time. Tap to open it.",
            "Ce que tu m’as demandé pour cette heure. Touche pour l’ouvrir.",
            "Was du dir für diese Uhrzeit gewünscht hast. Tippe zum Öffnen.",
            "Quello che mi hai chiesto per quest’ora. Tocca per aprirlo.",
            "この時間に頼まれたものです。タップして開きます。",
        )
        val notification = NotificationCompat.Builder(context, AlarmConstants.CHANNEL_EVENTS)
            .setSmallIcon(R.drawable.ic_stat_wakeagenda)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .setAutoCancel(true)
            .let {
                com.wakeagenda.app.alarm.CustomNotificationViews.apply(it, context, com.wakeagenda.app.alarm.CustomNotificationViews.Look.AI, title = title, text = text, pill = tr("Abrir", "Open", "Ouvrir", "Öffnen", "Apri", "開く"))
            }
            .build()
        try {
            manager.notify(ScheduledOpens.NOTIFICATION_BASE + (id % 100_000L).toInt(), notification)
        } catch (e: SecurityException) {
            // Sin permiso de notificaciones: la radio, si era eso, ya suena.
        }
    }
}
