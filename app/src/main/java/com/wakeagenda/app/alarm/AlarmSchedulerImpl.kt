package com.wakeagenda.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.wakeagenda.app.MainActivity
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.scheduling.AlarmScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZonedDateTime
import javax.inject.Inject

/**
 * Usa AlarmManager.setAlarmClock: es la API pensada para despertadores, dispara con exactitud
 * incluso en Doze y no requiere el permiso SCHEDULE_EXACT_ALARM.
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
        alarmManager.setAlarmClock(
            AlarmManager.AlarmClockInfo(triggerAt, showAppIntent()),
            firePendingIntent(alarm.id, snooze = false),
        )
    }

    override fun cancel(alarmId: Long) {
        alarmManager.cancel(firePendingIntent(alarmId, snooze = false))
    }

    override fun scheduleSnooze(alarmId: Long, delayMinutes: Int) {
        val triggerAt = System.currentTimeMillis() + delayMinutes * 60_000L
        alarmManager.setAlarmClock(
            AlarmManager.AlarmClockInfo(triggerAt, showAppIntent()),
            firePendingIntent(alarmId, snooze = true),
        )
    }

    override fun cancelSnooze(alarmId: Long) {
        alarmManager.cancel(firePendingIntent(alarmId, snooze = true))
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
}
