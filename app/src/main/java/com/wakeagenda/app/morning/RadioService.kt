package com.wakeagenda.app.morning

import com.wakeagenda.app.i18n.tr
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Mantiene la radio sonando con el móvil bloqueado o con otra app delante: es un servicio en primer
 * plano (tipo «reproducción de medios») con una notificación y un botón para parar. El reproductor
 * sigue siendo [RadioPlayer]; este servicio solo evita que Android cierre la app mientras suena
 * y desaparece solo cuando la radio se para.
 */
@AndroidEntryPoint
class RadioService : Service() {
    @Inject lateinit var radioPlayer: RadioPlayer

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            radioPlayer.stop()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        // Hay que llamar a startForeground enseguida tras startForegroundService (Android da unos 5 s).
        val state = radioPlayer.state.value
        startForeground(NOTIFICATION_ID, buildNotification(state), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        if (watching?.isActive != true) {
            watching = scope.launch {
                kotlinx.coroutines.flow.combine(radioPlayer.state, radioPlayer.sleepAt) { s, _ -> s }.collect { s ->
                    when (s.status) {
                        RadioStatus.Idle, RadioStatus.Stopped, RadioStatus.Error -> {
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            stopSelf()
                        }
                        else -> getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(s))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun buildNotification(state: RadioState): Notification {
        ensureChannel(this)
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, RadioService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_RADIO)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(state.station ?: "Radio")
            .setContentText(sleepText() ?: if (state.status == RadioStatus.Loading) tr(
                "Conectando…",
                "Connecting…",
                "Connexion…",
                "Verbinde …",
                "Connessione…",
            ) else tr(
                "Sonando",
                "Playing",
                "En lecture",
                "Läuft",
                "In riproduzione",
            ))
            .setContentIntent(open)
            .addAction(android.R.drawable.ic_media_pause, tr("Parar", "Stop", "Arrêter", "Stopp", "Ferma"), stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    /** «Se apaga a las 23:45» si hay temporizador para dormir. */
    private fun sleepText(): String? {
        val at = radioPlayer.sleepAt.value
        if (at <= 0L) return null
        val time = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
        val hm = "%02d:%02d".format(time.hour, time.minute)
        return tr("Se apaga a las $hm", "Turns off at $hm", "S’éteint à $hm", "Schaltet sich um $hm aus", "Si spegne alle $hm")
    }

    companion object {
        private const val CHANNEL_RADIO = "wakeagenda_radio"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_STOP = "com.wakeagenda.app.action.STOP_RADIO"

        /** Arranca el servicio. Si Android no lo permite en ese momento, la radio sigue sonando como antes. */
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, RadioService::class.java)) }
        }

        private fun ensureChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_RADIO) != null) return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_RADIO, "Radio", NotificationManager.IMPORTANCE_LOW).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                },
            )
        }
    }
}
