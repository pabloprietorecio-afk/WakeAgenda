package com.wakeagenda.app.agenda

import android.app.NotificationManager
import android.content.Intent
import android.content.Context
import android.os.Bundle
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

/** Ventana emergente a pantalla completa que avisa de un evento, incluso con el móvil bloqueado. */
@AndroidEntryPoint
class EventPopupActivity : ComponentActivity() {

    private val viewModel: EventPopupViewModel by viewModels()
    @Inject lateinit var userPrefs: com.wakeagenda.app.data.prefs.UserPrefs

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
                        sendBroadcast(
                            Intent(this, EventSnoozeReceiver::class.java)
                                .setAction(ACTION_EVENT_SNOOZE)
                                .putExtra(EXTRA_EVENT_ID, eventIdFrom(intent))
                                .putExtra(EXTRA_OCCURRENCE_MILLIS, occurrenceFrom(intent)),
                        )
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

    private fun eventIdFrom(intent: Intent) = intent.getLongExtra(EXTRA_EVENT_ID, -1L)

    private fun occurrenceFrom(intent: Intent) = intent.getLongExtra(EXTRA_OCCURRENCE_MILLIS, 0L)

    private fun dismiss() {
        getSystemService(NotificationManager::class.java).cancel(eventNotificationId(eventIdFrom(intent)))
        finish()
    }
}
