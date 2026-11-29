package com.wakeagenda.app.agenda

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.CalendarContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.wakeagenda.app.calendar.CalendarExport
import com.wakeagenda.app.calendar.CalendarImport
import com.wakeagenda.app.calendar.ExternalEventDraft
import com.wakeagenda.app.calendar.ExternalEventRequest
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.agenda.EventEditScreen
import com.wakeagenda.app.ui.components.AppBackground
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.SyncSystemBars
import com.wakeagenda.app.ui.theme.WakeAgendaTheme
import com.wakeagenda.app.ui.theme.isDark
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * «Añadir al calendario» desde otras apps (una subasta, una entrada, una reserva…). Android pregunta con qué app
 * completar la acción y WakeAgenda sale en la lista junto a los calendarios (mismos filtros que el Calendario de
 * AOSP: INSERT/EDIT con los tipos `vnd.android.cursor.dir/event` y `vnd.android.cursor.item/event`).
 *
 * Abre el formulario de evento de siempre, ya relleno. Nada se guarda hasta que el usuario pulsa «Guardar evento»;
 * al guardar o cancelar se vuelve a la app que lo pidió.
 */
@AndroidEntryPoint
class ExternalEventActivity : ComponentActivity() {

    @Inject lateinit var userPrefs: UserPrefs
    @Inject lateinit var events: EventRepository

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val zone = ZoneId.systemDefault()
        val source = sourceApp()

        // Al girar la pantalla Android puede devolver el intent ya revisado: entonces se reutiliza tal cual.
        val current = intent
        val ready = runCatching { current.extras }.getOrNull()?.takeIf { ExternalEventArgs.isArgs(it) }
        if (ready != null) {
            val shared = ready.getBoolean(SHARED_FLAG, false)
            show(ready, ExternalEventArgs.read(ready), editing = ready.getLong("id", -1L) > 0, source = source, shared = shared)
            return
        }

        // Enlace de un evento compartido por otra persona (https://pabloprietorecio-afk.github.io/e/#…).
        if (current.action == Intent.ACTION_VIEW) {
            val uri = current.data
            val payload = EventShareLink.payloadOf(
                uri?.scheme,
                uri?.host,
                uri?.path,
                uri?.encodedFragment,
                runCatching { uri?.getQueryParameter(EventShareLink.QUERY) }.getOrNull(),
            )
            val shared = EventShareLink.decode(payload)
            if (shared == null) {
                Toast.makeText(
                    this,
                    tr(
                        "Este enlace de evento no es válido o está incompleto.",
                        "This event link isn’t valid or is incomplete.",
                        "Ce lien d’événement n’est pas valide ou est incomplet.",
                        "Dieser Terminlink ist ungültig oder unvollständig.",
                        "Questo link all’evento non è valido o è incompleto.",
                        "この予定のリンクは無効か、不完全です。",
                    ),
                    Toast.LENGTH_LONG,
                ).show()
                finish()
                return
            }
            val sharedDraft = ExternalEventRequest.draft(
                title = shared.title,
                description = shared.description,
                location = shared.location,
                beginMillis = shared.startMillis,
                endMillis = shared.endMillis,
                allDay = shared.allDay,
                rrule = shared.rrule,
                attendees = emptyList(),
                zone = zone,
                today = LocalDate.now(zone),
            ).copy(category = shared.category)
            // ¿Es una actualización de un evento compartido que ya está en esta agenda? Entonces se abre ese, con los
            // cambios, en vez de crear otro.
            lifecycleScope.launch {
                val existing = shared.uid
                    ?.let { SharedEventIds.localIdFor(this@ExternalEventActivity, it) }
                    ?.takeIf { id -> runCatching { events.getEvent(id) }.getOrNull() != null }
                val args = ExternalEventArgs.bundle(eventId = existing ?: -1L, occurrenceEpochDay = -1L, draft = sharedDraft).apply {
                    putBoolean(SHARED_FLAG, true)
                    shared.uid?.let { putString(SHARED_UID, it) }
                    putBoolean(SHARED_UPDATE, existing != null)
                }
                show(args, sharedDraft, editing = existing != null, source = null, shared = true)
            }
            return
        }

        val begin = current.longExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME)
        val draft = ExternalEventRequest.draft(
            title = current.textExtra(CalendarContract.Events.TITLE),
            description = current.textExtra(CalendarContract.Events.DESCRIPTION),
            location = current.textExtra(CalendarContract.Events.EVENT_LOCATION),
            beginMillis = begin,
            endMillis = current.longExtra(CalendarContract.EXTRA_EVENT_END_TIME),
            allDay = current.booleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY),
            rrule = current.textExtra(CalendarContract.Events.RRULE),
            attendees = current.textListExtra(Intent.EXTRA_EMAIL),
            zone = zone,
            today = LocalDate.now(zone),
        )

        val deviceEventId = existingDeviceEventId(current.data)
        if (deviceEventId == null) {
            show(ExternalEventArgs.bundle(eventId = -1L, occurrenceEpochDay = -1L, draft = draft), draft, editing = false, source = source)
            return
        }
        // EDIT de un evento concreto del calendario del móvil: solo se puede si WakeAgenda ya lo tiene (importado o
        // copiado desde aquí); si no, guardarlo crearía un duplicado.
        lifecycleScope.launch {
            val match = runCatching { findInWakeAgenda(deviceEventId, begin, zone) }.getOrNull()
            if (match == null) {
                Toast.makeText(
                    this@ExternalEventActivity,
                    tr(
                        "Ese evento no está en WakeAgenda. Ábrelo en el calendario donde se creó.",
                        "That event isn’t in WakeAgenda. Open it in the calendar where it was created.",
                        "Cet événement n’est pas dans WakeAgenda. Ouvre-le dans le calendrier où il a été créé.",
                        "Dieser Termin ist nicht in WakeAgenda. Öffne ihn im Kalender, in dem er erstellt wurde.",
                        "Questo evento non è in WakeAgenda. Aprilo nel calendario in cui è stato creato.",
                        "この予定は WakeAgenda にありません。作成したカレンダーで開いてください。",
                    ),
                    Toast.LENGTH_LONG,
                ).show()
                setResult(RESULT_CANCELED)
                finish()
            } else {
                show(ExternalEventArgs.bundle(match.first, match.second, draft), draft, editing = true, source = source)
            }
        }
    }

    private fun show(args: Bundle, draft: ExternalEventDraft?, editing: Boolean, source: SourceApp?, shared: Boolean = false) {
        // El formulario solo recibe los datos ya revisados, nunca los extras tal cual los manda la otra app
        // (así no puede colarle, por ejemplo, el «id» de otro evento).
        setIntent(Intent(intent).replaceExtras(args))
        setContent {
            val mode by userPrefs.themeMode.collectAsStateWithLifecycle()
            val dark = mode.isDark()
            SyncSystemBars(dark)
            WakeAgendaTheme(darkTheme = dark, themeMode = mode) {
                AppBackground(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
                        EventEditScreen(
                            onClose = {
                                setResult(RESULT_CANCELED)
                                finish()
                            },
                            onSaved = {
                                Toast.makeText(
                                    this@ExternalEventActivity,
                                    tr(
                                        "Guardado en WakeAgenda",
                                        "Saved to WakeAgenda",
                                        "Enregistré dans WakeAgenda",
                                        "In WakeAgenda gespeichert",
                                        "Salvato in WakeAgenda",
                                        "WakeAgenda に保存しました",
                                    ),
                                    Toast.LENGTH_SHORT,
                                ).show()
                                setResult(RESULT_OK)
                                finish()
                            },
                            showAdOnSave = false,
                            header = { ExternalSourceCard(source, draft, editing, shared) },
                        )
                    }
                }
            }
        }
    }

    /** Nombre e icono de la app que pidió añadir el evento (Android solo los deja ver en algunos casos). */
    private fun sourceApp(): SourceApp? {
        val pkg = (callingPackage ?: referrer?.takeIf { it.scheme == "android-app" }?.host)
            ?.takeIf { it.isNotBlank() && it != packageName && it !in SYSTEM_CHOOSERS }
            ?: return null
        return runCatching {
            val info = packageManager.getApplicationInfo(pkg, 0)
            SourceApp(
                label = packageManager.getApplicationLabel(info).toString().takeIf { it.isNotBlank() },
                icon = packageManager.getApplicationIcon(info).toBitmap(144, 144).asImageBitmap(),
            )
        }.getOrDefault(SourceApp(label = null, icon = null))
    }

    /** El evento de WakeAgenda que corresponde a uno del móvil: importado de allí, o copiado desde aquí. */
    private suspend fun findInWakeAgenda(deviceEventId: Long, beginMillis: Long?, zone: ZoneId): Pair<Long, Long>? {
        val imported = events.getImported()
        val event = beginMillis?.let { b -> imported.firstOrNull { it.externalId == "cal:$deviceEventId:$b" } }
            ?: imported.firstOrNull { it.externalId == CalendarImport.seriesExternalId(deviceEventId) }
            ?: imported.firstOrNull { CalendarImport.deviceEventIdOf(it.externalId) == deviceEventId }
            ?: events.getLinked().firstOrNull { e ->
                CalendarExport.parseLinks(e.calendarLinks).any { it.deviceEventId == deviceEventId }
            }
            ?: return null
        // En una serie se abre la fecha concreta que pide la otra app.
        val occurrence = beginMillis
            ?.takeIf { event.repeat != EventRepeat.NONE && it > 0 }
            ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }
            ?: -1L
        return event.id to occurrence
    }
}

/** Marcas en los argumentos del formulario: viene de un enlace de evento compartido (y es una actualización). */
private const val SHARED_FLAG = "ext_shared_link"
const val SHARED_UID = "ext_share_uid"
const val SHARED_UPDATE = "ext_share_update"

/** App de origen; [label] e [icon] son null cuando Android no deja verla (la mayoría de las veces). */
internal data class SourceApp(val label: String?, val icon: ImageBitmap?)

/** El propio Android (el selector de apps), que no es quien pide añadir el evento. */
private val SYSTEM_CHOOSERS = setOf("android", "com.android.intentresolver")

/** `content://com.android.calendar/events/<id>` → id; null si la otra app pide un evento nuevo. */
private fun existingDeviceEventId(uri: Uri?): Long? {
    if (uri == null || uri.scheme != "content" || uri.authority != CalendarContract.AUTHORITY) return null
    val segments = uri.pathSegments
    return if (segments.size == 2 && segments[0] == "events") segments[1].toLongOrNull()?.takeIf { it > 0 } else null
}

// Cada app manda los extras a su manera (Long, Int o texto; correos como texto o lista). Un extra que no se pueda
// leer se ignora en vez de cerrar la app.
@Suppress("DEPRECATION")
private fun Intent.rawExtra(key: String): Any? = runCatching { extras?.get(key) }.getOrNull()

private fun Intent.longExtra(key: String): Long? = when (val v = rawExtra(key)) {
    is Long -> v
    is Int -> v.toLong()
    is String -> v.trim().toLongOrNull()
    else -> null
}

private fun Intent.booleanExtra(key: String): Boolean = when (val v = rawExtra(key)) {
    is Boolean -> v
    is String -> v.trim().equals("true", ignoreCase = true) || v.trim() == "1"
    is Int -> v != 0
    else -> false
}

private fun Intent.textExtra(key: String): String? = (rawExtra(key) as? CharSequence)?.toString()

private fun Intent.textListExtra(key: String): List<String> = when (val v = rawExtra(key)) {
    is CharSequence -> listOf(v.toString())
    is Array<*> -> v.filterIsInstance<CharSequence>().map { it.toString() }
    is Collection<*> -> v.filterIsInstance<CharSequence>().map { it.toString() }
    else -> emptyList()
}

/** Tarjeta grande bajo «Crear evento»: de dónde viene, qué hacer y, si hace falta, qué se ha tenido que adaptar. */
@Composable
private fun ExternalSourceCard(source: SourceApp?, draft: ExternalEventDraft?, editing: Boolean, shared: Boolean = false) {
    val label = source?.label
    SoftCard(borderColor = Blue.copy(alpha = 0.35f)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val icon = source?.icon
                if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = null,
                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)),
                    )
                } else {
                    IconBadge(Icons.Rounded.EventAvailable, tint = Blue, background = BlueSoft, size = 52.dp)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (shared && editing) tr("Actualización de un evento", "Event update", "Mise à jour d’un événement", "Terminaktualisierung", "Aggiornamento di un evento", "予定の更新")
                        else if (shared) tr("Te han compartido un evento", "Someone shared an event with you", "On t’a partagé un événement", "Jemand hat einen Termin mit dir geteilt", "Ti hanno condiviso un evento", "予定が共有されました")
                        else if (label != null) tr("Desde $label", "From $label", "Depuis $label", "Von $label", "Da $label", "${label} から")
                        else tr("Desde otra app", "From another app", "Depuis une autre app", "Von einer anderen App", "Da un’altra app", "別のアプリから"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        if (shared && editing) tr(
                            "Ya tienes este evento: son los datos nuevos que te han enviado. Revísalos y pulsa «Guardar evento» para actualizarlo.",
                            "You already have this event: these are the new details you were sent. Check them and tap “Save event” to update it.",
                            "Tu as déjà cet événement : voici les nouvelles informations reçues. Vérifie-les et appuie sur « Enregistrer l’événement » pour le mettre à jour.",
                            "Du hast diesen Termin schon: Das sind die neuen Angaben, die du bekommen hast. Prüfe sie und tippe auf „Termin speichern“, um ihn zu aktualisieren.",
                            "Hai già questo evento: questi sono i nuovi dati ricevuti. Controllali e tocca «Salva evento» per aggiornarlo.",
                            "この予定はすでにあります。送られてきた新しい内容を確認し「予定を保存」をタップして更新してください。",
                        ) else if (shared) tr(
                            "Revisa los datos y pulsa «Guardar evento» para añadirlo a tu agenda. Si quien te lo envió lo cambia y te lo reenvía, se actualizará.",
                            "Check the details and tap “Save event” to add it to your agenda. If the sender changes it and sends it again, it will update.",
                            "Vérifie les informations et appuie sur « Enregistrer l’événement » pour l’ajouter à ton agenda. Si l’expéditeur le modifie et te le renvoie, il sera mis à jour.",
                            "Prüfe die Angaben und tippe auf „Termin speichern“, um ihn in deine Agenda zu übernehmen. Ändert der Absender ihn und schickt ihn erneut, wird er aktualisiert.",
                            "Controlla i dati e tocca «Salva evento» per aggiungerlo alla tua agenda. Se chi te l’ha inviato lo modifica e te lo rimanda, si aggiornerà.",
                            "内容を確認し「予定を保存」をタップしてアジェンダに追加してください。送信者が変更して再送すると、更新されます。",
                        ) else if (editing) tr(
                            "Este evento ya está en tu agenda: revisa los cambios y pulsa «Guardar evento».",
                            "This event is already in your agenda: check the changes and tap “Save event”.",
                            "Cet événement est déjà dans ton agenda : vérifie les modifications et appuie sur « Enregistrer l’événement ».",
                            "Dieser Termin ist schon in deiner Agenda: Prüfe die Änderungen und tippe auf „Termin speichern“.",
                            "Questo evento è già nella tua agenda: controlla le modifiche e tocca «Salva evento».",
                            "この予定はすでにアジェンダにあります。変更内容を確認して「予定を保存」をタップしてください。",
                        ) else tr(
                            "Revisa los datos y pulsa «Guardar evento».",
                            "Check the details and tap “Save event”.",
                            "Vérifie les informations et appuie sur « Enregistrer l’événement ».",
                            "Prüfe die Angaben und tippe auf „Termin speichern“.",
                            "Controlla i dati e tocca «Salva evento».",
                            "内容を確認して「予定を保存」をタップしてください。",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!editing && draft?.allDay == true) {
                Note(tr(
                    "Era un evento de todo el día: se coloca a las 9:00, como los que importas del calendario.",
                    "It was an all-day event: it’s placed at 9:00, like the ones you import from your calendar.",
                    "C’était un événement d’une journée entière : il est placé à 9 h, comme ceux que tu importes du calendrier.",
                    "Es war ein ganztägiger Termin: Er wird auf 9:00 Uhr gelegt, wie die aus dem Kalender importierten.",
                    "Era un evento di tutto il giorno: viene messo alle 9:00, come quelli che importi dal calendario.",
                    "終日の予定でした。カレンダーから取り込んだ予定と同じく 9:00 に配置しています。",
                ))
            }
            if (!editing && draft?.repeatDropped == true) {
                Note(tr(
                    "La repetición que pedía la app no está disponible en WakeAgenda: se guardará sin repetir. Puedes elegir otra más abajo.",
                    "The repeat the app asked for isn’t available in WakeAgenda: it will be saved without repeating. You can pick another one below.",
                    "La répétition demandée par l’app n’existe pas dans WakeAgenda : il sera enregistré sans répétition. Tu peux en choisir une autre plus bas.",
                    "Die von der App gewünschte Wiederholung gibt es in WakeAgenda nicht: Er wird ohne Wiederholung gespeichert. Weiter unten kannst du eine andere wählen.",
                    "La ripetizione richiesta dall’app non è disponibile in WakeAgenda: verrà salvato senza ripetizione. Puoi sceglierne un’altra più in basso.",
                    "アプリが指定した繰り返しは WakeAgenda では使えないため、繰り返しなしで保存されます。下で別の繰り返しを選べます。",
                ))
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Rounded.Info, contentDescription = null, tint = Amber, modifier = Modifier.size(22.dp).padding(top = 1.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
