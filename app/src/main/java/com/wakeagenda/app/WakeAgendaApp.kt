package com.wakeagenda.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.wakeagenda.app.alarm.AlarmConstants
import com.wakeagenda.app.alarm.BankLoader
import com.wakeagenda.app.alarm.QuestionBank
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class WakeAgendaApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createChannels()
        loadQuestionBank()
    }

    /**
     * Suma al banco de preguntas las de assets/ (generadas y curadas de política, geopolítica y actualidad).
     * Cada archivo que falte o falle se salta; se sigue con lo que haya.
     */
    private fun loadQuestionBank() {
        val loaded = BankLoader.ASSET_FILES.mapNotNull { name ->
            runCatching { assets.open(name).bufferedReader().use { BankLoader.parse(it.lineSequence()) } }.getOrNull()
        }
        if (loaded.isNotEmpty()) runCatching { QuestionBank.install(BankLoader.merge(loaded)) }
    }

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                AlarmConstants.CHANNEL_ALARMS,
                getString(R.string.channel_alarm),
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
                getString(R.string.channel_alarm) + " (discreto)",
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
                getString(R.string.channel_events),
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
