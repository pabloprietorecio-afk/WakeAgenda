package com.wakeagenda.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.wakeagenda.app.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Temporizador: una cuenta atrás que NO crea ninguna alarma. Guarda la hora de fin en preferencias (sobrevive al cierre
 * de la app) y programa un aviso exacto que entra por el mismo camino que una alarma (AlarmReceiver → AlarmService): mismo
 * sonido, reto de preguntas, suspensión y notificación, con el nombre «Temporizador».
 */
@Singleton
class TimerManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    private val _endAt = MutableStateFlow(prefs.getLong(KEY_END, 0L).takeIf { it > System.currentTimeMillis() })
    /** Instante (ms) en que sonará el temporizador, o null si no hay ninguno en marcha. */
    val endAt: StateFlow<Long?> = _endAt.asStateFlow()

    fun start(minutes: Int) {
        val end = System.currentTimeMillis() + minutes * 60_000L
        prefs.edit().putLong(KEY_END, end).apply()
        _endAt.value = end
        try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(end, openApp()), fire())
        } catch (e: SecurityException) {
            Log.e(TAG, "Sin permiso de alarma exacta; se usa un aviso aproximado", e)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, fire())
        }
    }

    fun cancel() {
        alarmManager.cancel(fire())
        prefs.edit().remove(KEY_END).apply()
        _endAt.value = null
    }

    /** El temporizador ya sonó: se borra para que no aparezca como pendiente. */
    fun onFired() {
        prefs.edit().remove(KEY_END).apply()
        _endAt.value = null
    }

    /** Tras reiniciar el móvil hay que volver a programar el aviso. Devuelve si había uno pendiente. */
    fun restore(): Boolean {
        val end = prefs.getLong(KEY_END, 0L)
        if (end <= System.currentTimeMillis()) {
            // Si pasó mientras el móvil estaba apagado, ya no tiene sentido sonar.
            prefs.edit().remove(KEY_END).apply()
            _endAt.value = null
            return false
        }
        _endAt.value = end
        try {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(end, openApp()), fire())
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, fire())
        }
        return true
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Mismo aviso que usa una alarma normal (AlarmReceiver), con el identificador del temporizador. */
    private fun fire(): PendingIntent = PendingIntent.getBroadcast(
        context, (AlarmConstants.TIMER_ALARM_ID * 2).toInt(),
        Intent(context, AlarmReceiver::class.java)
            .setAction(AlarmConstants.ACTION_FIRE)
            .putExtra(AlarmConstants.EXTRA_ALARM_ID, AlarmConstants.TIMER_ALARM_ID)
            .putExtra(AlarmConstants.EXTRA_IS_SNOOZE, false),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val TAG = "TimerManager"
        private const val PREFS = "wakeagenda_timer"
        private const val KEY_END = "end_at"
        /** Nombre con el que aparece al sonar. */
        fun title(): String = com.wakeagenda.app.i18n.tr("Temporizador", "Timer", "Minuteur", "Timer", "Timer")
    }
}
