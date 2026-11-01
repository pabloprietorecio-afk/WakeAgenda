package com.wakeagenda.app.alarm

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.wakeagenda.app.MainActivity
import com.wakeagenda.app.R
import com.wakeagenda.app.i18n.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Hace sonar el fin del temporizador: sonido de alarma del sistema y vibración hasta que el usuario pulse «Parar»
 * (o pasen [TimerManager.MAX_RING_MILLIS]). Es independiente de las alarmas: no hay reto de preguntas ni suspensión.
 */
class TimerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private val sound by lazy { AlarmSoundPlayer(applicationContext, scope) }
    private var wakeLock: PowerManager.WakeLock? = null
    private var stopper: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            TimerManager.ACTION_FIRE -> ring()
            else -> finish()
        }
        return START_NOT_STICKY
    }

    private fun ring() {
        startForeground(TimerManager.NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WakeAgenda:timer")
            .apply { acquire(TimerManager.MAX_RING_MILLIS + 5_000L) }
        sound.start(null, 0.9f, 0L)
        getSystemService(VibratorManager::class.java).defaultVibrator
            .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0))
        stopper?.let(handler::removeCallbacks)
        stopper = Runnable { finish() }.also { handler.postDelayed(it, TimerManager.MAX_RING_MILLIS) }
    }

    private fun notification(): android.app.Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, TimerService::class.java).setAction(TimerManager.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopText = tr("Parar", "Stop", "Arrêter", "Stopp", "Ferma")
        return NotificationCompat.Builder(this, AlarmConstants.CHANNEL_ALARMS)
            .setSmallIcon(R.drawable.ic_stat_wakeagenda)
            .setContentTitle(tr("⏱️ Temporizador", "⏱️ Timer", "⏱️ Minuteur", "⏱️ Timer", "⏱️ Timer"))
            .setContentText(tr("¡Se acabó el tiempo!", "Time’s up!", "Le temps est écoulé !", "Die Zeit ist um!", "Il tempo è scaduto!"))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .addAction(0, stopText, stop)
            .build()
    }

    private fun finish() {
        stopper?.let(handler::removeCallbacks)
        stopper = null
        sound.stop()
        getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        sound.stop()
        scope.cancel()
        super.onDestroy()
    }
}
