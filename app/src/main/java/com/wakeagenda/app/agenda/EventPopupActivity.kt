package com.wakeagenda.app.agenda

import android.app.NotificationManager
import android.content.Intent
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.MainActivity
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.ui.agenda.EventPopupScreen
import com.wakeagenda.app.ui.theme.SyncSystemBars
import com.wakeagenda.app.ui.theme.WakeAgendaTheme
import com.wakeagenda.app.ui.theme.isDark
import com.wakeagenda.app.domain.model.atOccurrence
import com.wakeagenda.app.i18n.LanguageManager
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EventPopupViewModel @Inject constructor(
    private val repository: EventRepository,
) : ViewModel() {
    private val _event = MutableStateFlow<Event?>(null)
    val event: StateFlow<Event?> = _event.asStateFlow()

    fun load(id: Long, occurrenceMillis: Long = 0L) {
        viewModelScope.launch { _event.value = if (id >= 0) repository.getEvent(id)?.atOccurrence(occurrenceMillis) else null }
    }
}

/**
 * Tiempo sin tocar la ventana durante el que se fuerza la pantalla encendida. Después la pantalla se apaga con el
 * tiempo de espera normal del móvil, pero la ventana sigue abierta y vuelve a verse al encender la pantalla.
 */
private const val KEEP_SCREEN_ON_MILLIS = 30_000L

/** Ventana emergente a pantalla completa que avisa de un evento, incluso con el móvil bloqueado. */
@AndroidEntryPoint
class EventPopupActivity : ComponentActivity() {

    private val viewModel: EventPopupViewModel by viewModels()
    @Inject lateinit var userPrefs: com.wakeagenda.app.data.prefs.UserPrefs

    private val screenHandler = Handler(Looper.getMainLooper())
    private val releaseScreen = Runnable { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge()
        viewModel.load(eventIdFrom(intent), occurrenceFrom(intent))

        setContent {
            val mode by userPrefs.themeMode.collectAsStateWithLifecycle()
            val dark = mode.isDark()
            SyncSystemBars(dark)
            WakeAgendaTheme(darkTheme = dark, themeMode = mode) {
                val event by viewModel.event.collectAsStateWithLifecycle()
                EventPopupScreen(
                    event = event,
                    onDismiss = { dismiss() },
                    onOpen = {
                        startActivity(openEventIntent(this, eventIdFrom(intent), occurrenceFrom(intent)))
                        dismiss()
                    },
                    onSnooze = {
                        startActivity(snoozeIntent(this, eventIdFrom(intent), occurrenceFrom(intent)))
                        finish()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.load(eventIdFrom(intent), occurrenceFrom(intent))
    }

    /** Cada vez que la ventana se ve (al saltar el aviso o al volver a encender la pantalla) se mantiene 30 s encendida. */
    override fun onResume() {
        super.onResume()
        keepScreenOn()
    }

    /** Cualquier toque reinicia la cuenta atrás para que la pantalla no se apague mientras se usa. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        keepScreenOn()
    }

    override fun onStop() {
        screenHandler.removeCallbacks(releaseScreen)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        super.onStop()
    }

    /**
     * Mantiene la pantalla encendida [KEEP_SCREEN_ON_MILLIS] y luego deja que se apague con normalidad. La ventana no
     * se cierra: con showWhenLocked vuelve a aparecer sobre el bloqueo al pulsar el botón de encendido.
     */
    private fun keepScreenOn() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        screenHandler.removeCallbacks(releaseScreen)
        screenHandler.postDelayed(releaseScreen, KEEP_SCREEN_ON_MILLIS)
    }

    private fun eventIdFrom(intent: Intent) = intent.getLongExtra(EXTRA_EVENT_ID, -1L)

    private fun occurrenceFrom(intent: Intent) = intent.getLongExtra(EXTRA_OCCURRENCE_MILLIS, 0L)

    private fun dismiss() {
        getSystemService(NotificationManager::class.java).cancel(eventNotificationId(eventIdFrom(intent)))
        finish()
    }
}
