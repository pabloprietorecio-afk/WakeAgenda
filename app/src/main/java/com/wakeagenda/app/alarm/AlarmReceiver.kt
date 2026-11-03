package com.wakeagenda.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.wakeagenda.app.domain.model.RepeatMode
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.scheduling.AlarmScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {

    @Inject lateinit var repository: AlarmRepository
    @Inject lateinit var scheduler: AlarmScheduler
    @Inject lateinit var timer: TimerManager

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(AlarmConstants.EXTRA_ALARM_ID, -1L)
        if (alarmId < 0) return
        val isSnooze = intent.getBooleanExtra(AlarmConstants.EXTRA_IS_SNOOZE, false)

        // 1) Arrancar el sonido cuanto antes.
        ContextCompat.startForegroundService(
            context,
            Intent(context, AlarmService::class.java)
                .setAction(AlarmConstants.ACTION_START)
                .putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
                .putExtra(AlarmConstants.EXTRA_IS_SNOOZE, isSnooze),
        )

        // El temporizador no tiene fila de alarma: solo hay que borrar la cuenta atrás.
        if (AlarmConstants.isTimerAlarm(alarmId)) {
            if (!isSnooze) timer.onFired(AlarmConstants.timerIdOf(alarmId))
            return
        }

        // 2) Programar la siguiente repetición (o desactivar si era de una sola vez).
        if (isSnooze) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val alarm = repository.getAlarm(alarmId) ?: return@launch
                if (alarm.repeatMode == RepeatMode.ONCE) {
                    repository.upsert(alarm.copy(enabled = false))
                } else if (alarm.repeatMode == RepeatMode.EVERY &&
                    NextAlarmCalculator.next(alarm, java.time.ZonedDateTime.now()) == null
                ) {
                    // Última vez de una alarma periódica con fecha de fin: se apaga sola.
                    repository.upsert(alarm.copy(enabled = false))
                } else {
                    scheduler.schedule(alarm)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
