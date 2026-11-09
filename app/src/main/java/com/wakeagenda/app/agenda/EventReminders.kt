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

/** Indica que el aviso es una suspensión (no se reprograma el resto de recordatorios del evento). */
const val EXTRA_IS_SNOOZE = "event_is_snooze"
private const val SNOOZE_REQUEST_BASE = 700_000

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

    override fun snooze(eventId: Long, occurrenceMillis: Long, delayMinutes: Int) {
        val at = System.currentTimeMillis() + delayMinutes * 60_000L
        // Código de petición propio: no pisa el siguiente aviso normal del evento.
        val pi = PendingIntent.getBroadcast(
            context,
            SNOOZE_REQUEST_BASE + eventId.toInt(),
            Intent(context, EventReminderReceiver::class.java)
                .putExtra(EXTRA_EVENT_ID, eventId)
                .putExtra(EXTRA_OCCURRENCE_MILLIS, occurrenceMillis)
                .putExtra(EXTRA_IS_SNOOZE, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            runCatching { alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
        } catch (e: IllegalStateException) {
            // Límite de alarmas de la app: este aviso suspendido se pierde, el resto sigue.
        }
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

                val occurrenceMillis = intent.getLongExtra(EXTRA_OCCURRENCE_MILLIS, 0L)
                if (event.alarmReminder) {
                    // «Recordatorio con alarma»: suena como una alarma (sonido, vibración y reto de preguntas).
                    scheduler.schedule(event)
                    androidx.core.content.ContextCompat.startForegroundService(
                        context,
                        Intent(context, com.wakeagenda.app.alarm.AlarmService::class.java)
                            .setAction(AlarmConstants.ACTION_START)
                            .putExtra(AlarmConstants.EXTRA_ALARM_ID, AlarmConstants.eventAlarmId(eventId)),
                    )
                    return@launch
                }
                val manager = NotificationManagerCompat.from(context)
                if (!manager.areNotificationsEnabled()) return@launch

                // Ya se deja programado el siguiente aviso (otro recordatorio del mismo evento o la siguiente ocurrencia).
                scheduler.schedule(event)
                val shown = event.atOccurrence(occurrenceMillis)
                // En la hora local del evento si va en otra zona: «A las 16:20 (Canarias)».
                val time = com.wakeagenda.app.domain.model.EventTime.start(shown)
                val details = buildString {
                    append(tr("A las $time", "At $time", "À $time", "Um $time", "Alle $time", "${time} に"))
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
                // «Ver» (tocar el aviso) abre la app en el detalle de este evento.
                val view = PendingIntent.getActivity(
                    context, SNOOZE_REQUEST_BASE + eventId.toInt(), openEventIntent(context, eventId, shown.startMillis),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                // «Suspender» abre una ventana para elegir cuántos minutos u horas.
                val snooze = PendingIntent.getActivity(
                    context, eventId.toInt(), snoozeIntent(context, eventId, shown.startMillis),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val notification = NotificationCompat.Builder(context, AlarmConstants.CHANNEL_EVENTS)
                    .setSmallIcon(R.drawable.ic_stat_wakeagenda)
                    .setContentTitle(event.title)
                    .setContentText(details.lineSequence().first())
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setContentIntent(view)
                    .setFullScreenIntent(open, true)
                    .addAction(
                        0,
                        tr("Suspender", "Snooze", "Reporter", "Später erinnern", "Posticipa", "スヌーズ"),
                        snooze,
                    )
                    .setAutoCancel(true)
                    .let { builder ->
                        com.wakeagenda.app.alarm.CustomNotificationViews.apply(
                            builder, context, com.wakeagenda.app.alarm.CustomNotificationViews.Look.EVENT,
                            title = event.title,
                            text = details.lineSequence().first(),
                            pill = tr("Ver", "View", "Voir", "Ansehen", "Vedi", "表示"),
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

/** Abre la app (pantalla principal) con la petición de mostrar el detalle de [eventId] en la ocurrencia [occurrenceMillis]. */
fun openEventIntent(context: Context, eventId: Long, occurrenceMillis: Long): Intent =
    Intent(context, com.wakeagenda.app.MainActivity::class.java)
        .putExtra(EXTRA_EVENT_ID, eventId)
        .putExtra(EXTRA_OCCURRENCE_MILLIS, occurrenceMillis)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

/** Ventana para elegir cuánto suspender el aviso del evento [eventId] (ocurrencia [occurrenceMillis]). */
fun snoozeIntent(context: Context, eventId: Long, occurrenceMillis: Long): Intent =
    Intent(context, EventSnoozeActivity::class.java)
        .putExtra(EXTRA_EVENT_ID, eventId)
        .putExtra(EXTRA_OCCURRENCE_MILLIS, occurrenceMillis)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
