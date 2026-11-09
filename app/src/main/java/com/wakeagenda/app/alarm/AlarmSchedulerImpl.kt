package com.wakeagenda.app.alarm

import com.wakeagenda.app.R
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.wakeagenda.app.MainActivity
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.scheduling.AlarmScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZonedDateTime
import javax.inject.Inject

/**
 * Usa AlarmManager.setAlarmClock: es la API pensada para despertadores, dispara con exactitud
 * incluso en Doze. Requiere USE_EXACT_ALARM (Android 13+) o SCHEDULE_EXACT_ALARM (Android 12);
 * si el sistema lo deniega, se usa una alarma aproximada en lugar de cerrar la app.
 */
class AlarmSchedulerImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : AlarmScheduler {

    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    override fun schedule(alarm: Alarm) {
        val next = NextAlarmCalculator.next(alarm, ZonedDateTime.now())
        if (next == null) {
            cancel(alarm.id)
            return
        }
        val triggerAt = next.toInstant().toEpochMilli()
        setClock(triggerAt, firePendingIntent(alarm.id, snooze = false))
    }

    override fun cancel(alarmId: Long) {
        alarmManager.cancel(firePendingIntent(alarmId, snooze = false))
    }

    override fun scheduleSnooze(alarmId: Long, delayMinutes: Int) {
        val triggerAt = System.currentTimeMillis() + delayMinutes * 60_000L
        setClock(triggerAt, firePendingIntent(alarmId, snooze = true))
        postSnoozedNotification(triggerAt)
    }

    override fun cancelSnooze(alarmId: Long) {
        alarmManager.cancel(firePendingIntent(alarmId, snooze = true))
        context.getSystemService(android.app.NotificationManager::class.java).cancel(AlarmConstants.NOTIFICATION_ID_SNOOZED)
    }

    /**
     * «Alarma suspendida hasta las HH:mm»: aviso silencioso y fijo con el icono de WakeAgenda en la barra de estado, con
     * el diseño propio de los avisos de la alarma (naranja) y la cuenta atrás hasta que vuelve a sonar.
     */
    private fun postSnoozedNotification(triggerAt: Long) {
        val time = java.time.Instant.ofEpochMilli(triggerAt).atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        val notification = androidx.core.app.NotificationCompat.Builder(context, AlarmConstants.CHANNEL_ALARMS_QUIET)
            .setSmallIcon(R.drawable.ic_stat_wakeagenda)
            .setContentTitle(tr("Alarma suspendida", "Alarm snoozed", "Alarme suspendue", "Wecker pausiert", "Sveglia sospesa", "アラームをスヌーズしました"))
            .setContentText(tr("Vuelve a sonar a las $time", "Rings again at $time", "Sonne à nouveau à $time", "Klingelt wieder um $time", "Suona di nuovo alle $time", "${time} に再び鳴ります"))
            .setCategory(androidx.core.app.NotificationCompat.CATEGORY_ALARM)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setWhen(triggerAt)
            .setShowWhen(true)
            .setContentIntent(showAppIntent())
            .let { builder ->
                CustomNotificationViews.apply(
                    builder, context, CustomNotificationViews.Look.ALARM,
                    title = "💤 " + tr("Alarma suspendida", "Alarm snoozed", "Alarme suspendue", "Wecker pausiert", "Sveglia sospesa", "アラームをスヌーズしました"),
                    text = tr("Vuelve a sonar a las $time", "Rings again at $time", "Sonne à nouveau à $time", "Klingelt wieder um $time", "Suona di nuovo alle $time", "${time} に再び鳴ります"),
                    pill = time,
                    detail = tr(
                        "Para apagarla tendrás que responder a las preguntas cuando vuelva a sonar.",
                        "To turn it off you’ll answer the questions when it rings again.",
                        "Pour l’éteindre, tu répondras aux questions quand elle sonnera à nouveau.",
                        "Zum Ausschalten beantwortest du die Fragen, wenn er wieder klingelt.",
                        "Per spegnerla risponderai alle domande quando suonerà di nuovo.",
                        "止めるには、次に鳴ったときに質問に答えてください。",
                    ),
                    chronometerBase = android.os.SystemClock.elapsedRealtime() + (triggerAt - System.currentTimeMillis()),
                    countDown = true,
                )
            }
            .build()
        context.getSystemService(android.app.NotificationManager::class.java).notify(AlarmConstants.NOTIFICATION_ID_SNOOZED, notification)
    }

    /**
     * setAlarmClock lanza SecurityException si la app no tiene permiso de alarma exacta.
     * El permiso se declara en el manifiesto; esto es solo una red de seguridad para no
     * cerrar la app: la alarma sonaría con retraso (aproximada) hasta corregirlo.
     */
    private fun setClock(triggerAt: Long, operation: PendingIntent) {
        try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showAppIntent()), operation)
        } catch (e: SecurityException) {
            Log.e(TAG, "Sin permiso de alarma exacta; se usa una alarma aproximada", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, operation)
        }
    }

    private fun showAppIntent(): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun firePendingIntent(alarmId: Long, snooze: Boolean): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmConstants.ACTION_FIRE)
            .putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
            .putExtra(AlarmConstants.EXTRA_IS_SNOOZE, snooze)
        val requestCode = (alarmId * 2 + if (snooze) 1 else 0).toInt()
        return PendingIntent.getBroadcast(
            context, requestCode, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private companion object {
        const val TAG = "AlarmScheduler"
    }
}
