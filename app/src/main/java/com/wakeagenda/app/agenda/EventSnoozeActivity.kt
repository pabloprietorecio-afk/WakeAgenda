package com.wakeagenda.app.agenda

import android.app.NotificationManager
import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.alarm.SnoozePrefs
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.domain.scheduling.EventReminderScheduler
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.agenda.SnoozePickerContent
import com.wakeagenda.app.ui.components.AppBackground
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.SyncSystemBars
import com.wakeagenda.app.ui.theme.WakeAgendaTheme
import com.wakeagenda.app.ui.theme.isDark
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Ventana del botón «Suspender» del aviso de un evento: se elige cuántos minutos u horas y se vuelve a avisar. */
@AndroidEntryPoint
class EventSnoozeActivity : ComponentActivity() {

    @Inject lateinit var scheduler: EventReminderScheduler
    @Inject lateinit var userPrefs: UserPrefs

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1L)
        val occurrence = intent.getLongExtra(EXTRA_OCCURRENCE_MILLIS, 0L)
        setContent {
            val mode by userPrefs.themeMode.collectAsStateWithLifecycle()
            val dark = mode.isDark()
            SyncSystemBars(dark)
            WakeAgendaTheme(darkTheme = dark, themeMode = mode) {
                AppBackground(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().statusBarsPadding().padding(20.dp), contentAlignment = Alignment.Center) {
                        SoftCard {
                            SnoozePickerContent(
                                initialMinutes = SnoozePrefs.get(this@EventSnoozeActivity),
                                onConfirm = { minutes ->
                                    if (eventId >= 0) {
                                        getSystemService(NotificationManager::class.java).cancel(eventNotificationId(eventId))
                                        scheduler.snooze(eventId, occurrence, minutes)
                                        Toast.makeText(
                                            this@EventSnoozeActivity,
                                            tr("Aviso suspendido", "Alert snoozed", "Rappel reporté", "Erinnerung verschoben", "Avviso posticipato", "通知をスヌーズしました"),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    finish()
                                },
                                onCancel = { finish() },
                            )
                        }
                    }
                }
            }
        }
    }
}
