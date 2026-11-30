package com.wakeagenda.app.assistant

import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle

/** Cómo se cuenta cada acción propuesta en las tarjetas de «Pídeme lo que quieras». */
internal data class CardText(val title: String, val subtitle: String)

internal object AssistantText {

    /** La primera frase (para la línea corta de un aviso). */
    fun firstSentence(text: String): String {
        val t = text.trim()
        val end = Regex("[.!?。](\\s|$)").find(t)?.range?.first ?: return t
        return t.substring(0, end + 1)
    }

    /** Recorta [text] a [max] caracteres sin dejar palabras ni frases a medias. */
    fun cutAtSentence(text: String, max: Int): String {
        val t = text.trim()
        if (t.length <= max) return t
        val head = t.substring(0, max)
        val sentence = Regex("[.!?。](\\s|$)").findAll(head).lastOrNull()?.range?.first
        if (sentence != null && sentence > max / 3) return head.substring(0, sentence + 1)
        val space = head.lastIndexOf(' ')
        return (if (space > max / 2) head.substring(0, space) else head).trimEnd(',', ';', ':', ' ') + "…"
    }


    fun describe(action: AssistantAction): CardText = when (action) {
        is AssistantAction.CreateAlarm -> describeAlarm(action)
        is AssistantAction.CreateEvent -> describeEvent(action)
        is AssistantAction.CreateReminder -> CardText(
            action.text,
            tr("Aviso", "Reminder", "Rappel", "Erinnerung", "Promemoria", "リマインダー") + " · " +
                dateText(action.at.toLocalDate()) + " · " + LocalTime.of(action.at.hour, action.at.minute),
        )
        is AssistantAction.WatchDate -> CardText(
            action.eventTitle,
            tr(
                "Vigilaré la fecha y, cuando sea oficial, la añadiré a tu agenda",
                "I’ll watch for the date and add it to your calendar once it’s official",
                "Je surveille la date et l’ajoute à ton agenda dès qu’elle est officielle",
                "Ich beobachte das Datum und trage es ein, sobald es offiziell ist",
                "Seguirò la data e la aggiungerò all’agenda quando sarà ufficiale",
                "日付を見守り、正式に決まったら予定に追加します",
            ) + if (action.remindBeforeDays > 0) " · " + remindText(listOf(action.remindBeforeDays * 1440)) else "",
        )
        is AssistantAction.SmartAlert -> describeSmart(action)
        is AssistantAction.OpenInApp -> CardText(
            AppOpener.label(action.target, action.value),
            action.at?.let { dateText(it.toLocalDate()) + " · " + LocalTime.of(it.hour, it.minute) }
                ?: tr("Ahora", "Now", "Maintenant", "Jetzt", "Ora", "今すぐ"),
        )
    }

    /** «Bitcoin supera los 80.000 $» · «Lo compruebo mañana de 08:00 a 23:00 · Crea: Cena 21:00 · Compartir con…». */
    private fun describeSmart(a: AssistantAction.SmartAlert): CardText {
        val day = dateText(a.from.toLocalDate())
        val fromTime = LocalTime.of(a.from.hour, a.from.minute)
        val untilTime = LocalTime.of(a.until.hour, a.until.minute)
        val window = when {
            a.until == a.from -> "$day · $fromTime"
            a.until.toLocalDate() == a.from.toLocalDate() -> "$day · $fromTime–$untilTime"
            else -> "$day $fromTime → ${dateText(a.until.toLocalDate())} $untilTime"
        }
        val what = when {
            a.check == SmartCheck.RAIN -> tr("Si va a llover", "If it’s going to rain", "S’il va pleuvoir", "Falls es regnet", "Se pioverà", "雨が降るなら")
            a.condition.isNotBlank() -> tr("Si ", "If ", "Si ", "Falls ", "Se ", "") + a.condition
            else -> tr("Con el resultado de: ", "With the result of: ", "Avec le résultat de : ", "Mit dem Ergebnis: ", "Con il risultato di: ", "結果：") + a.topic
        }
        val parts = mutableListOf(what, window)
        a.event?.let { e ->
            parts.add(tr("crea", "adds", "crée", "erstellt", "crea", "作成") + " «" + e.title + "»" + (e.time?.let { " $it" } ?: ""))
        }
        if (a.shareWith.isNotBlank()) {
            parts.add(tr("botón para compartir con ", "share button for ", "bouton pour partager avec ", "Teilen-Knopf für ", "pulsante per condividere con ", "共有ボタン：") + a.shareWith)
        }
        return CardText(a.message, parts.joinToString(" · "))
    }

    private fun describeAlarm(a: AssistantAction.CreateAlarm): CardText {
        val time = LocalTime.of(a.hour, a.minute).toString()
        val title = tr("Alarma", "Alarm", "Alarme", "Wecker", "Sveglia", "アラーム") + " " + time
        val repeat = when (a.repeat) {
            AssistantRepeat.ONCE -> a.date?.let { dateText(it) }
                ?: tr("La próxima vez que sea esa hora", "Next time it’s that time", "La prochaine fois qu’il sera cette heure", "Beim nächsten Mal zu dieser Uhrzeit", "La prossima volta a quell’ora", "次にその時刻になるとき")
            AssistantRepeat.DAILY -> tr("Todos los días", "Every day", "Tous les jours", "Jeden Tag", "Ogni giorno", "毎日")
            AssistantRepeat.WEEKDAYS -> tr("De lunes a viernes", "Monday to Friday", "Du lundi au vendredi", "Montag bis Freitag", "Dal lunedì al venerdì", "月〜金")
            AssistantRepeat.WEEKENDS -> tr("Fines de semana", "Weekends", "Week-ends", "Wochenenden", "Fine settimana", "週末")
            AssistantRepeat.CUSTOM -> (1..7).filter { (a.daysMask and (1 shl (it - 1))) != 0 }
                .joinToString(", ") { DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, appLocale()) }
        }
        return CardText(title, listOf(repeat, a.label).filter { it.isNotBlank() }.joinToString(" · "))
    }

    private fun describeEvent(a: AssistantAction.CreateEvent): CardText {
        val whenText = dateText(a.date) + " · " +
            (a.time?.toString() ?: tr("todo el día", "all day", "toute la journée", "ganztägig", "tutto il giorno", "終日"))
        val parts = mutableListOf(whenText)
        if (a.location.isNotBlank()) parts.add(a.location)
        if (a.remindBeforeMinutes.isNotEmpty()) parts.add(remindText(a.remindBeforeMinutes))
        return CardText(a.title, parts.joinToString(" · "))
    }

    /** «Aviso: 1 sem antes» / «Aviso: 1 día antes, 15 min antes». */
    fun remindText(minutes: List<Int>): String {
        val before = tr("antes", "before", "avant", "vorher", "prima", "前")
        val label = tr("Aviso", "Reminder", "Rappel", "Erinnerung", "Promemoria", "通知")
        return label + ": " + minutes.joinToString(", ") { if (it == 0) lead(0) else lead(it) + " " + before }
    }

    private fun lead(minutes: Int): String = when {
        minutes == 0 -> tr("a la hora", "at start", "à l’heure", "zur Startzeit", "all’ora", "開始時")
        minutes % 10_080 == 0 -> (minutes / 10_080).toString() + " " + tr("sem", "wk", "sem", "Wo", "sett", "週間")
        minutes % 1_440 == 0 -> (minutes / 1_440).toString() + " " + tr("d", "d", "j", "T", "g", "日")
        minutes % 60 == 0 -> (minutes / 60).toString() + " h"
        else -> "$minutes min"
    }

    fun dateText(date: LocalDate): String =
        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale()))
}
