package com.wakeagenda.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.wakeagenda.app.alarm.AlarmConstants
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class WakeAgendaApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createChannels()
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
