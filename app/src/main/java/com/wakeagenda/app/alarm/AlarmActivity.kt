package com.wakeagenda.app.alarm

import android.content.Intent
import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.wakeagenda.app.morning.MorningBriefViewModel
import com.wakeagenda.app.ui.alarmring.AlarmRingScreen
import com.wakeagenda.app.ui.alarmring.MorningBriefScreen
import com.wakeagenda.app.ui.theme.SyncSystemBars
import com.wakeagenda.app.ui.theme.WakeAgendaTheme
import com.wakeagenda.app.ui.theme.isDark
import com.wakeagenda.app.i18n.LanguageManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pantalla a pantalla completa que bloquea el apagado hasta responder las 3 preguntas. */
@AndroidEntryPoint
class AlarmActivity : ComponentActivity() {

    private val viewModel: AlarmRingViewModel by viewModels()
    private val briefViewModel: MorningBriefViewModel by viewModels()
    @javax.inject.Inject lateinit var userPrefs: com.wakeagenda.app.data.prefs.UserPrefs
    private var sawRinging = false
    /** Última alarma conocida: la que suena ahora o, durante el resumen, la que se acaba de apagar. */
    private var lastAlarmId = -1L

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        com.wakeagenda.app.ScreenRotation.follow(this)
        enableEdgeToEdge()

        // Sin salida con el botón/gesto atrás: hay que completar el reto o suspender.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        lastAlarmId = alarmIdFrom(intent)
        RingingState.setScreenAlarm(lastAlarmId)
        viewModel.load(lastAlarmId)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                RingingState.alarmId.collect { id ->
                    if (id != null) {
                        sawRinging = true
                        // Puede ser una alarma nueva que ha tomado el control: los botones deben ir a ella.
                        lastAlarmId = id
                    } else if (sawRinging && !viewModel.state.value.briefing) finish()
                }
            }
        }
        // Si se abre sin alarma sonando (p. ej. desde una notificación antigua), se cierra.
        lifecycleScope.launch {
            delay(3_000)
            if (!sawRinging) finish()
        }

        setContent {
            val mode by userPrefs.themeMode.collectAsStateWithLifecycle()
            val dark = mode.isDark()
            SyncSystemBars(dark)
            WakeAgendaTheme(darkTheme = dark, themeMode = mode) {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val ringingId by RingingState.alarmId.collectAsStateWithLifecycle()
                if (AlarmConstants.isTimerAlarm(ringingId ?: lastAlarmId) && !state.briefing) {
                    // Temporizador: sin preguntas, un solo toque en STOP lo apaga.
                    val timerId = ringingId ?: lastAlarmId
                    val timerLabel = remember(timerId) {
                        TimerManager.titleOf(this@AlarmActivity, timerId).takeIf { it != TimerManager.title() }.orEmpty()
                    }
                    com.wakeagenda.app.ui.alarmring.TimerRingScreen(
                        onStop = {
                            sendToService(AlarmConstants.ACTION_STOP)
                            finish()
                        },
                        label = timerLabel,
                    )
                } else if (state.briefing) {
                    val brief by briefViewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) {
                        // Con el resumen en pantalla, los botones físicos de volumen controlan el volumen multimedia (la voz y la radio).
                        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
                        briefViewModel.start(lastAlarmId)
                    }
                    val briefTv by briefViewModel.tvChannels.collectAsStateWithLifecycle()
                    val briefPremium by briefViewModel.isPremium.collectAsStateWithLifecycle()
                    val briefRadio by briefViewModel.radioState.collectAsStateWithLifecycle()
                    val briefVoiceOn by briefViewModel.voiceOn.collectAsStateWithLifecycle()
                    val briefFavoriteTv by briefViewModel.favoriteTv.collectAsStateWithLifecycle()
                    val briefFavoriteRadio by briefViewModel.favoriteRadio.collectAsStateWithLifecycle()
                    MorningBriefScreen(
                        voiceOn = briefVoiceOn,
                        onStopVoice = briefViewModel::stopVoice,
                        state = brief,
                        onNews = briefViewModel::answerNews,
                        onClose = { finish() },
                        radioStations = briefViewModel.radioStations,
                        radioState = briefRadio,
                        onPlayRadio = briefViewModel::playRadio,
                        onStopRadio = briefViewModel::stopRadio,
                        onRestartRadio = briefViewModel::restartRadio,
                        tvChannels = briefTv,
                        onLoadTv = briefViewModel::loadTvChannels,
                        onWatchTv = briefViewModel::onWatchTv,
                        favoriteTv = briefFavoriteTv,
                        onToggleFavoriteTv = briefViewModel::toggleFavoriteTv,
                        favoriteRadio = briefFavoriteRadio,
                        onToggleFavoriteRadio = briefViewModel::toggleFavoriteRadio,
                        isPremium = briefPremium,
                        onGoPremium = {
                            // Abre la app (desde ahí: Más → Premium) y cierra la pantalla de la alarma.
                            packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
                            finish()
                        },
                    )
                } else {
                    val muted by RingingState.muted.collectAsStateWithLifecycle()
                    var snoozeMinutes by remember { mutableIntStateOf(SnoozePrefs.get(this@AlarmActivity)) }
                    AlarmRingScreen(
                        state = state,
                        snoozeMinutes = snoozeMinutes,
                        onSnoozeMinutesChange = {
                            snoozeMinutes = SnoozePrefs.clamp(it)
                            SnoozePrefs.set(this@AlarmActivity, snoozeMinutes)
                        },
                        muted = muted,
                        onSilence = { sendToService(AlarmConstants.ACTION_SILENCE) },
                        onAnswer = viewModel::onAnswer,
                        onSnooze = { sendToService(AlarmConstants.ACTION_SNOOZE) },
                        onBlastStart = { sendToService(AlarmConstants.ACTION_MUTE) },
                        onStop = { sendToService(AlarmConstants.ACTION_STOP) },
                        onDone = {
                            if ((RingingState.alarmId.value ?: lastAlarmId).let { AlarmConstants.isEventAlarm(it) || AlarmConstants.isTimerAlarm(it) }) {
                                // Recordatorio con alarma o temporizador: se apaga sin el resumen de tiempo y noticias.
                                sendToService(AlarmConstants.ACTION_STOP)
                                finish()
                            } else {
                                // Primero se marca el resumen, así al callarse la alarma la pantalla no se cierra.
                                viewModel.startBriefing()
                                sendToService(AlarmConstants.ACTION_STOP)
                            }
                        },
                    )
                }
            }
        }
    }

    /**
     * Botones de volumen: suben o bajan el sonido de la alarma mientras suena el reto. Los de auriculares o cámara
     * suspenden la alarma sin apagarla (el botón de bloqueo también, desde el servicio).
     */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if ((keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) &&
            RingingState.alarmId.value != null && !viewModel.state.value.briefing
        ) {
            sendToService(if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) AlarmConstants.ACTION_VOLUME_UP else AlarmConstants.ACTION_VOLUME_DOWN)
            return true
        }
        val isHardwareButton = keyCode in setOf(
            android.view.KeyEvent.KEYCODE_VOLUME_MUTE,
            android.view.KeyEvent.KEYCODE_HEADSETHOOK,
            android.view.KeyEvent.KEYCODE_CAMERA,
        )
        if (isHardwareButton && RingingState.alarmId.value != null && !viewModel.state.value.briefing) {
            if (event.repeatCount == 0) sendToService(AlarmConstants.ACTION_SNOOZE)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Si solo se trae la pantalla al frente (sin alarma indicada) se conserva la que ya estaba.
        if (intent.hasExtra(AlarmConstants.EXTRA_ALARM_ID)) lastAlarmId = alarmIdFrom(intent)
        RingingState.setScreenAlarm(lastAlarmId)
        // Idempotente: tocar el aviso de la misma alarma no borra el progreso. Si es otra alarma, el cambio de
        // sesión (ver AlarmRingViewModel) ya descarta el reto o el resumen anteriores.
        viewModel.load(lastAlarmId)
    }

    private var resumedAt = 0L

    override fun onStart() {
        super.onStart()
        visible = true
    }

    override fun onResume() {
        super.onResume()
        resumedAt = android.os.SystemClock.elapsedRealtime()
    }

    /**
     * Si la alarma suena y la pantalla deja de verse con el móvil encendido (el usuario pulsa inicio, abre las apps
     * recientes o cambia de app), se suspende 3 minutos y vuelve a sonar: no se esquiva el reto minimizándolo.
     * Con la pantalla apagada (botón de bloqueo) ya lo hace el servicio, y durante el resumen de la mañana no aplica.
     * Se mide al dejar de verse (no con «onUserLeaveHint») porque ese aviso también salta cuando otra pantalla de
     * la propia alarma se abre encima, y suspendería la alarma nada más sonar.
     */
    override fun onStop() {
        super.onStop()
        visible = false
        if (isFinishing || isChangingConfigurations) return
        if (RingingState.alarmId.value == null || viewModel.state.value.briefing) return
        val interactive = (getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager).isInteractive
        val shownFor = android.os.SystemClock.elapsedRealtime() - resumedAt
        if (!interactive || resumedAt == 0L || shownFor < MIN_SHOWN_MILLIS) return
        resumedAt = 0L
        sendToService(AlarmConstants.ACTION_SNOOZE)
        finish()
    }

    override fun onDestroy() {
        RingingState.setScreenAlarm(null)
        super.onDestroy()
    }

    private fun alarmIdFrom(intent: Intent): Long =
        intent.getLongExtra(AlarmConstants.EXTRA_ALARM_ID, -1L)

    private fun sendToService(action: String) {
        startService(
            Intent(this, AlarmService::class.java)
                .setAction(action)
                .putExtra(AlarmConstants.EXTRA_ALARM_ID, RingingState.alarmId.value ?: lastAlarmId),
        )
    }

    companion object {
        /** Menos que esto en pantalla no cuenta como «salir» (arranques y bloqueos que parpadean al encender). */
        private const val MIN_SHOWN_MILLIS = 1_500L

        /** La pantalla del reto está a la vista (el servicio lo mira para decidir si saca flotando el aviso). */
        @Volatile
        var visible = false
            private set
    }
}
