package com.wakeagenda.app.alarm

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.scheduling.AlarmScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Servicio en primer plano que reproduce el sonido y la vibración de la alarma
 * y lanza la pantalla de reto a pantalla completa.
 */
@AndroidEntryPoint
class AlarmService : Service() {

    @Inject lateinit var repository: AlarmRepository
    @Inject lateinit var scheduler: AlarmScheduler

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var currentAlarmId: Long = -1L
    private var timeoutRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            AlarmConstants.ACTION_START -> {
                val id = intent.getLongExtra(AlarmConstants.EXTRA_ALARM_ID, -1L)
                startRinging(id)
            }
            AlarmConstants.ACTION_SNOOZE -> {
                val id = intent.getLongExtra(AlarmConstants.EXTRA_ALARM_ID, currentAlarmId)
                if (id >= 0) scheduler.scheduleSnooze(id, AlarmConstants.SNOOZE_MINUTES)
                stopRinging()
            }
            AlarmConstants.ACTION_STOP -> stopRinging()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startRinging(alarmId: Long) {
        currentAlarmId = alarmId
        RingingState.set(alarmId)
        startForeground(
            AlarmConstants.NOTIFICATION_ID_RING,
            buildNotification(alarmId, label = ""),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
        acquireWakeLock()

        // Con «Mostrar sobre otras apps» la pantalla del reto se abre ya, aunque la app esté cerrada.
        if (android.provider.Settings.canDrawOverlays(this)) {
            runCatching {
                startActivity(
                    Intent(this, AlarmActivity::class.java)
                        .putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                )
            }
        }

        scope.launch {
            val alarm = withContext(Dispatchers.IO) { repository.getAlarm(alarmId) }
            if (alarm != null) {
                getSystemService(android.app.NotificationManager::class.java)
                    .notify(AlarmConstants.NOTIFICATION_ID_RING, buildNotification(alarmId, alarm.label))
            }
            playSound(alarm)
            vibrate(alarm?.vibrate ?: true)
        }

        // Si nadie interactúa, suspendemos para que vuelva a sonar en 3 minutos.
        timeoutRunnable = Runnable {
            if (currentAlarmId >= 0) scheduler.scheduleSnooze(currentAlarmId, AlarmConstants.SNOOZE_MINUTES)
            stopRinging()
        }.also { handler.postDelayed(it, AlarmConstants.MAX_RING_MILLIS) }
    }

    private fun buildNotification(alarmId: Long, label: String): Notification {
        val fullScreen = PendingIntent.getActivity(
            this, alarmId.toInt(),
            Intent(this, AlarmActivity::class.java)
                .putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, AlarmConstants.CHANNEL_ALARMS)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(label.ifBlank { "Alarma" })
            .setContentText("Toca para responder y apagarla")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setContentIntent(fullScreen)
            .setFullScreenIntent(fullScreen, true)
            .build()
    }

    private suspend fun playSound(alarm: Alarm?) {
        val uri: Uri = alarm?.soundUri?.toUri()
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val volume = (alarm?.volume ?: 0.8f).coerceIn(0.05f, 1f)
        withContext(Dispatchers.IO) {
            runCatching {
                MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    setDataSource(this@AlarmService, uri)
                    isLooping = true
                    setVolume(volume, volume)
                    prepare()
                }
            }.onSuccess { mp ->
                player = mp
                mp.start()
            }
        }
    }

    private fun vibrate(enabled: Boolean) {
        if (!enabled) return
        val vibrator = getSystemService(VibratorManager::class.java).defaultVibrator
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0))
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "WakeAgenda:ring")
            .apply { acquire(AlarmConstants.MAX_RING_MILLIS + 60_000L) }
    }

    private fun stopRinging() {
        timeoutRunnable?.let(handler::removeCallbacks)
        timeoutRunnable = null
        runCatching { player?.stop() }
        player?.release()
        player = null
        getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        RingingState.set(null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        if (player != null) stopRinging()
        super.onDestroy()
    }
}
