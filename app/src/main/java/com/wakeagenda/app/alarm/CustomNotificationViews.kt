package com.wakeagenda.app.alarm

import android.content.Context
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.wakeagenda.app.R

/**
 * Diseño propio de los avisos de WakeAgenda (degradado de color, icono grande y botón), en lugar del aviso gris
 * estándar. Android 12+ mantiene la cabecera del sistema y deja personalizar el contenido; no admite animaciones
 * de fondo, pero el cronómetro corre solo sin tener que actualizar el aviso.
 */
object CustomNotificationViews {

    enum class Look(val background: Int, val pillColor: Int, val accent: Int) {
        ALARM(R.drawable.notif_bg_alarm, 0xFFFF5E1A.toInt(), 0xFFFF7A1A.toInt()),
        EVENT(R.drawable.notif_bg_event, 0xFF2F7BF5.toInt(), 0xFF2F7BF5.toInt()),
    }

    /**
     * @param chronometerBase instante (SystemClock.elapsedRealtime) desde el que cuenta el cronómetro; null = sin cronómetro.
     * @param detail texto largo, solo en la versión desplegada.
     */
    fun apply(
        builder: NotificationCompat.Builder,
        context: Context,
        look: Look,
        title: String,
        text: String,
        pill: String,
        detail: String? = null,
        chronometerBase: Long? = null,
    ): NotificationCompat.Builder {
        fun views(layout: Int, big: Boolean) = RemoteViews(context.packageName, layout).apply {
            setInt(R.id.notif_root, "setBackgroundResource", look.background)
            setTextViewText(R.id.notif_title, title)
            setTextViewText(R.id.notif_text, text)
            setTextViewText(R.id.notif_pill, pill)
            setTextColor(R.id.notif_pill, look.pillColor)
            if (big) setTextViewText(R.id.notif_detail, detail ?: "")
            if (chronometerBase != null) {
                setChronometer(R.id.notif_chrono, chronometerBase.coerceAtMost(SystemClock.elapsedRealtime()), null, true)
            } else {
                setViewVisibility(R.id.notif_chrono, android.view.View.GONE)
            }
        }
        val compact = views(R.layout.notification_custom, big = false)
        return builder
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(compact)
            .setCustomHeadsUpContentView(compact)
            .setCustomBigContentView(views(R.layout.notification_custom_big, big = true))
            .setColor(look.accent)
    }
}
