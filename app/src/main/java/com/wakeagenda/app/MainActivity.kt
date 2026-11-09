package com.wakeagenda.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.ads.AdsManager
import com.wakeagenda.app.calendar.CalendarSyncer
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.ui.navigation.AppNav
import com.wakeagenda.app.ui.theme.SyncSystemBars
import com.wakeagenda.app.ui.theme.isDark
import com.wakeagenda.app.ui.theme.WakeAgendaTheme
import com.wakeagenda.app.ui.welcome.WelcomeScreen
import com.wakeagenda.app.i18n.LanguageManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var userPrefs: UserPrefs
    @Inject lateinit var adsManager: AdsManager
    @Inject lateinit var calendarSyncer: CalendarSyncer

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* sin acción */ }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onStart() {
        super.onStart()
        // Si el usuario activó «Mantener sincronizado», la agenda se pone al día al abrir la app y mientras está abierta.
        calendarSyncer.onAppStarted()
        // Con una alarma activa (sonando, o con el resumen y las noticias abiertos) la app lleva a su pantalla.
        val activeAlarm = com.wakeagenda.app.alarm.RingingState.alarmId.value ?: com.wakeagenda.app.alarm.RingingState.screenAlarmId.value
        if (activeAlarm != null) {
            runCatching {
                startActivity(
                    Intent(this, com.wakeagenda.app.alarm.AlarmActivity::class.java)
                        .putExtra(com.wakeagenda.app.alarm.AlarmConstants.EXTRA_ALARM_ID, activeAlarm)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleEventIntent(intent)
    }

    /**
     * «Ver» en el aviso de un evento: la app se abre en el detalle de ese evento. Desde un widget, además, puede pedir
     * otra pantalla (alarma nueva, evento nuevo, Trivial…), que atiende la navegación.
     */
    private fun handleEventIntent(intent: Intent?) {
        val widgetTarget = intent?.getStringExtra(com.wakeagenda.app.widget.WidgetLinks.EXTRA_TARGET)
        if (intent != null && widgetTarget != null) {
            com.wakeagenda.app.widget.PendingWidgetNav.set(widgetTarget)
            // Se consume, como el del evento: girar la pantalla o volver a la app no repite la navegación.
            intent.removeExtra(com.wakeagenda.app.widget.WidgetLinks.EXTRA_TARGET)
        }
        val id = intent?.getLongExtra(com.wakeagenda.app.agenda.EXTRA_EVENT_ID, -1L) ?: -1L
        if (id >= 0) {
            com.wakeagenda.app.agenda.PendingEventOpen.set(id, intent!!.getLongExtra(com.wakeagenda.app.agenda.EXTRA_OCCURRENCE_MILLIS, 0L))
            // Se consume para que girar la pantalla o volver a la app no lo abra otra vez.
            intent.removeExtra(com.wakeagenda.app.agenda.EXTRA_EVENT_ID)
        }
    }

    override fun onStop() {
        calendarSyncer.onAppStopped()
        // Por si en la app cambió el tema o el idioma: los widgets se repintan con ellos al volver a la pantalla de inicio.
        com.wakeagenda.app.widget.WakeWidgets.refreshAll(this)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ScreenRotation.follow(this)
        enableEdgeToEdge()
        handleEventIntent(intent)
        // En el primer arranque, lo primero que ve el usuario es la bienvenida (idioma y ajustes): el permiso de
        // notificaciones y el consentimiento de anuncios esperan a que la termine.
        if (userPrefs.onboardingDone.value) startServices()
        setContent {
            val mode by userPrefs.themeMode.collectAsStateWithLifecycle()
            val onboardingDone by userPrefs.onboardingDone.collectAsStateWithLifecycle()
            val dark = mode.isDark()
            SyncSystemBars(dark)
            WakeAgendaTheme(darkTheme = dark, themeMode = mode) {
                if (onboardingDone) {
                    AppNav()
                } else {
                    WelcomeScreen(onFinish = {
                        userPrefs.setOnboardingDone()
                        startServices()
                    })
                }
            }
        }
    }

    private var servicesStarted = false

    /** Pide el permiso de notificaciones y arranca el consentimiento + anuncios + conexión con Google Play (Premium). */
    private fun startServices() {
        if (servicesStarted) return
        servicesStarted = true
        requestNotificationPermissionIfNeeded()
        adsManager.start(this)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
