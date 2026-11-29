package com.wakeagenda.app.ui.agenda

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import com.wakeagenda.app.ui.components.skyKindFor
import com.wakeagenda.app.ui.components.sceneColors
import com.wakeagenda.app.ui.components.WeatherScene
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import com.wakeagenda.app.ui.components.IconActionButton
import com.wakeagenda.app.ui.components.NavDestination
import com.wakeagenda.app.ui.components.NavigateButton
import com.wakeagenda.app.ui.theme.ErrorRed
import com.wakeagenda.app.ui.theme.Orange
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Subject
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.endTimeMillis
import com.wakeagenda.app.domain.model.dayCount
import com.wakeagenda.app.domain.model.isMultiDay
import com.wakeagenda.app.ui.components.accentColor
import com.wakeagenda.app.domain.model.ReminderOptions
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.style
import com.wakeagenda.app.ui.components.weatherVisual
import com.wakeagenda.app.ui.util.longLabel
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventListing
import com.wakeagenda.app.domain.model.EventSchedule
import com.wakeagenda.app.domain.model.ScheduleRow
import com.wakeagenda.app.ui.components.scrollIndicator
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.History
import java.time.Instant
import androidx.compose.material.icons.rounded.Repeat
import com.wakeagenda.app.domain.model.Recurrence
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

private fun Event.time(): String =
    Instant.ofEpochMilli(startMillis).atZone(com.wakeagenda.app.domain.model.EventTime.displayZone(this)).toLocalTime().format(timeFmt)

/** «17:00 – 18:00» (sin hora de fin indicada, la duración por defecto es de una hora). */
internal fun Event.timeRange(): String {
    // Todo el día o de varios días: «Todo el día» o el rango completo con fechas.
    if (allDay || isMultiDay()) {
        return if (allDay && dayCount() == 1) tr("Todo el día", "All day", "Toute la journée", "Ganztägig", "Tutto il giorno", "終日") else whenLabel(this)
    }
    val end = Instant.ofEpochMilli(endTimeMillis).atZone(com.wakeagenda.app.domain.model.EventTime.displayZone(this)).toLocalTime().format(timeFmt)
    return "${time()} – $end" + com.wakeagenda.app.domain.model.EventTime.suffix(this)
}

/**
 * Eventos de un día en una ventana. Cada uno sale ya con su ficha completa (la misma que al abrirlo): con un solo
 * evento es la ficha tal cual y con varios se apilan, con «Editar» en cada una.
 */
@Composable
fun DayEventsDialog(
    date: LocalDate,
    events: List<Event>,
    onEdit: (Event) -> Unit,
    onDelete: (Event, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sorted = events.sortedBy { it.startMillis }
    var pendingDelete by remember { mutableStateOf<Event?>(null) }
    pendingDelete?.let { ev ->
        DeleteEventPrompt(
            event = ev,
            onConfirm = { whole ->
                pendingDelete = null
                onDelete(ev, whole)
                // Con un solo evento la ventana no tiene más que mostrar.
                if (sorted.size <= 1) onDismiss()
            },
            onDismiss = { pendingDelete = null },
        )
    }
    if (sorted.size == 1) {
        EventDetailDialog(
            sorted.first(),
            onEdit = { onEdit(sorted.first()) },
            onDismiss = onDismiss,
            onDelete = { pendingDelete = sorted.first() },
        )
        return
    }
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(date.longLabel(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                if (sorted.isEmpty()) {
                    Text(tr(
                        "Sin eventos este día.",
                        "No events this day.",
                        "Aucun événement ce jour-là.",
                        "An diesem Tag gibt es keine Termine.",
                        "Nessun evento in questo giorno.",
                        "この日の予定はありません。",
                    ), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(
                        Modifier.heightIn(max = 520.dp).scrollWithBar(),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        sorted.forEach { event ->
                            val accent = event.accentColor()
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(accent.copy(alpha = 0.08f)),
                            ) {
                                // El dibujo del evento (el mismo de la lista), de fondo y discreto.
                                EventArtBackdrop(event, Modifier.matchParentSize())
                                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    EventDetailBody(event)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        EditIconButton(onClick = { onEdit(event) })
                                        ShareIconButton(event)
                                        DeleteIconButton(onClick = { pendingDelete = event })
                                    }
                                }
                            }
                        }
                    }
                }
                BigButton(tr(
                    "Cerrar",
                    "Close",
                    "Fermer",
                    "Schließen",
                    "Chiudi",
                    "閉じる",
                ), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}

/** Fecha de la primera ocurrencia de una serie (la repetición se describe desde ella, p. ej. «el día 15 de cada mes»). */
private fun firstDate(event: Event): LocalDate = Instant.ofEpochMilli(event.seriesStartMillis.takeIf { it > 0 } ?: event.startMillis).atZone(ZoneId.systemDefault()).toLocalDate()

/** Contenido de la ficha de un evento (categoría, título, cuándo, dónde, aviso y tiempo previsto). */
@Composable
private fun EventDetailBody(event: Event) {
    val accent = event.accentColor()
    val date = Instant.ofEpochMilli(event.startMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(event.category.style().icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(event.category.label, style = MaterialTheme.typography.labelLarge, color = accent)
        }
        Text(event.title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        DetailLine(Icons.Rounded.AccessTime, whenLabel(event), accent)
        // Si va en otra zona, la misma hora en la del móvil: «17:20 en Madrid».
        com.wakeagenda.app.domain.model.EventTime.deviceEquivalent(event)?.let { (time, place) ->
            DetailLine(
                Icons.Rounded.Public,
                tr("$time en $place", "$time in $place", "$time à $place", "$time in $place", "$time a $place", "${place} で ${time}"),
                accent,
            )
        }
        if (event.location.isNotBlank()) {
            // Dirección y, al lado, la brújula para ir con Google Maps, Waze u otra app.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { DetailLine(Icons.Rounded.Place, event.location, accent) }
                Spacer(Modifier.width(10.dp))
                NavigateButton(
                    destination = NavDestination(event.location, event.latitude, event.longitude),
                    size = 56.dp,
                )
            }
        }
        Recurrence.describe(event.repeat, event.repeatEvery, firstDate(event), event.repeatUntilEpochDay)
            ?.let { DetailLine(Icons.Rounded.Repeat, it, accent) }
        DetailLine(
            Icons.Rounded.Notifications,
            tr(
                "Aviso: ",
                "Reminder: ",
                "Rappel\u00A0: ",
                "Erinnerung: ",
                "Promemoria: ",
                "リマインダー：",
            ) + ReminderOptions.summary(event.reminders) +
                if (event.alarmReminder) " · " + tr("con alarma", "with alarm", "avec alarme", "mit Wecker", "con sveglia", "アラームあり") else "",
            accent,
        )
        if (com.wakeagenda.app.calendar.GmailEvents.isFromGmail(event.description)) {
            // Evento creado por Google desde un correo: sin su texto automático, con acceso a Google Calendar.
            val notes = com.wakeagenda.app.calendar.GmailEvents.userNotes(event.description)
            if (notes.isNotBlank()) DetailLine(Icons.Rounded.Subject, notes, accent)
            GmailEventCard(event, accent)
        } else if (event.description.isNotBlank()) {
            DetailLine(Icons.Rounded.Subject, event.description, accent)
        }
        event.weatherCode?.let { code ->
            // Misma escena animada que en la ficha de edición: según el tiempo y la hora del evento.
            val visual = weatherVisual(code)
            val hour = Instant.ofEpochMilli(event.startMillis).atZone(ZoneId.systemDefault()).hour
            val kind = skyKindFor(code)
            val night = hour !in 7..20
            val scene = sceneColors(kind, night)
            val ink = if (scene.dark) Color.White else Color(0xFF1B2440)
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))) {
                WeatherScene(kind, night, date.monthValue in 9..11, Modifier.matchParentSize())
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            visual.icon,
                            contentDescription = null,
                            tint = if (scene.dark) Color.White else visual.tint,
                            modifier = Modifier.size(40.dp),
                        )
                        event.weatherTempC?.let {
                            Text("$it°", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.padding(start = 10.dp))
                        }
                        Text(
                            visual.label,
                            style = MaterialTheme.typography.titleLarge,
                            color = ink,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    event.weatherAdvice?.let {
                        Text(it, style = MaterialTheme.typography.bodyLarge, color = ink)
                    }
                }
            }
        }
    }
}

/** Detalle completo de un evento, con acceso a editarlo. */
@Composable
fun EventDetailDialog(event: Event, onEdit: () -> Unit, onDismiss: () -> Unit, onSnooze: (() -> Unit)? = null, onDelete: (() -> Unit)? = null) {
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box {
                    // El dibujo del evento, de fondo y discreto, detrás de la ficha.
                    EventArtBackdrop(event, Modifier.matchParentSize())
                    Column(Modifier.heightIn(max = 460.dp).scrollWithBar()) { EventDetailBody(event) }
                }
                // Solo si se llega desde el aviso del evento (no al consultar los eventos desde la agenda).
                if (onSnooze != null) {
                    BigButton(
                        text = tr("Suspender aviso…", "Snooze alert…", "Reporter le rappel…", "Erinnerung verschieben…", "Posticipa l’avviso…", "通知をスヌーズ…"),
                        onClick = onSnooze,
                        icon = Icons.Rounded.Snooze,
                        style = ButtonStyle.Soft,
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditIconButton(onClick = onEdit)
                    ShareIconButton(event)
                    if (onDelete != null) DeleteIconButton(onClick = onDelete)
                    BigButton(tr(
                        "Cerrar",
                        "Close",
                        "Fermer",
                        "Schließen",
                        "Chiudi",
                        "閉じる",
                    ), onDismiss, Modifier.weight(1f), ButtonStyle.Orange, compact = true)
                }
            }
        }
    }
}

/** Lápiz azul, solo icono, para editar el evento. */
@Composable
private fun EditIconButton(onClick: () -> Unit) {
    IconActionButton(
        icon = Icons.Rounded.Edit,
        contentDescription = tr("Editar", "Edit", "Modifier", "Bearbeiten", "Modifica", "編集"),
        onClick = onClick,
        style = ButtonStyle.Blue,
    )
}

/**
 * Compartir el evento con cualquiera (WhatsApp, correo…): un texto con el título, la fecha y el lugar, y el enlace que
 * lo añade a su agenda (con WakeAgenda) o lo muestra en la web con opción de añadirlo a otro calendario.
 */
@Composable
private fun ShareIconButton(event: Event) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val label = tr("Compartir evento", "Share event", "Partager l’événement", "Termin teilen", "Condividi evento", "予定を共有")
    IconActionButton(
        icon = Icons.Rounded.Share,
        contentDescription = label,
        onClick = {
            val update = com.wakeagenda.app.agenda.SharedEventIds.wasShared(context, event.id)
            val uid = com.wakeagenda.app.agenda.SharedEventIds.uidFor(context, event.id)
            val text = shareText(event, uid, update)
            com.wakeagenda.app.agenda.SharedEventIds.markShared(context, event.id)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_SUBJECT, event.title)
                .putExtra(android.content.Intent.EXTRA_TEXT, text)
            runCatching { context.startActivity(android.content.Intent.createChooser(send, label)) }
        },
        style = ButtonStyle.Green,
    )
}

/** «📅 Cena con Ana · Viernes, 16 de mayo · 21:00 – 22:00 · 📍 Casa Lucio» + el enlace para añadirlo. */
private fun shareText(event: Event, uid: String, update: Boolean): String {
    val shared = com.wakeagenda.app.agenda.EventShareLink.fromEvent(event, uid = uid)
    val zone = com.wakeagenda.app.domain.model.EventTime.displayZone(event)
    val day = Instant.ofEpochMilli(event.startMillis).atZone(zone).toLocalDate()
    val lines = buildList {
        if (update) add("🔄 " + tr("Evento actualizado", "Updated event", "Événement mis à jour", "Aktualisierter Termin", "Evento aggiornato", "予定が更新されました"))
        add("📅 " + event.title)
        add(day.longLabel() + " · " + event.timeRange())
        if (event.location.isNotBlank()) add("📍 " + event.location.trim())
        add("")
        add(if (update) tr(
            "Actualízalo en tu agenda:",
            "Update it in your agenda:",
            "Mets-le à jour dans ton agenda :",
            "Aktualisiere ihn in deiner Agenda:",
            "Aggiornalo nella tua agenda:",
            "アジェンダで更新：",
        ) else tr(
            "Añádelo a tu agenda:",
            "Add it to your agenda:",
            "Ajoute-le à ton agenda :",
            "Füge ihn deiner Agenda hinzu:",
            "Aggiungilo alla tua agenda:",
            "アジェンダに追加：",
        ))
        add(com.wakeagenda.app.agenda.EventShareLink.url(shared))
    }
    return lines.joinToString("\n")
}

/** Papelera roja, solo icono, para borrar un evento sin entrar en su edición. */
@Composable
private fun DeleteIconButton(onClick: () -> Unit) {
    IconActionButton(
        icon = Icons.Rounded.Delete,
        contentDescription = tr("Borrar evento", "Delete event", "Supprimer l’événement", "Termin löschen", "Elimina evento", "予定を削除"),
        onClick = onClick,
    )
}

/**
 * Pide confirmación antes de borrar [event]. Si forma parte de una serie ofrece borrar solo esa ocurrencia o toda la
 * serie; [onConfirm] recibe `true` para toda la serie (o para un evento suelto).
 */
@Composable
internal fun DeleteEventPrompt(event: Event, onConfirm: (wholeSeries: Boolean) -> Unit, onDismiss: () -> Unit) {
    if (event.repeat != com.wakeagenda.app.domain.model.EventRepeat.NONE) {
        DeleteSeriesDialog(
            date = Instant.ofEpochMilli(event.startMillis).atZone(ZoneId.systemDefault()).toLocalDate(),
            onThisOne = { onConfirm(false) },
            onWholeSeries = { onConfirm(true) },
            onDismiss = onDismiss,
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("¿Borrar este evento?", "Delete this event?", "Supprimer cet événement ?", "Diesen Termin löschen?", "Eliminare questo evento?", "この予定を削除しますか？")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(event.title)
                if (event.externalId?.startsWith("cal:") == true) {
                    Text(
                        tr(
                            "También se borrará del calendario original del móvil.",
                            "It will also be deleted from the original calendar on your phone.",
                            "Il sera aussi supprimé du calendrier d’origine du téléphone.",
                            "Er wird auch aus dem ursprünglichen Kalender des Handys gelöscht.",
                            "Verrà eliminato anche dal calendario originale del telefono.",
                            "スマホの元のカレンダーからも削除されます。",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(true) }) {
                Text(tr("Borrar", "Delete", "Supprimer", "Löschen", "Elimina", "削除"), style = MaterialTheme.typography.titleMedium, color = ErrorRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"), style = MaterialTheme.typography.titleMedium)
            }
        },
    )
}

@Composable
private fun DetailLine(icon: ImageVector, text: String, tint: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(top = 2.dp).size(22.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 10.dp))
    }
}

/** Al borrar un evento que se repite: solo la ocurrencia de [date] o toda la serie. */
@Composable
fun DeleteSeriesDialog(date: LocalDate, onThisOne: () -> Unit, onWholeSeries: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    tr("¿Qué quieres borrar?", "What do you want to delete?", "Que voulez-vous supprimer ?", "Was möchtest du löschen?", "Cosa vuoi eliminare?", "何を削除しますか？"),
                    style = MaterialTheme.typography.titleLarge,
                )
                BigButton(
                    text = tr("Solo este evento", "Only this event", "Uniquement cet événement", "Nur dieses Ereignis", "Solo questo evento", "この予定のみ") +
                        " (" + date.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)) + ")",
                    onClick = onThisOne,
                    icon = Icons.Rounded.Delete,
                    modifier = Modifier.fillMaxWidth(),
                )
                BigButton(
                    text = tr("Toda la serie", "The whole series", "Toute la série", "Die ganze Serie", "Tutta la serie", "シリーズ全体"),
                    onClick = onWholeSeries,
                    icon = Icons.Rounded.Delete,
                    style = ButtonStyle.Soft,
                    modifier = Modifier.fillMaxWidth(),
                )
                BigButton(
                    text = tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"),
                    onClick = onDismiss,
                    style = ButtonStyle.Soft,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Ventana con todos los eventos ordenados por fecha (agrupados por día), con un desplegable para filtrar por
 * categoría. Pulsar uno abre su ficha y desde ahí se edita o se borra. Una pulsación larga empieza a marcar eventos
 * (como en las alarmas) para borrar varios de golpe; las series se borran enteras.
 */
@Composable
fun EventListDialog(
    events: List<Event>,
    onEdit: (Event) -> Unit,
    onDelete: (Event, Boolean) -> Unit,
    onDeleteMany: (Set<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    var category by remember { mutableStateOf<EventCategory?>(null) }
    var includePast by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Event?>(null) }
    var pendingDelete by remember { mutableStateOf<Event?>(null) }
    var selected by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmMany by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val zone = ZoneId.systemDefault()
    val list = remember(events, category, includePast, query) {
        EventListing.build(events, System.currentTimeMillis(), zone, category, includePast, query)
    }
    // Solo cuentan los marcados que siguen en la lista (al borrarse otros o cambiar el filtro).
    val visibleIds = list.map { it.id }.toSet()
    val marked = selected.filter { it in visibleIds }.toSet()
    val selecting = marked.isNotEmpty()

    detail?.let { ev ->
        EventDetailDialog(
            ev,
            onEdit = { detail = null; onEdit(ev) },
            onDismiss = { detail = null },
            onDelete = { pendingDelete = ev },
        )
    }
    pendingDelete?.let { ev ->
        DeleteEventPrompt(
            event = ev,
            onConfirm = { whole ->
                pendingDelete = null
                detail = null
                onDelete(ev, whole)
            },
            onDismiss = { pendingDelete = null },
        )
    }
    if (confirmMany) {
        val n = marked.size
        val hasSeries = list.any { it.id in marked && it.repeat != com.wakeagenda.app.domain.model.EventRepeat.NONE }
        AlertDialog(
            onDismissRequest = { confirmMany = false },
            title = {
                Text(
                    if (n == 1) tr("¿Borrar 1 evento?", "Delete 1 event?", "Supprimer 1 événement ?", "1 Termin löschen?", "Eliminare 1 evento?", "1 件の予定を削除しますか？")
                    else tr("¿Borrar $n eventos?", "Delete $n events?", "Supprimer $n événements ?", "$n Termine löschen?", "Eliminare $n eventi?", "${n} 件の予定を削除しますか？"),
                )
            },
            text = {
                Text(
                    tr("Esta acción no se puede deshacer.", "This action cannot be undone.", "Cette action est irréversible.", "Diese Aktion kann nicht rückgängig gemacht werden.", "Questa azione non può essere annullata.", "この操作は元に戻せません。") +
                        if (hasSeries) "\n" + tr(
                            "Los eventos que se repiten se borran enteros, con todas sus fechas.",
                            "Recurring events are deleted entirely, with all their dates.",
                            "Les événements récurrents sont supprimés en entier, avec toutes leurs dates.",
                            "Wiederkehrende Termine werden vollständig mit allen Terminen gelöscht.",
                            "Gli eventi ricorrenti vengono eliminati per intero, con tutte le date.",
                            "繰り返しの予定は、すべての日付ごと削除されます。",
                        ) else "",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteMany(marked)
                    selected = emptySet()
                    confirmMany = false
                }) {
                    Text(tr("Borrar", "Delete", "Supprimer", "Löschen", "Elimina", "削除"), style = MaterialTheme.typography.titleMedium, color = ErrorRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmMany = false }) {
                    Text(tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"), style = MaterialTheme.typography.titleMedium)
                }
            },
        )
    }
    // Con eventos marcados, «atrás» sale de la selección en lugar de cerrar la ventana.
    Dialog(onDismissRequest = { if (selecting) selected = emptySet() else onDismiss() }) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (selecting) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selected = emptySet() }, modifier = Modifier.size(44.dp)) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = tr("Salir de la selección", "Exit selection", "Quitter la sélection", "Auswahl beenden", "Esci dalla selezione", "選択を終了"),
                            )
                        }
                        Text(
                            if (marked.size == 1) tr("1 seleccionado", "1 selected", "1 sélectionné", "1 ausgewählt", "1 selezionato", "1 件選択")
                            else tr("${marked.size} seleccionados", "${marked.size} selected", "${marked.size} sélectionnés", "${marked.size} ausgewählt", "${marked.size} selezionati", "${marked.size} 件選択"),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f).padding(start = 4.dp),
                        )
                        if (marked.size < visibleIds.size) {
                            TextButton(onClick = { selected = visibleIds }) {
                                Text(tr("Todos", "All", "Tous", "Alle", "Tutti", "すべて"), style = MaterialTheme.typography.titleMedium, color = Orange)
                            }
                        }
                    }
                } else {
                    Text(
                        tr("Todos los eventos", "All events", "Tous les événements", "Alle Termine", "Tutti gli eventi", "すべての予定"),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    // Buscador siempre a la vista, de una línea. No se enfoca solo: el teclado sale cuando el usuario lo pulsa.
                    androidx.compose.material3.OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(tr("Buscar por título, lugar o notas", "Search by title, place or notes", "Rechercher par titre, lieu ou notes", "Nach Titel, Ort oder Notizen suchen", "Cerca per titolo, luogo o note", "タイトル、場所、メモで検索"), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                        textStyle = MaterialTheme.typography.titleMedium,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = tr("Borrar texto", "Clear text", "Effacer le texte", "Text löschen", "Cancella testo", "テキストを消去"))
                                }
                            }
                        },
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Si no cabe todo, se acorta la categoría, no «Pasados».
                        Box(Modifier.weight(1f, fill = false)) {
                            ListChip(
                                text = category?.label ?: tr("Todas las categorías", "All categories", "Toutes les catégories", "Alle Kategorien", "Tutte le categorie", "すべてのカテゴリ"),
                                selected = category != null,
                                trailing = Icons.Rounded.ArrowDropDown,
                                onClick = { menuOpen = true },
                            )
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(tr("Todas las categorías", "All categories", "Toutes les catégories", "Alle Kategorien", "Tutte le categorie", "すべてのカテゴリ")) },
                                    onClick = { category = null; menuOpen = false },
                                )
                                EventCategory.entries.forEach { c ->
                                    DropdownMenuItem(text = { Text(c.label) }, onClick = { category = c; menuOpen = false })
                                }
                            }
                        }
                        ListChip(
                            text = tr("Pasados", "Past", "Passés", "Vergangene", "Passati", "過去"),
                            selected = includePast,
                            leading = Icons.Rounded.History,
                            onClick = { includePast = !includePast },
                        )
                    }
                }
                if (list.isEmpty()) {
                    Text(
                        if (query.isNotBlank()) tr("Ningún evento coincide con la búsqueda.", "No events match your search.", "Aucun événement ne correspond à la recherche.", "Kein Termin passt zur Suche.", "Nessun evento corrisponde alla ricerca.", "検索に一致する予定はありません。")
                        else tr("No hay eventos.", "No events.", "Aucun événement.", "Keine Termine.", "Nessun evento.", "予定はありません。"),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    // Formato «Programación»: mes, semanas y días, con la fecha a la izquierda y la línea de «ahora».
                    val today = LocalDate.now(zone)
                    val rows = remember(list) { EventSchedule.build(list, zone, today, System.currentTimeMillis()) }
                    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                    val maxHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.62f).dp
                    androidx.compose.foundation.lazy.LazyColumn(
                        state = listState,
                        // La lista cede el sitio que falte (con el buscador a la vista, en pantallas bajas) para que «Cerrar»
                        // se vea siempre entero.
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = maxHeight).scrollIndicator(listState),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rows.forEach { row ->
                            when (row) {
                                is ScheduleRow.Month -> item(key = "m${row.month}") { MonthBanner(row.month) }
                                is ScheduleRow.Week -> item(key = "w${row.start}") { WeekLabel(row.start, row.end) }
                                is ScheduleRow.Day -> item(key = "d${row.date}") {
                                    ScheduleDay(
                                        date = row.date,
                                        events = row.events,
                                        nowIndex = row.nowIndex,
                                        isToday = row.date == today,
                                        marked = marked,
                                        selecting = selecting,
                                        onOpen = { ev -> detail = ev },
                                        onToggle = { ev -> selected = if (ev.id in marked) marked - ev.id else marked + ev.id },
                                    )
                                }
                            }
                        }
                    }
                }
                if (selecting) {
                    BigButton(
                        text = tr("Borrar (${marked.size})", "Delete (${marked.size})", "Supprimer (${marked.size})", "Löschen (${marked.size})", "Elimina (${marked.size})", "削除（${marked.size}）"),
                        onClick = { confirmMany = true },
                        icon = Icons.Rounded.Delete,
                        style = ButtonStyle.Danger,
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    BigButton(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
                }
            }
        }
    }
}

/** Chip de filtro de la lista de eventos: más bajo que un botón grande, con estado marcado en el color de la app. */
@Composable
private fun ListChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    leading: ImageVector? = null,
    trailing: ImageVector? = null,
) {
    val background = if (selected) com.wakeagenda.app.ui.theme.OrangeSoft else MaterialTheme.colorScheme.surfaceVariant
    val content = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(background)
            .then(if (selected) Modifier.border(1.5.dp, Orange, RoundedCornerShape(22.dp)) else Modifier)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(start = if (leading != null) 12.dp else 16.dp, end = if (trailing != null) 8.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (leading != null) Icon(leading, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
        // El texto es lo que se acorta: los iconos se quedan siempre.
        Text(text, style = MaterialTheme.typography.titleSmall, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (trailing != null) Icon(trailing, contentDescription = null, tint = content, modifier = Modifier.size(24.dp))
    }
}
