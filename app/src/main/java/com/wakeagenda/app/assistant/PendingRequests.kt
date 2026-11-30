package com.wakeagenda.app.assistant

import android.content.Context
import com.wakeagenda.app.domain.model.EventArt
import com.wakeagenda.app.domain.model.EventArtPicker
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Una petición al asistente que todavía no ha terminado: un aviso inteligente, algo programado o una fecha vigilada. */
data class PendingItem(
    val kind: Kind,
    val id: Long,
    val title: String,
    val subtitle: String,
    val art: EventArt,
    /** Cuándo toca (para ordenar): la próxima comprobación o la hora programada. */
    val sortAt: Long,
) {
    enum class Kind { SMART, OPEN, WATCH }
}

/**
 * Todas las peticiones pendientes del asistente, juntas: las enseña la pantalla «Pendientes» y su número sale en el
 * botón lila. [version] cambia cada vez que se añade o se quita una, para que el número se actualice solo.
 */
object PendingRequests {
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun touch() = _version.update { it + 1 }

    fun count(context: Context): Int = runCatching { list(context).size }.getOrDefault(0)

    fun list(context: Context): List<PendingItem> {
        val app = context.applicationContext
        val zone = ZoneId.systemDefault()
        val smart = SmartAlertStore(app).all().map { a ->
            val what = when {
                a.check == SmartCheck.RAIN -> tr("Si va a llover", "If it’s going to rain", "S’il va pleuvoir", "Falls es regnet", "Se pioverà", "雨が降るなら")
                a.condition.isNotBlank() -> tr("Si ", "If ", "Si ", "Falls ", "Se ", "") + a.condition
                else -> tr("Con el resultado", "With the result", "Avec le résultat", "Mit dem Ergebnis", "Con il risultato", "結果をお知らせ")
            }
            val next = tr("Próxima comprobación", "Next check", "Prochaine vérification", "Nächste Prüfung", "Prossimo controllo", "次の確認") + ": " + whenText(a.nextAt, zone)
            PendingItem(
                PendingItem.Kind.SMART, a.id, a.message, "$what · $next",
                if (a.check == SmartCheck.RAIN) EventArt.HOME else EventArtPicker.pick("${a.message} ${a.topic} ${a.event?.title.orEmpty()}", EventCategory.PERSONAL),
                a.nextAt,
            )
        }
        val opens = ScheduledOpens.all(app).map { o ->
            PendingItem(PendingItem.Kind.OPEN, o.id, AppOpener.label(o.target, o.value), whenText(o.atMillis, zone), artFor(o.target), o.atMillis)
        }
        val watches = WatchStore(app).all().map { w ->
            PendingItem(
                PendingItem.Kind.WATCH, w.id, w.eventTitle.ifBlank { w.topic },
                tr(
                    "Vigilo la fecha oficial y la añado a tu agenda",
                    "Watching for the official date to add it to your calendar",
                    "Je surveille la date officielle pour l’ajouter à ton agenda",
                    "Ich warte auf das offizielle Datum und trage es ein",
                    "Seguo la data ufficiale e la aggiungo all’agenda",
                    "正式な日付を見守り、予定に追加します",
                ),
                EventArtPicker.pick(w.eventTitle.ifBlank { w.topic }, EventCategory.PERSONAL),
                Long.MAX_VALUE - w.createdAt,
            )
        }
        return (smart + opens).sortedBy { it.sortAt } + watches
    }

    /** Cancela una petición pendiente. */
    fun cancel(context: Context, item: PendingItem) {
        val app = context.applicationContext
        when (item.kind) {
            PendingItem.Kind.SMART -> {
                val store = SmartAlertStore(app)
                store.remove(item.id)
                SmartAlertScheduler.arm(app, store)
            }
            PendingItem.Kind.OPEN -> ScheduledOpens.remove(app, item.id)
            PendingItem.Kind.WATCH -> {
                val store = WatchStore(app)
                store.remove(item.id)
                if (store.all().isEmpty()) WatchScheduler.cancel(app)
            }
        }
        touch()
    }

    private fun artFor(target: AppTarget): EventArt = when (target) {
        AppTarget.TV, AppTarget.RADIO, AppTarget.PODCAST -> EventArt.SHOW
        AppTarget.NAVIGATE, AppTarget.PLACES -> EventArt.TRAVEL
        AppTarget.NEWS -> EventArt.IDEA
        AppTarget.WEATHER -> EventArt.HOME
        AppTarget.TRIVIA -> EventArt.STUDY
        AppTarget.NOTES -> EventArt.NOTE
        AppTarget.AGENDA -> EventArt.PERSONAL
        AppTarget.ALARMS -> EventArt.TIME_CHANGE
    }

    private fun whenText(millis: Long, zone: ZoneId): String {
        val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)
        return t.format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(appLocale()))
    }
}
