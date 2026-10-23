package com.wakeagenda.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.ads.AdsManager
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.ui.navigation.AppNav
import com.wakeagenda.app.ui.theme.SyncSystemBars
import com.wakeagenda.app.ui.theme.isDark
import com.wakeagenda.app.ui.theme.WakeAgendaTheme
import com.wakeagenda.app.i18n.LanguageManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var userPrefs: UserPrefs
    @Inject lateinit var adsManager: AdsManager

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* sin acción */ }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        // Consentimiento de privacidad + inicio del SDK de anuncios + conexión con Google Play (Premium).
        adsManager.start(this)
        setContent {
            val mode by userPrefs.themeMode.collectAsStateWithLifecycle()
            val dark = mode.isDark()
            SyncSystemBars(dark)
            WakeAgendaTheme(darkTheme = dark, themeMode = mode) { AppNav() }
        }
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
