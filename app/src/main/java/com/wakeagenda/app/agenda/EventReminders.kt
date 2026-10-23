package com.wakeagenda.app.agenda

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
        val triggerAt = event.startMillis - event.reminderMinutes * 60_000L
        if (triggerAt <= System.currentTimeMillis()) {
            cancel(event.id)
            return
        }
        try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent(event.id))
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent(event.id))
        }
    }

    override fun cancel(eventId: Long) {
        alarmManager.cancel(pendingIntent(eventId))
    }

    private fun pendingIntent(eventId: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        eventId.toInt(),
        Intent(context, EventReminderReceiver::class.java).putExtra(EXTRA_EVENT_ID, eventId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

@AndroidEntryPoint
class EventReminderReceiver : BroadcastReceiver() {

    @Inject lateinit var repository: EventRepository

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

                val time = Instant.ofEpochMilli(event.startMillis).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("HH:mm"))
                val details = buildString {
                    append(tr("A las $time", "At $time"))
                    if (event.location.isNotBlank()) append(" · ${event.location}")
                    event.weatherAdvice?.let { append("\n$it") }
                }
                val popupIntent = Intent(context, EventPopupActivity::class.java)
                    .putExtra(EXTRA_EVENT_ID, eventId)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                val open = PendingIntent.getActivity(
                    context, eventId.toInt(), popupIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val notification = NotificationCompat.Builder(context, AlarmConstants.CHANNEL_EVENTS)
                    .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
                    .setContentTitle(event.title)
                    .setContentText(details.lineSequence().first())
                    .setStyle(NotificationCompat.BigTextStyle().bigText(details))
                    .setCategory(NotificationCompat.CATEGORY_REMINDER)
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setContentIntent(open)
                    .setFullScreenIntent(open, true)
                    .setAutoCancel(true)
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
