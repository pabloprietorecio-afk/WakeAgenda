package com.wakeagenda.app

import com.wakeagenda.app.i18n.tr
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.wakeagenda.app.alarm.AlarmConstants
import com.wakeagenda.app.alarm.BankLoader
import com.wakeagenda.app.alarm.QuestionBank
import com.wakeagenda.app.i18n.LanguageManager
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class WakeAgendaApp : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LanguageManager.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        createChannels()
        loadQuestionBank()
    }

    /** Suma al banco de preguntas las generadas (assets/questions_es.tsv y questions_en.tsv). Si faltan o fallan, se sigue con las de siempre. */
    private fun loadQuestionBank() {
        runCatching {
            assets.open("questions_es.tsv").bufferedReader().use { reader ->
                QuestionBank.install(BankLoader.parse(reader.lineSequence()))
            }
        }
        runCatching {
            assets.open("questions_en.tsv").bufferedReader().use { reader ->
                QuestionBank.installEnglish(BankLoader.parse(reader.lineSequence()))
            }
        }
    }

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                AlarmConstants.CHANNEL_ALARMS,
                tr("Alarmas", "Alarms"),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                // El sonido lo reproduce AlarmService con USAGE_ALARM, no la notificación.
                setSound(null, null)
                enableVibration(false)
                setBypassDnd(true)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                AlarmConstants.CHANNEL_ALARMS_QUIET,
                tr("Alarmas", "Alarms") + tr(" (discreto)", " (discreet)"),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                AlarmConstants.CHANNEL_EVENTS,
                tr("Recordatorios de agenda", "Agenda reminders"),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
        manager.deleteNotificationChannel("wakeagenda_events")
    }
}
