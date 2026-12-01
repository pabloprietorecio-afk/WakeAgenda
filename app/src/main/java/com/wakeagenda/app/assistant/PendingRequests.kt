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
    /** Todo lo que hay que saber de la petición, para la ventana que se abre al tocar la tarjeta. */
    val detail: String = subtitle,
) {
    enum class Kind { SMART, OPEN, WATCH, REMINDER }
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
                smartDetail(a, what, zone),
            )
        }
        val opens = ScheduledOpens.all(app).map { o ->
            val label = AppOpener.label(o.target, o.value)
            PendingItem(
                PendingItem.Kind.OPEN, o.id, label, whenText(o.atMillis, zone), artFor(o.target), o.atMillis,
                tr("Abriré", "I’ll open", "J’ouvrirai", "Ich öffne", "Aprirò", "開くもの") + ": " + label + "\n\n" +
                    tr("Cuándo", "When", "Quand", "Wann", "Quando", "日時") + ": " + whenText(o.atMillis, zone),
            )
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
                watchDetail(w, zone),
            )
        }
        val reminders = com.wakeagenda.app.alarm.TimerManager.storedReminders(app).map { r ->
            val at = r.endAt ?: 0L
            PendingItem(
                PendingItem.Kind.REMINDER, r.id, r.label.ifBlank { com.wakeagenda.app.alarm.TimerManager.title() },
                whenText(at, zone),
                EventArtPicker.pick(r.label, EventCategory.PERSONAL),
                at,
                tr("Te avisaré", "I’ll remind you", "Je te rappellerai", "Ich erinnere dich", "Ti avviserò", "通知内容") + ": " + r.label + "\n\n" +
                    tr("Cuándo", "When", "Quand", "Wann", "Quando", "日時") + ": " + whenText(at, zone),
            )
        }
        return (smart + opens + reminders).sortedBy { it.sortAt } + watches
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
            PendingItem.Kind.REMINDER -> {
                com.wakeagenda.app.alarm.TimerManager.get(app).remove(item.id)
                com.wakeagenda.app.widget.WakeWidgets.refreshAll(app)
            }
            PendingItem.Kind.WATCH -> {
                val store = WatchStore(app)
                store.remove(item.id)
                if (store.all().isEmpty()) WatchScheduler.cancel(app)
            }
        }
        touch()
    }

    private fun line(label: String, value: String) = "$label: $value"

    /** El aviso inteligente completo: qué se comprueba, cuándo, cómo va y qué pasará si se cumple. */
    private fun smartDetail(a: StoredSmartAlert, what: String, zone: ZoneId): String {
        val parts = mutableListOf<String>()
        if (a.check != SmartCheck.RAIN && a.topic.isNotBlank()) {
            parts += line(tr("Qué compruebo", "What I check", "Ce que je vérifie", "Was ich prüfe", "Cosa controllo", "確認する内容"), a.topic)
        }
        parts += line(tr("Cuándo te aviso", "When I’ll tell you", "Quand je te préviens", "Wann ich dich informiere", "Quando ti avviso", "通知する条件"), what)
        val window = if (a.untilMillis <= a.fromMillis) whenText(a.fromMillis, zone) else whenText(a.fromMillis, zone) + " → " + whenText(a.untilMillis, zone)
        parts += line(tr("Periodo", "Period", "Période", "Zeitraum", "Periodo", "期間"), window)
        parts += line(tr("Próxima comprobación", "Next check", "Prochaine vérification", "Nächste Prüfung", "Prossimo controllo", "次の確認"), whenText(a.nextAt, zone)) +
            " (" + a.checks + "/" + SmartAlertLogic.MAX_CHECKS + ")"
        if (a.lastSummary.isNotBlank()) {
            parts += line(tr("Último resultado", "Latest result", "Dernier résultat", "Letztes Ergebnis", "Ultimo risultato", "最新の結果"), a.lastSummary)
        }
        a.event?.let { e ->
            val at = e.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale())) + (e.time?.let { " $it" } ?: "")
            val place = if (e.location.isNotBlank()) " · " + e.location else ""
            parts += line(tr("Si se cumple, creo el evento", "If it happens, I’ll add", "Si c’est le cas, je crée", "Wenn ja, erstelle ich", "Se succede, creo", "条件を満たしたら作成"), "«${e.title}» $at$place")
        }
        if (a.shareWith.isNotBlank()) {
            parts += line(tr("Para compartir con", "To share with", "À partager avec", "Zum Teilen mit", "Da condividere con", "共有先"), a.shareWith)
        }
        return parts.joinToString("\n\n")
    }

    private fun watchDetail(w: Watch, zone: ZoneId): String {
        val parts = mutableListOf(line(tr("Qué vigilo", "What I’m watching", "Ce que je surveille", "Was ich beobachte", "Cosa seguo", "見守る内容"), w.topic))
        if (w.eventTitle.isNotBlank()) parts += line(tr("Evento", "Event", "Événement", "Termin", "Evento", "予定"), w.eventTitle)
        if (w.remindBeforeDays > 0) {
            parts += line(tr("Aviso", "Reminder", "Rappel", "Erinnerung", "Promemoria", "通知"), "${w.remindBeforeDays} " + tr("días antes", "days before", "jours avant", "Tage vorher", "giorni prima", "日前"))
        }
        if (w.lastCheckedAt > 0) {
            val note = if (w.lastNote.isNotBlank()) " · " + w.lastNote else ""
            parts += line(tr("Última comprobación", "Last check", "Dernière vérification", "Letzte Prüfung", "Ultimo controllo", "前回の確認"), whenText(w.lastCheckedAt, zone) + note)
        }
        return parts.joinToString("\n\n")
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
