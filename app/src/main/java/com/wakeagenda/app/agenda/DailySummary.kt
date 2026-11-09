package com.wakeagenda.app.agenda

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.wakeagenda.app.MainActivity
import com.wakeagenda.app.R
import com.wakeagenda.app.alarm.AlarmConstants
import com.wakeagenda.app.alarm.CustomNotificationViews
import com.wakeagenda.app.alarm.NextAlarmCalculator
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.Recurrence
import com.wakeagenda.app.domain.model.durationMillis
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.i18n.tr
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/** Una alarma o un evento de hoy en el resumen del día. */
data class DayItem(
    /** Identifica el elemento y su hora: si cambia, es «algo nuevo» y el resumen descartado vuelve a salir. */
    val key: String,
    val isAlarm: Boolean,
    val title: String,
    /** Evento de todo el día (o de varios días que ya había empezado): sin hora, va primero. */
    val allDay: Boolean,
    /** Hora a la que suena o empieza (en uno de todo el día, el inicio del día). */
    val atMillis: Long,
    /** Cuándo deja de mostrarse: al sonar la alarma o al terminar el evento. */
    val untilMillis: Long,
    /** Solo eventos: cuál y qué ocurrencia, para abrir la app justo en él al tocarlo. */
    val eventId: Long? = null,
    val occurrenceMillis: Long = 0L,
    /** Zona del evento en su calendario (para mostrar su hora local si va en otra); null = la del móvil. */
    val timeZone: String? = null,
)

/** Lo que muestra el resumen y cuándo hay que revisarlo (lo primero que pasa o, si nada, la medianoche). */
data class DayPlan(val items: List<DayItem>, val nextChangeMillis: Long)

/** Cálculo puro del resumen del día: alarmas que aún suenan hoy y eventos de hoy que no han terminado. */
object DaySummaryItems {
    fun build(alarms: List<Alarm>, events: List<Event>, now: ZonedDateTime): DayPlan {
        val zone = now.zone
        val today = now.toLocalDate()
        val nowMillis = now.toInstant().toEpochMilli()
        val dayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val alarmItems = alarms.filter { it.enabled }.mapNotNull { alarm ->
            val at = NextAlarmCalculator.next(alarm, now) ?: return@mapNotNull null
            if (at.toLocalDate() != today) return@mapNotNull null
            val atMillis = at.toInstant().toEpochMilli()
            DayItem(
                key = "a:${alarm.id}:${atMillis / 60_000}",
                isAlarm = true,
                title = alarm.label,
                allDay = false,
                atMillis = atMillis,
                untilMillis = atMillis + 60_000,
            )
        }
        val eventItems = Recurrence.occurrencesOn(events, today, zone).mapNotNull { event ->
            val wholeDay = event.allDay || event.startMillis < dayStart
            val until = if (wholeDay) dayEnd else minOf(event.startMillis + event.durationMillis, dayEnd)
            if (until <= nowMillis) return@mapNotNull null
            DayItem(
                key = "e:${event.id}:${event.startMillis}",
                isAlarm = false,
                title = event.title,
                allDay = wholeDay,
                atMillis = if (wholeDay) dayStart else event.startMillis,
                untilMillis = until,
                eventId = event.id,
                occurrenceMillis = event.startMillis,
                timeZone = event.timeZone,
            )
        }
        val items = (alarmItems + eventItems).sortedWith(
            compareBy<DayItem>({ !it.allDay }, { it.atMillis }, { !it.isAlarm }, { it.title }),
        )
        val nextChange = (items.map { it.untilMillis } + dayEnd).filter { it > nowMillis }.minOrNull() ?: dayEnd
        return DayPlan(items, nextChange)
    }
}

/**
 * Aviso «Hoy» en el panel de notificaciones: las alarmas que aún van a sonar hoy y los eventos de hoy, con el diseño
 * naranja degradado de los avisos de WakeAgenda. Silencioso; se puede quitar deslizando y vuelve al día siguiente o si se añade o cambia
 * algo de hoy. Sin nada para hoy, no se muestra.
 *
 * Se actualiza solo: al cambiar alarmas o agenda (mientras la app está en memoria), al pasar cada alarma o terminar
 * cada evento y a medianoche (con una alarma aproximada del sistema), y al encender el móvil.
 */
@Singleton
class DailySummary @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarmRepository: AlarmRepository,
    private val eventRepository: EventRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var started = false
    /** Contenido del último aviso publicado, para no volver a publicar lo mismo. */
    private var lastPosted: String? = null

    private val prefs get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Sigue los cambios de alarmas y agenda (una vez por proceso). */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            combine(alarmRepository.observeAlarms(), eventRepository.observeEvents()) { alarms, events -> alarms to events }
                .collectLatest { (alarms, events) -> runCatching { update(alarms, events) } }
        }
    }

    /** Recalcula y publica (o quita) el aviso ahora. */
    suspend fun refresh() {
        runCatching { update(alarmRepository.observeAlarms().first(), eventRepository.observeEvents().first()) }
    }

    /** El usuario quitó el aviso: no vuelve a salir hoy salvo que aparezca algo nuevo. */
    fun onDismissed() {
        prefs.edit()
            .putLong(KEY_DISMISSED_DAY, prefs.getLong(KEY_SHOWN_DAY, -1L))
            .putStringSet(KEY_DISMISSED, prefs.getStringSet(KEY_SHOWN, emptySet()).orEmpty())
            .apply()
        lastPosted = null
    }

    private suspend fun update(alarms: List<Alarm>, events: List<Event>) = mutex.withLock {
        val now = ZonedDateTime.now()
        val plan = DaySummaryItems.build(alarms, events, now)
        scheduleNext(plan.nextChangeMillis)
        // Los widgets cambian en los mismos momentos que este aviso (cambios de alarmas o agenda, alarma que pasa,
        // evento que termina, medianoche): se repintan aquí, aunque el aviso se haya quitado o no haya nada hoy.
        com.wakeagenda.app.widget.WakeWidgets.refreshAll(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val today = now.toLocalDate().toEpochDay()
        val keys = plan.items.map { it.key }.toSet()
        val dismissedToday = prefs.getLong(KEY_DISMISSED_DAY, -1L) == today &&
            prefs.getStringSet(KEY_DISMISSED, emptySet()).orEmpty().containsAll(keys)
        if (plan.items.isEmpty() || dismissedToday) {
            manager.cancel(AlarmConstants.NOTIFICATION_ID_DAY_SUMMARY)
            lastPosted = null
            return@withLock
        }
        val title = title(plan.items)
        val lines = plan.items.map(::line)
        val content = title + "\n" + lines.joinToString("\n")
        if (content == lastPosted) return@withLock
        manager.notify(AlarmConstants.NOTIFICATION_ID_DAY_SUMMARY, notification(title, plan.items, lines))
        lastPosted = content
        prefs.edit()
            .putLong(KEY_SHOWN_DAY, today)
            .putStringSet(KEY_SHOWN, keys)
            .remove(KEY_DISMISSED_DAY)
            .remove(KEY_DISMISSED)
            .apply()
    }

    private fun title(items: List<DayItem>): String {
        val alarms = items.count { it.isAlarm }
        val events = items.size - alarms
        // Corto para que quepa en una línea junto al botón: «1 alarma · 1 evento» se cortaba y parecía que había uno solo.
        val parts = buildList {
            if (alarms > 0) add("⏰ $alarms")
            if (events > 0) add("📅 $events")
        }
        return (listOf(tr("Hoy", "Today", "Aujourd’hui", "Heute", "Oggi", "今日")) + parts).joinToString(" · ")
    }

    private fun line(item: DayItem): String {
        val time = if (item.allDay) {
            tr("Todo el día", "All day", "Toute la journée", "Ganztägig", "Tutto il giorno", "終日")
        } else {
            // En la hora local del evento si va en otra zona: «16:20 (Canarias)».
            val device = java.time.ZoneId.systemDefault()
            val foreign = com.wakeagenda.app.domain.model.EventTime.foreignZone(item.timeZone, item.atMillis, device)
            Instant.ofEpochMilli(item.atMillis).atZone(foreign ?: device).format(TIME) +
                (foreign?.let { " (${com.wakeagenda.app.domain.model.EventTime.zoneLabel(it)})" } ?: "")
        }
        val name = item.title.ifBlank {
            if (item.isAlarm) tr("Alarma", "Alarm", "Alarme", "Wecker", "Sveglia", "アラーム")
            else tr("Evento", "Event", "Événement", "Termin", "Evento", "予定")
        }
        return "${if (item.isAlarm) "⏰" else "📅"} $time · $name"
    }

    private fun notification(title: String, items: List<DayItem>, lines: List<String>): android.app.Notification {
        // Plegado: todos seguidos en el texto (caben los que caben). Desplegado: una fila tocable por elemento.
        val compact = lines.joinToString("   ")
        val open = PendingIntent.getActivity(
            context, REQUEST_OPEN, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val dismissed = PendingIntent.getBroadcast(
            context, REQUEST_DISMISSED,
            Intent(context, DailySummaryReceiver::class.java).setAction(ACTION_DISMISSED),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, AlarmConstants.CHANNEL_DAY_SUMMARY)
            .setSmallIcon(R.drawable.ic_stat_wakeagenda)
            .setContentTitle(title)
            .setContentText(compact)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(open)
            .setDeleteIntent(dismissed)
            .let { builder ->
                CustomNotificationViews.apply(
                    builder, context, CustomNotificationViews.Look.ALARM,
                    title = title,
                    text = compact,
                    // Sin botón «Ver»: con él no cabía el título («Hoy · ⏰ 1 · 📅 2»). Tocar el aviso abre la app igual.
                    pill = null,
                )
            }
            .setCustomBigContentView(expanded(title, items, lines, open))
            .build()
    }

    /**
     * Vista desplegada: una fila por alarma o evento. Tocar un evento abre la app en ese evento (la misma ocurrencia);
     * tocar una alarma, o «+N más», abre la app.
     */
    private fun expanded(title: String, items: List<DayItem>, lines: List<String>, open: PendingIntent): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.notification_day_summary_big).apply {
            setInt(R.id.notif_root, "setBackgroundResource", CustomNotificationViews.Look.ALARM.background)
            setTextViewText(R.id.notif_title, title)
        }
        val visible = if (items.size > MAX_LINES) MAX_LINES - 1 else items.size
        items.take(visible).forEachIndexed { index, item ->
            val eventId = item.eventId
            val tap = if (eventId != null) {
                PendingIntent.getActivity(
                    context, REQUEST_ROW_BASE + index, openEventIntent(context, eventId, item.occurrenceMillis),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            } else open
            views.addView(R.id.notif_rows, row(if (eventId != null) "${lines[index]}  ›" else lines[index], tap))
        }
        if (items.size > visible) {
            val more = items.size - visible
            views.addView(R.id.notif_rows, row(tr("+$more más", "+$more more", "+$more de plus", "+$more weitere", "+$more altri", "ほか ${more} 件"), open))
        }
        return views
    }

    private fun row(text: String, tap: PendingIntent) =
        RemoteViews(context.packageName, R.layout.notification_day_row).apply {
            setTextViewText(R.id.notif_row_text, text)
            setOnClickPendingIntent(R.id.notif_row_text, tap)
        }

    /** Próxima revisión: alarma aproximada (no necesita permiso de alarma exacta; puede retrasarse unos minutos). */
    private fun scheduleNext(atMillis: Long) {
        val pending = PendingIntent.getBroadcast(
            context, REQUEST_REFRESH,
            Intent(context, DailySummaryReceiver::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        runCatching {
            context.getSystemService(AlarmManager::class.java)
                .setAndAllowWhileIdle(AlarmManager.RTC, atMillis + 1_000, pending)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.wakeagenda.app.action.DAY_SUMMARY_REFRESH"
        const val ACTION_DISMISSED = "com.wakeagenda.app.action.DAY_SUMMARY_DISMISSED"

        private const val PREFS = "wakeagenda_day_summary"
        private const val KEY_SHOWN_DAY = "shown_day"
        private const val KEY_SHOWN = "shown_keys"
        private const val KEY_DISMISSED_DAY = "dismissed_day"
        private const val KEY_DISMISSED = "dismissed_keys"

        private const val REQUEST_OPEN = 4_105
        private const val REQUEST_DISMISSED = 4_106
        private const val REQUEST_REFRESH = 4_107
        /** Filas del resumen desplegado: 4_110, 4_111… (una por fila visible). */
        private const val REQUEST_ROW_BASE = 4_110

        /** Líneas de la lista desplegada; si hay más, la última dice cuántas faltan. */
        private const val MAX_LINES = 8

        private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}

/** Revisión programada del resumen del día y aviso de que el usuario lo quitó. */
@AndroidEntryPoint
class DailySummaryReceiver : BroadcastReceiver() {
    @Inject lateinit var summary: DailySummary

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == DailySummary.ACTION_DISMISSED) {
            summary.onDismissed()
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                summary.refresh()
            } finally {
                pending.finish()
            }
        }
    }
}
