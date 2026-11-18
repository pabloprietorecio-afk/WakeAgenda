package com.wakeagenda.app.voice

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.wakeagenda.app.R
import com.wakeagenda.app.i18n.tr

/**
 * Botón «Avísame por voz» del panel de ajustes rápidos (el que se despliega desde arriba). Al tocarlo se cierra el
 * panel y se abre [VoiceCommandActivity] sobre lo que hubiera en pantalla. Con el móvil bloqueado, primero pide
 * desbloquearlo.
 */
class VoiceTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        com.wakeagenda.app.i18n.LanguageManager.current(this) // el rótulo, en el idioma elegido en la app
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = tr("Avísame por voz", "Voice reminder", "Rappel vocal", "Sprach-Erinnerung", "Promemoria vocale", "音声リマインダー")
            icon = Icon.createWithResource(this@VoiceTileService, R.drawable.ic_widget_mic)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                subtitle = tr("WakeAgenda", "WakeAgenda", "WakeAgenda", "WakeAgenda", "WakeAgenda", "WakeAgenda")
            }
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { open() } else open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        val intent = VoiceCommandActivity.intent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14+: hay que pasar un PendingIntent (con un Intent suelto la app se cerraría).
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
