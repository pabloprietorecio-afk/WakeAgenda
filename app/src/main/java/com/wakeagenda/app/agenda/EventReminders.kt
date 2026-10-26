package com.wakeagenda.app.agenda

import com.wakeagenda.app.R
import com.wakeagenda.app.i18n.tr
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wakeagenda.app.alarm.AlarmConstants
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.Recurrence
import com.wakeagenda.app.domain.model.atOccurrence
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.domain.scheduling.EventReminderScheduler
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

const val EXTRA_EVENT_ID = "event_id"

/** Inicio (ms) de la ocurrencia a la que se refiere el aviso; en eventos que se repiten no es la fecha original. */
const val EXTRA_OCCURRENCE_MILLIS = "occurrence_millis"

private const val EVENT_NOTIFICATION_BASE = 100_000
fun eventNotificationId(eventId: Long): Int = EVENT_NOTIFICATION_BASE + eventId.toInt()

/**
 * Recordatorios exactos (setExactAndAllowWhileIdle, cubierto por USE_EXACT_ALARM). Si el sistema
 * deniega el permiso se usa una alarma aproximada para no cerrar la app.
 */
class EventReminderSchedulerImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : EventReminderScheduler {

    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    override fun schedule(event: Event) {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        // De todos los avisos del evento, el primero que aún no ha pasado (en series, de la siguiente ocurrencia). Al
        // dispararse se vuelve a programar, así que van saliendo uno tras otro.
        var triggerAt = Long.MAX_VALUE
        var occurrenceStart = 0L
        for (minutes in event.reminders) {
            val reminderMillis = minutes * 60_000L
            val next = Recurrence.nextOccurrence(event, now + reminderMillis + 1, zone) ?: continue
            val at = next.startMillis - reminderMillis
            if (at < triggerAt) {
                triggerAt = at
                occurrenceStart = next.startMillis
            }
        }
        if (occurrenceStart == 0L) {
            cancel(event.id)
            return
        }
        try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent(event.id, occurrenceStart))
        } catch (e: SecurityException) {
            try {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent(event.id, occurrenceStart))
            } catch (e2: RuntimeException) {
                // Android limita las alarmas de cada app (unas 500): este aviso se queda sin programar y se
                // reintenta en la próxima sincronización o al reiniciar. Lanzar el error cortaría todo lo demás.
            }
        } catch (e: IllegalStateException) {
            // Mismo límite de alarmas en versiones donde se notifica con esta excepción.
        }
    }

    override fun cancel(eventId: Long) {
        alarmManager.cancel(pendingIntent(eventId))
    }

    private fun pendingIntent(eventId: Long, occurrenceMillis: Long = 0L): PendingIntent = PendingIntent.getBroadcast(
        context,
        eventId.toInt(),
        Intent(context, EventReminderReceiver::class.java)
            .putExtra(EXTRA_EVENT_ID, eventId)
            .putExtra(EXTRA_OCCURRENCE_MILLIS, occurrenceMillis),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

@AndroidEntryPoint
class EventReminderReceiver : BroadcastReceiver() {

    @Inject lateinit var repository: EventRepository
    @Inject lateinit var scheduler: EventReminderScheduler

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L)
        if (eventId < 0) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val event = repository.getEvent(eventId) ?: return@launch
                val manager = NotificationManagerCompat.from(context)
                if (!manager.areNotificationsEnabled()) return@launch

                val occurrenceMillis = intent.getLongExtra(EXTRA_OCCURRENCE_MILLIS, 0L)
                // Ya se deja programado el siguiente aviso (otro recordatorio del mismo evento o la siguiente ocurrencia).
                scheduler.schedule(event)
                val shown = event.atOccurrence(occurrenceMillis)
                val time = Instant.ofEpochMilli(shown.startMillis).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("HH:mm"))
                val details = buildString {
                    append(tr("A las $time", "At $time", "À $time", "Um $time", "Alle $time"))
                    if (event.location.isNotBlank()) append(" · ${event.location}")
                    shown.weatherAdvice?.let { append("\n$it") }
                }
                val popupIntent = Intent(context, EventPopupActivity::class.java)
                    .putExtra(EXTRA_EVENT_ID, eventId)
                    .putExtra(EXTRA_OCCURRENCE_MILLIS, shown.startMillis)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                val open = PendingIntent.getActivity(
                    context, eventId.toInt(), popupIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val notification = NotificationCompat.Builder(context, AlarmConstants.CHANNEL_EVENTS)
                    .setSmallIcon(R.drawable.ic_stat_wakeagenda)
                    .setContentTitle(event.title)
                    .setContentText(details.lineSequence().first())
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setContentIntent(open)
                    .setFullScreenIntent(open, true)
                    .setAutoCancel(true)
                    .let { builder ->
                        com.wakeagenda.app.alarm.CustomNotificationViews.apply(
                            builder, context, com.wakeagenda.app.alarm.CustomNotificationViews.Look.EVENT,
                            title = event.title,
                            text = details.lineSequence().first(),
                            pill = tr("Ver", "View", "Voir", "Ansehen", "Vedi"),
                            detail = details,
                        )
                    }
                    .build()
                manager.notify(eventNotificationId(eventId), notification)
                // Con el permiso «Mostrar sobre otras apps» la ventana se abre directamente.
                if (android.provider.Settings.canDrawOverlays(context)) {
                    runCatching { context.startActivity(popupIntent) }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
