package com.wakeagenda.app.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.wakeagenda.app.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A dónde lleva cada toque de un widget dentro de la app. */
object WidgetLinks {
    const val EXTRA_TARGET = "widget_target"
    /** Canal pedido por voz para la ventana de TV («La 1»). */
    const val EXTRA_TV_CHANNEL = "tv_channel"

    const val NEW_ALARM = "new_alarm"
    const val NEW_EVENT = "new_event"
    /** Evento nuevo con el dictado por voz del título ya abierto. */
    const val DICTATE_EVENT = "dictate_event"
    const val ALARMS = "alarms"
    const val AGENDA = "agenda"
    const val TRIVIA = "trivia"
    /** Ventanas emergentes (sin abrir la app): Noticias, Radio, TV y previsión del tiempo. */
    const val NEWS = "news"
    const val RADIO = "radio"
    const val TV = "tv"
    const val WEATHER = "weather"
    const val PREMIUM = "premium"
    /** Pantalla de notas (pósits sin fecha). */
    const val NOTES = "notes"
    /** Ventana de pódcasts; con [EXTRA_PODCAST_QUERY] se abre ya buscando. */
    const val PODCAST = "podcast"
    const val EXTRA_PODCAST_QUERY = "podcast_query"
    private const val ALARM_PREFIX = "alarm:"

    /** Abrir esa alarma para verla o cambiarla. */
    fun alarm(id: Long): String = "$ALARM_PREFIX$id"

    fun alarmIdOf(target: String): Long? = target.takeIf { it.startsWith(ALARM_PREFIX) }?.removePrefix(ALARM_PREFIX)?.toLongOrNull()

    /**
     * Abre la app en [target] (null = tal cual: si una alarma está sonando, la app lleva a sus preguntas). Cada destino
     * lleva su propia dirección para que Android no confunda los toques de un widget entre sí.
     */
    fun open(context: Context, target: String?): Intent =
        Intent(context, MainActivity::class.java)
            .setData(Uri.parse("wakeagenda://widget/" + (target ?: "home")))
            .apply { if (target != null) putExtra(EXTRA_TARGET, target) }
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    /** Abre la ventana emergente [target] (NEWS, RADIO, TV o WEATHER) sobre la pantalla de inicio, sin abrir la app. */
    fun popup(context: Context, target: String): Intent =
        Intent(context, WidgetPopupActivity::class.java)
            .setData(Uri.parse("wakeagenda://widget/popup/$target"))
            .putExtra(EXTRA_TARGET, target)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Abre la app en el detalle de un evento (la misma ocurrencia), como al tocarlo en el resumen del día. */
    fun event(context: Context, eventId: Long, occurrenceMillis: Long): Intent =
        com.wakeagenda.app.agenda.openEventIntent(context, eventId, occurrenceMillis)
            .setData(Uri.parse("wakeagenda://widget/event/$eventId/$occurrenceMillis"))
}

/** Destino pedido desde un widget; la navegación de la app lo atiende y lo borra (como [com.wakeagenda.app.agenda.PendingEventOpen]). */
object PendingWidgetNav {
    private val _target = MutableStateFlow<String?>(null)
    val target: StateFlow<String?> = _target.asStateFlow()

    fun set(target: String) { _target.value = target }
    fun clear() { _target.value = null }
}

/** Petición de abrir el dictado del título en el próximo evento nuevo (micrófono del widget «Mi día»). */
object PendingDictation {
    @Volatile private var pending = false

    fun request() { pending = true }

    /** true una sola vez después de [request]. */
    fun consume(): Boolean {
        val was = pending
        pending = false
        return was
    }
}
