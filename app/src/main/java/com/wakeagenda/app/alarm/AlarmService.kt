package com.wakeagenda.app.alarm

import com.wakeagenda.app.R
import com.wakeagenda.app.i18n.tr
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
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
    @Inject lateinit var eventRepository: com.wakeagenda.app.domain.repository.EventRepository
    @Inject lateinit var scheduler: AlarmScheduler
    @Inject lateinit var radioPlayer: com.wakeagenda.app.morning.RadioPlayer

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private val soundPlayer by lazy { AlarmSoundPlayer(applicationContext, scope) }
    private var wakeLock: PowerManager.WakeLock? = null
    private var currentAlarmId: Long = -1L
    private var timeoutRunnable: Runnable? = null
    /** Comprueba, poco después de sonar, si la pantalla del reto llegó a abrirse (ver [startRinging]). */
    private var headsUpCheck: Runnable? = null
    /** El aviso principal va por el canal de prioridad alta aunque haya permiso de superposición. */
    private var forceHeadsUp = false
    /** Título del aviso de la alarma que suena (para volver a publicarlo). */
    private var currentLabel = ""
    private var startedAtMillis = 0L

    // Botón de encendido: si se pulsa mientras suena (la pantalla se apaga), la alarma se suspende.
    private val screenOffReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val sinceStart = android.os.SystemClock.elapsedRealtime() - startedAtMillis
            if (currentAlarmId >= 0 && sinceStart > 2_000) {
                snoozeOrGiveUp()
            }
        }
    }
    private var screenOffRegistered = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            AlarmConstants.ACTION_START -> {
                val id = intent.getLongExtra(AlarmConstants.EXTRA_ALARM_ID, -1L)
                startRinging(id, intent.getBooleanExtra(AlarmConstants.EXTRA_IS_SNOOZE, false))
            }
            AlarmConstants.ACTION_SNOOZE -> {
                // Solo se suspende una alarma que suena de verdad: una orden tardía no debe programar otro aviso.
                if (currentAlarmId >= 0) snoozeOrGiveUp()
            }
            AlarmConstants.ACTION_MUTE -> {
                timeoutRunnable?.let(handler::removeCallbacks)
                timeoutRunnable = null
                soundPlayer.stop()
                getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
            }
            AlarmConstants.ACTION_SILENCE -> {
                // Solo calla: la alarma sigue activa y conserva el plazo de 15 min por si el usuario se vuelve a dormir.
                soundPlayer.stop()
                getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
                RingingState.setMuted(true)
            }
            AlarmConstants.ACTION_DISMISSED -> {
                // Se descartó el aviso: la alarma se suspende 5 minutos (cuenta también para el tope de insistencia).
                if (currentAlarmId >= 0) snoozeOrGiveUp(AlarmConstants.DISMISS_SNOOZE_MINUTES)
            }
            AlarmConstants.ACTION_VOLUME_UP -> soundPlayer.adjustVolume(AlarmConstants.VOLUME_STEP)
            AlarmConstants.ACTION_VOLUME_DOWN -> soundPlayer.adjustVolume(-AlarmConstants.VOLUME_STEP)
            AlarmConstants.ACTION_STOP -> {
                RingLimit.clear(applicationContext)
                stopRinging()
            }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startRinging(alarmId: Long, isSnooze: Boolean = false) {
        // La alarma nueva toma el control: lo que quedara de la anterior (sonido, vibración, plazo de 15 min,
        // bloqueo de CPU) y la radio del resumen matutino se cierran antes de empezar.
        timeoutRunnable?.let(handler::removeCallbacks)
        timeoutRunnable = null
        headsUpCheck?.let(handler::removeCallbacks)
        headsUpCheck = null
        forceHeadsUp = false
        soundPlayer.stop()
        getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        radioPlayer.stop()
        getSystemService(android.app.NotificationManager::class.java).cancel(AlarmConstants.NOTIFICATION_ID_SNOOZED)
        getSystemService(android.app.NotificationManager::class.java).cancel(AlarmConstants.NOTIFICATION_ID_MISSED)
        RingLimit.onRingStarted(applicationContext, alarmId, isSnooze, System.currentTimeMillis())
        currentAlarmId = alarmId
        startedAtMillis = android.os.SystemClock.elapsedRealtime()
        if (!screenOffRegistered) {
            ContextCompat.registerReceiver(this, screenOffReceiver, android.content.IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
            screenOffRegistered = true
        }
        RingingState.set(alarmId)
        // El widget «Próxima alarma» pasa a «Sonando» (con el botón para ir a las preguntas, nunca para apagarla).
        com.wakeagenda.app.widget.WakeWidgets.refreshAll(this)
        currentLabel = if (AlarmConstants.isTimerAlarm(alarmId)) TimerManager.titleOf(this, alarmId) else ""
        // Primero el aviso del reloj y después el principal: si los dos salen flotando, el último que llega (el naranja
        // de WakeAgenda) es el que se queda arriba, en vez del del reloj.
        postWatchNotification(alarmId, label = currentLabel)
        startForeground(
            AlarmConstants.NOTIFICATION_ID_RING,
            buildNotification(alarmId, label = currentLabel),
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
            // Un evento con «Recordatorio con alarma» no tiene fila de alarma: suena con los ajustes por defecto y su título.
            val isEvent = AlarmConstants.isEventAlarm(alarmId)
            val isTimer = AlarmConstants.isTimerAlarm(alarmId)
            val alarm = if (isEvent || isTimer) null else withContext(Dispatchers.IO) { repository.getAlarm(alarmId) }
            val label = if (isTimer) TimerManager.titleOf(this@AlarmService, alarmId) else if (isEvent) {
                withContext(Dispatchers.IO) { eventRepository.getEvent(AlarmConstants.eventIdOf(alarmId))?.title.orEmpty() }
            } else alarm?.label.orEmpty()
            // Si mientras se cargaba la alarma ya se suspendió o paró, no se vuelve a publicar el aviso ni a sonar.
            if (currentAlarmId != alarmId) return@launch
            if (alarm != null || isEvent || isTimer) {
                currentLabel = label
                postWatchNotification(alarmId, label)
                getSystemService(android.app.NotificationManager::class.java)
                    .notify(AlarmConstants.NOTIFICATION_ID_RING, buildNotification(alarmId, label))
            }
            // Si el usuario ya pulsó el altavoz mientras se cargaba la alarma, no debe empezar a sonar después.
            if (!RingingState.muted.value) {
                playSound(alarm)
                vibrate(alarm?.vibrate ?: true)
            }
        }

        // Con «Mostrar sobre otras apps» el aviso naranja va por el canal discreto porque la pantalla del reto se abre
        // sola. Si al poco no se ha abierto (el sistema o la capa del fabricante lo impiden, p. ej. con el móvil en uso),
        // se vuelve a publicar por el canal de prioridad alta para que salga flotando el aviso de WakeAgenda.
        headsUpCheck = Runnable {
            headsUpCheck = null
            if (currentAlarmId == alarmId && !forceHeadsUp && !AlarmActivity.visible &&
                android.provider.Settings.canDrawOverlays(this)
            ) {
                forceHeadsUp = true
                getSystemService(android.app.NotificationManager::class.java)
                    .notify(AlarmConstants.NOTIFICATION_ID_RING, buildNotification(alarmId, currentLabel))
            }
        }.also { handler.postDelayed(it, AlarmConstants.HEADS_UP_CHECK_MILLIS) }

        // Si nadie interactúa, suspendemos para que vuelva a sonar en 3 minutos.
        timeoutRunnable = Runnable {
            if (currentAlarmId >= 0) snoozeOrGiveUp() else stopRinging()
        }.also { handler.postDelayed(it, AlarmConstants.MAX_RING_MILLIS) }
    }

    /** Aviso normal (no «en curso») para que Wear OS lo muestre y vibre en el reloj vinculado, si el usuario lo deja activado. */
    private fun postWatchNotification(alarmId: Long, label: String) {
        val enabled = getSharedPreferences("wakeagenda_prefs", MODE_PRIVATE).getBoolean("watch_alerts", true)
        if (!enabled) return
        val open = PendingIntent.getActivity(
            this, alarmId.toInt(),
            Intent(this, AlarmActivity::class.java)
                .putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, AlarmConstants.CHANNEL_ALARMS_WATCH)
            .setSmallIcon(R.drawable.ic_stat_wakeagenda)
            .setContentTitle(label.ifBlank { tr("Alarma", "Alarm", "Alarme", "Wecker", "Sveglia", "アラーム") })
            .setContentText(tr(
                "Suena la alarma: responde en el móvil para apagarla",
                "Your alarm is ringing: answer on your phone to turn it off",
                "Ton alarme sonne : réponds sur le téléphone pour l’éteindre",
                "Dein Wecker klingelt: Beantworte die Fragen am Handy, um ihn auszuschalten",
                "La sveglia suona: rispondi sul telefono per spegnerla",
                "アラームが鳴っています。スマホで答えて止めてください",
            ))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setLocalOnly(false)
            .extend(NotificationCompat.WearableExtender().setBridgeTag("wakeagenda_alarm"))
            .build()
        getSystemService(android.app.NotificationManager::class.java).notify(AlarmConstants.NOTIFICATION_ID_WATCH, notification)
    }

    private fun buildNotification(alarmId: Long, label: String): Notification {
        val isTimer = AlarmConstants.isTimerAlarm(alarmId)
        val fullScreen = PendingIntent.getActivity(
            this, alarmId.toInt(),
            Intent(this, AlarmActivity::class.java)
                .putExtra(AlarmConstants.EXTRA_ALARM_ID, alarmId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // Con «Mostrar sobre otras apps» la pantalla del reto se abre sola: el aviso va por un canal discreto
        // para que no salga la ventana flotante encima de la hora. Sin ese permiso se usa el de máxima prioridad.
        // Si la pantalla del reto no llegó a abrirse ([forceHeadsUp]), también con el permiso va por el canal alto.
        val overlay = android.provider.Settings.canDrawOverlays(this) && !forceHeadsUp
        return NotificationCompat.Builder(this, if (overlay) AlarmConstants.CHANNEL_ALARMS_QUIET else AlarmConstants.CHANNEL_ALARMS)
            .setSmallIcon(R.drawable.ic_stat_wakeagenda)
            .setContentTitle(label.ifBlank { tr("Alarma", "Alarm", "Alarme", "Wecker", "Sveglia", "アラーム") })
            .setContentText(tr(
                "Toca para responder y apagarla",
                "Tap to answer and turn it off",
                "Touche pour répondre et l’éteindre",
                "Tippe, um zu antworten und ihn auszuschalten",
                "Tocca per rispondere e spegnerla",
                "タップして答え、アラームを止める",
            ))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(if (overlay) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            // Si el usuario descarta el aviso (lo desliza fuera), la alarma se suspende 5 minutos.
            .setDeleteIntent(
                PendingIntent.getService(
                    this, 0,
                    Intent(this, AlarmService::class.java).setAction(AlarmConstants.ACTION_DISMISSED),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .setContentIntent(fullScreen)
            .setFullScreenIntent(fullScreen, true)
            .let { builder ->
                if (isTimer) builder.addAction(
                    0, tr("Parar", "Stop", "Arrêter", "Stopp", "Ferma", "停止"),
                    PendingIntent.getService(
                        this, 2, Intent(this, AlarmService::class.java).setAction(AlarmConstants.ACTION_STOP),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                ) else builder
            }
            .let { builder ->
                val title = label.ifBlank { tr("Alarma", "Alarm", "Alarme", "Wecker", "Sveglia", "アラーム") }
                CustomNotificationViews.apply(
                    builder, this, CustomNotificationViews.Look.ALARM,
                    title = if (isTimer) "⏱️ $title" else "⏰ $title",
                    text = if (isTimer) tr(
                        "Tu temporizador ha terminado",
                        "Your timer has finished",
                        "Ton minuteur est terminé",
                        "Dein Timer ist abgelaufen",
                        "Il tuo timer è terminato",
                        "タイマーが終了しました",
                    ) else tr(
                        "¡Hora de despertar! Responde 3 preguntas",
                        "Time to wake up! Answer 3 questions",
                        "C’est l’heure ! Réponds à 3 questions",
                        "Aufstehen! Beantworte 3 Fragen",
                        "È ora di svegliarsi! Rispondi a 3 domande",
                        "起きる時間です！3 つの質問に答えてください",
                    ),
                    pill = if (isTimer) tr("Parar", "Stop", "Arrêter", "Stopp", "Ferma", "停止") else tr("Responder", "Answer", "Répondre", "Antworten", "Rispondi", "答える"),
                    detail = if (isTimer) tr(
                        "Toca para pararlo.",
                        "Tap to stop it.",
                        "Touche pour l’arrêter.",
                        "Tippe, um ihn zu stoppen.",
                        "Tocca per fermarlo.",
                        "タップして止める。",
                    ) else tr(
                        "La alarma no se apaga con un botón: toca para responder y apagarla.",
                        "The alarm doesn’t turn off with a button: tap to answer and switch it off.",
                        "L’alarme ne s’éteint pas avec un bouton : touche pour répondre et l’éteindre.",
                        "Der Wecker lässt sich nicht per Knopf ausschalten: Tippe, um zu antworten und ihn auszuschalten.",
                        "La sveglia non si spegne con un pulsante: tocca per rispondere e spegnerla.",
                        "このアラームはボタンでは止まりません。タップして質問に答えると止まります。",
                    ),
                    chronometerBase = startedAtMillis,
                )
            }
            .build()
    }

    private fun playSound(alarm: Alarm?) {
        val uri: Uri? = alarm?.soundUri?.toUri()
        val volume = (alarm?.volume ?: 0.8f).coerceIn(AlarmSoundPlayer.MIN_VOLUME, 1f)
        val ramp = if (alarm?.gradualVolume != false) AlarmSoundPlayer.ALARM_RAMP_MILLIS else 0L
        soundPlayer.start(uri, volume, ramp)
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

    /**
     * Suspende la alarma (vuelve a sonar tras la suspensión) salvo que ya haya pasado el tope de insistencia: entonces
     * se rinde, deja un aviso de «alarma sin apagar» y no vuelve a sonar.
     */
    private fun snoozeOrGiveUp(minutes: Int = SnoozePrefs.get(applicationContext)) {
        val id = currentAlarmId
        // El temporizador no se suspende ni vuelve a sonar: si nadie lo para, se calla.
        if (AlarmConstants.isTimerAlarm(id)) {
            RingLimit.clear(applicationContext)
            stopRinging()
            return
        }
        val snooze = minutes
        val start = RingLimit.episodeStart(applicationContext, id)
        if (id >= 0 && RingLimit.shouldGiveUp(start, System.currentTimeMillis(), snooze, RingLimit.maxMinutes(applicationContext))) {
            RingLimit.clear(applicationContext)
            postMissedNotification(start)
        } else if (id >= 0) {
            scheduler.scheduleSnooze(id, snooze)
        }
        stopRinging()
    }

    /** «Alarma sin apagar»: aviso silencioso, con el diseño naranja de los avisos de la alarma, que queda hasta que el usuario lo descarta. */
    private fun postMissedNotification(sinceMillis: Long) {
        val time = java.time.Instant.ofEpochMilli(sinceMillis).atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, com.wakeagenda.app.MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val title = tr("Alarma sin apagar", "Alarm not turned off", "Alarme non éteinte", "Wecker nicht ausgeschaltet", "Sveglia non spenta", "アラームは止められませんでした")
        val text = tr(
            "Sonó a las $time y se detuvo sola",
            "It rang at $time and stopped by itself",
            "Elle a sonné à $time et s’est arrêtée seule",
            "Er klingelte um $time und hörte von selbst auf",
            "Ha suonato alle $time e si è fermata da sola",
            "${time} に鳴り、自動で止まりました",
        )
        val notification = NotificationCompat.Builder(this, AlarmConstants.CHANNEL_ALARMS_QUIET)
            .setSmallIcon(R.drawable.ic_stat_wakeagenda)
            .setContentTitle(title)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(open)
            .let { builder ->
                CustomNotificationViews.apply(
                    builder, this, CustomNotificationViews.Look.ALARM,
                    title = "🔕 $title",
                    text = text,
                    pill = time,
                    detail = tr(
                        "Nadie respondió a las preguntas y dejó de sonar al llegar al tope de insistencia. No volverá a sonar hasta su próxima vez.",
                        "Nobody answered the questions and it stopped at the ringing limit. It won’t ring again until its next time.",
                        "Personne n’a répondu aux questions et elle s’est arrêtée à la limite d’insistance. Elle ne sonnera plus avant la prochaine fois.",
                        "Niemand hat die Fragen beantwortet, und er hörte an der Klingelgrenze auf. Er klingelt erst beim nächsten Mal wieder.",
                        "Nessuno ha risposto alle domande e si è fermata al limite di insistenza. Non suonerà più fino alla prossima volta.",
                        "誰も質問に答えなかったため、鳴動時間の上限で止まりました。次の設定時刻まで鳴りません。",
                    ),
                )
            }
            .build()
        getSystemService(android.app.NotificationManager::class.java).notify(AlarmConstants.NOTIFICATION_ID_MISSED, notification)
    }

    private fun stopRinging() {
        if (screenOffRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            screenOffRegistered = false
        }
        timeoutRunnable?.let(handler::removeCallbacks)
        timeoutRunnable = null
        headsUpCheck?.let(handler::removeCallbacks)
        headsUpCheck = null
        forceHeadsUp = false
        soundPlayer.stop()
        getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        currentAlarmId = -1L
        RingingState.set(null)
        com.wakeagenda.app.widget.WakeWidgets.refreshAll(this)
        getSystemService(android.app.NotificationManager::class.java).cancel(AlarmConstants.NOTIFICATION_ID_WATCH)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (soundPlayer.isPlaying) stopRinging()
        scope.cancel()
        super.onDestroy()
    }
}
