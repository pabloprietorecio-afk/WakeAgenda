package com.wakeagenda.app

import com.wakeagenda.app.i18n.tr
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.wakeagenda.app.alarm.AlarmConstants
import com.wakeagenda.app.alarm.BankInstaller
import com.wakeagenda.app.diagnostics.CrashReporter
import com.wakeagenda.app.i18n.LanguageManager
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class WakeAgendaApp : Application() {

    @javax.inject.Inject lateinit var dailySummary: com.wakeagenda.app.agenda.DailySummary

    /** Lo primero que se ejecuta: así el aviso de errores (solo en pruebas) cubre también los fallos de arranque. */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LanguageManager.wrap(base))
        CrashReporter.install(this)
    }

    override fun onCreate() {
        super.onCreate()
        createChannels()
        loadQuestionBank()
        // Resumen del día en el panel de notificaciones (no en el proceso aparte de la pantalla de errores).
        if (getProcessName() == packageName) {
            dailySummary.start()
            com.wakeagenda.app.widget.WakeWidgets.watchPlayback(this)
            // Tras actualizar la app, los widgets ya puestos se repintan con el diseño nuevo.
            com.wakeagenda.app.widget.WakeWidgets.refreshAll(this)
            // Lote diario con IA (noticias y preguntas de actualidad): solo si hay servidor configurado.
            com.wakeagenda.app.daily.DailyScheduler.ensure(this)
            // Avisos de mal tiempo (tormenta, lluvia fuerte, nieve) para los eventos con lugar de las próximas horas.
            com.wakeagenda.app.weather.WeatherWarningScheduler.ensure(this)
        }
    }

    /** Bancos de preguntas: assets/ más las de actualidad del lote diario guardado (alarm/BankInstaller.kt). */
    private fun loadQuestionBank() = BankInstaller.load(this)

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                AlarmConstants.CHANNEL_ALARMS,
                tr("Alarmas", "Alarms", "Alarmes", "Wecker", "Sveglie", "アラーム"),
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
                tr("Alarmas", "Alarms", "Alarmes", "Wecker", "Sveglie", "アラーム") + tr(" (discreto)", " (discreet)", " (discret)", " (dezent)", " (discreto)", "（控えめ）"),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                AlarmConstants.CHANNEL_ALARMS_WATCH,
                tr("Alarma en el reloj", "Alarm on watch", "Alarme sur la montre", "Wecker auf der Uhr", "Sveglia sullo smartwatch", "スマートウォッチのアラーム"),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                // En el móvil ya suena la alarma, así que sin sonido; pero con vibración y prioridad alta, porque el reloj
                // hereda el canal: un aviso mudo y sin vibración llegaba al reloj sin hacerlo sonar ni vibrar.
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 800, 400, 800, 400, 800)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                AlarmConstants.CHANNEL_EVENTS,
                tr("Recordatorios de agenda", "Agenda reminders", "Rappels de l’agenda", "Agenda-Erinnerungen", "Promemoria dell’agenda", "予定のリマインダー"),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                AlarmConstants.CHANNEL_DAY_SUMMARY,
                tr("Resumen del día", "Today’s summary", "Résumé du jour", "Tagesübersicht", "Riepilogo del giorno", "今日のまとめ"),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
        )
        manager.deleteNotificationChannel("wakeagenda_events")
        manager.deleteNotificationChannel("wakeagenda_alarms_watch")
    }
}
