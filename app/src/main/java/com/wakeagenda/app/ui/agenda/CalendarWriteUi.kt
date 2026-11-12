package com.wakeagenda.app.ui.agenda

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.wakeagenda.app.calendar.CalendarWriteResult
import com.wakeagenda.app.i18n.tr

/** Si la app puede leer y modificar los calendarios del móvil (hacen falta los dos permisos). */
fun canWriteCalendar(context: Context): Boolean =
    listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR).all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

/** Mantiene la acción pendiente mientras Android pregunta por el permiso. */
private class PendingAction {
    var action: (() -> Unit)? = null
}

/**
 * Antes de borrar o editar un evento unido a un calendario del móvil, se asegura de tener permiso para modificarlo
 * (quien solo importó el calendario tenía permiso de lectura y lo borrado aquí seguía en Google Calendar). Si falta, lo
 * pide y después hace la acción igualmente: si se deniega, la acción avisa de que el cambio se quedó solo en WakeAgenda.
 *
 * Uso: `gate(event.touchesPhoneCalendar) { viewModel.delete(...) }`.
 */
@Composable
fun rememberCalendarWriteGate(): (needsCalendar: Boolean, action: () -> Unit) -> Unit {
    val context = LocalContext.current
    val pending = remember { PendingAction() }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val action = pending.action
        pending.action = null
        action?.invoke()
    }
    return remember(launcher) {
        { needsCalendar, action ->
            if (needsCalendar && !canWriteCalendar(context)) {
                pending.action = action
                try {
                    launcher.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                } catch (e: RuntimeException) {
                    pending.action = null
                    action()
                }
            } else {
                action()
            }
        }
    }
}

/** Qué se intentaba llevar al calendario del móvil, para explicar bien lo que no llegó. */
enum class CalendarChange { DELETE, EDIT }

/** Avisa (sin bloquear) cuando un borrado o un cambio no llegó al calendario del móvil. Sin nada que decir, no muestra nada. */
fun showCalendarWriteNotice(context: Context, result: CalendarWriteResult, change: CalendarChange) {
    if (!result.needsNotice) return
    val text = when (change) {
        CalendarChange.DELETE -> when (result) {
            CalendarWriteResult.NO_PERMISSION -> tr(
                "Borrado en WakeAgenda, pero sigue en tu calendario de Google: falta el permiso para modificarlo. Actívalo en Ajustes del móvil → Apps → WakeAgenda → Permisos → Calendario.",
                "Deleted in WakeAgenda, but it's still in your Google calendar: permission to modify it is missing. Turn it on in your phone's Settings → Apps → WakeAgenda → Permissions → Calendar.",
                "Supprimé dans WakeAgenda, mais il est toujours dans ton agenda Google : l’autorisation de le modifier manque. Active-la dans Réglages → Applications → WakeAgenda → Autorisations → Agenda.",
                "In WakeAgenda gelöscht, aber er ist noch in deinem Google Kalender: Die Berechtigung, ihn zu ändern, fehlt. Aktiviere sie unter Einstellungen → Apps → WakeAgenda → Berechtigungen → Kalender.",
                "Eliminato in WakeAgenda, ma è ancora nel tuo calendario Google: manca il permesso di modificarlo. Attivalo in Impostazioni → App → WakeAgenda → Autorizzazioni → Calendario.",
                "WakeAgenda では削除しましたが、Google カレンダーには残っています。変更する許可がありません。スマホの「設定」→「アプリ」→「WakeAgenda」→「権限」→「カレンダー」でオンにしてください。",
            )
            CalendarWriteResult.READ_ONLY -> tr(
                "Borrado en WakeAgenda. Ese calendario es de solo lectura (Festivos, Cumpleaños…), así que allí seguirá, pero no volverá a aparecer aquí.",
                "Deleted in WakeAgenda. That calendar is read-only (Holidays, Birthdays…), so it stays there, but it won't come back here.",
                "Supprimé dans WakeAgenda. Ce calendrier est en lecture seule (Jours fériés, Anniversaires…) : il y reste, mais ne reviendra pas ici.",
                "In WakeAgenda gelöscht. Dieser Kalender ist schreibgeschützt (Feiertage, Geburtstage …): Dort bleibt er, aber hier taucht er nicht wieder auf.",
                "Eliminato in WakeAgenda. Quel calendario è di sola lettura (Festività, Compleanni…): lì resterà, ma qui non ricomparirà.",
                "WakeAgenda では削除しました。そのカレンダーは読み取り専用（祝日、誕生日など）のため向こうには残りますが、こちらには再表示されません。",
            )
            else -> tr(
                "Borrado en WakeAgenda, pero no se pudo borrar en tu calendario de Google. Bórralo también allí.",
                "Deleted in WakeAgenda, but it couldn't be deleted from your Google calendar. Delete it there too.",
                "Supprimé dans WakeAgenda, mais impossible de le supprimer de ton agenda Google. Supprime-le aussi là-bas.",
                "In WakeAgenda gelöscht, konnte aber nicht aus deinem Google Kalender gelöscht werden. Lösche ihn dort ebenfalls.",
                "Eliminato in WakeAgenda, ma non è stato possibile eliminarlo dal tuo calendario Google. Eliminalo anche lì.",
                "WakeAgenda では削除しましたが、Google カレンダーからは削除できませんでした。そちらでも削除してください。",
            )
        }
        CalendarChange.EDIT -> when (result) {
            CalendarWriteResult.NO_PERMISSION -> tr(
                "Guardado solo en WakeAgenda: falta el permiso para modificar tu calendario de Google, y al sincronizar volverá a como está allí. Actívalo en Ajustes del móvil → Apps → WakeAgenda → Permisos → Calendario.",
                "Saved only in WakeAgenda: permission to modify your Google calendar is missing, so syncing will bring back the version there. Turn it on in your phone's Settings → Apps → WakeAgenda → Permissions → Calendar.",
                "Enregistré uniquement dans WakeAgenda : l’autorisation de modifier ton agenda Google manque, et la synchronisation remettra la version de là-bas. Active-la dans Réglages → Applications → WakeAgenda → Autorisations → Agenda.",
                "Nur in WakeAgenda gespeichert: Die Berechtigung, deinen Google Kalender zu ändern, fehlt, daher stellt die Synchronisierung die dortige Version wieder her. Aktiviere sie unter Einstellungen → Apps → WakeAgenda → Berechtigungen → Kalender.",
                "Salvato solo in WakeAgenda: manca il permesso di modificare il tuo calendario Google e la sincronizzazione riporterà la versione di lì. Attivalo in Impostazioni → App → WakeAgenda → Autorizzazioni → Calendario.",
                "WakeAgenda にのみ保存しました。Google カレンダーを変更する許可がないため、同期すると向こうの内容に戻ります。スマホの「設定」→「アプリ」→「WakeAgenda」→「権限」→「カレンダー」でオンにしてください。",
            )
            CalendarWriteResult.READ_ONLY -> tr(
                "Este evento es de un calendario de solo lectura (Festivos, Cumpleaños…): el cambio no puede llegar a Google y al sincronizar volverá a como está allí.",
                "This event belongs to a read-only calendar (Holidays, Birthdays…): the change can't reach Google, and syncing will bring back the version there.",
                "Cet événement appartient à un calendrier en lecture seule (Jours fériés, Anniversaires…) : la modification ne peut pas atteindre Google et la synchronisation remettra la version de là-bas.",
                "Dieser Termin gehört zu einem schreibgeschützten Kalender (Feiertage, Geburtstage …): Die Änderung kann Google nicht erreichen, und die Synchronisierung stellt die dortige Version wieder her.",
                "Questo evento appartiene a un calendario di sola lettura (Festività, Compleanni…): la modifica non può arrivare a Google e la sincronizzazione riporterà la versione di lì.",
                "この予定は読み取り専用のカレンダー（祝日、誕生日など）のものです。変更は Google に反映できず、同期すると向こうの内容に戻ります。",
            )
            CalendarWriteResult.UNSUPPORTED -> tr(
                "Parte de este cambio solo se puede hacer en Google Calendar (una fecha suelta de una serie o unas notas muy largas): al sincronizar, eso volverá a como está allí.",
                "Part of this change can only be made in Google Calendar (a single date of a series or very long notes): syncing will bring that part back to the version there.",
                "Une partie de cette modification ne peut se faire que dans Google Agenda (une seule date d’une série ou des notes très longues) : la synchronisation remettra cette partie comme là-bas.",
                "Ein Teil dieser Änderung geht nur in Google Kalender (ein einzelnes Datum einer Serie oder sehr lange Notizen): Die Synchronisierung stellt diesen Teil wie dort wieder her.",
                "Parte di questa modifica si può fare solo in Google Calendar (una singola data di una serie o note molto lunghe): la sincronizzazione riporterà quella parte com’è lì.",
                "この変更の一部は Google カレンダーでしかできません（シリーズの 1 日だけ、または非常に長いメモ）。同期するとその部分は向こうの内容に戻ります。",
            )
            else -> tr(
                "Guardado en WakeAgenda, pero no se pudo cambiar en tu calendario de Google. Vuelve a guardarlo en un momento.",
                "Saved in WakeAgenda, but it couldn't be changed in your Google calendar. Save it again in a moment.",
                "Enregistré dans WakeAgenda, mais impossible de le modifier dans ton agenda Google. Enregistre-le à nouveau dans un instant.",
                "In WakeAgenda gespeichert, konnte aber in deinem Google Kalender nicht geändert werden. Speichere ihn gleich noch einmal.",
                "Salvato in WakeAgenda, ma non è stato possibile modificarlo nel tuo calendario Google. Salvalo di nuovo tra poco.",
                "WakeAgenda には保存しましたが、Google カレンダーでは変更できませんでした。少ししてからもう一度保存してください。",
            )
        }
    }
    Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show()
}
