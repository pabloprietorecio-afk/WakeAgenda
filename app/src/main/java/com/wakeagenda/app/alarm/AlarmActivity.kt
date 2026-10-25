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
        enableEdgeToEdge()

        // Sin salida con el botón/gesto atrás: hay que completar el reto o suspender.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })

        lastAlarmId = alarmIdFrom(intent)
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
                if (state.briefing) {
                    val brief by briefViewModel.state.collectAsStateWithLifecycle()
                    LaunchedEffect(Unit) { briefViewModel.start(lastAlarmId) }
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
                            // Primero se marca el resumen, así al callarse la alarma la pantalla no se cierra.
                            viewModel.startBriefing()
                            sendToService(AlarmConstants.ACTION_STOP)
                        },
                    )
                }
            }
        }
    }

    /** Botones de volumen (o auriculares): suspenden la alarma mientras suena el reto, sin apagarla. */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        val isHardwareButton = keyCode in setOf(
            android.view.KeyEvent.KEYCODE_VOLUME_UP,
            android.view.KeyEvent.KEYCODE_VOLUME_DOWN,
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
        lastAlarmId = alarmIdFrom(intent)
        // Idempotente: tocar el aviso de la misma alarma no borra el progreso. Si es otra alarma, el cambio de
        // sesión (ver AlarmRingViewModel) ya descarta el reto o el resumen anteriores.
        viewModel.load(lastAlarmId)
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
}
