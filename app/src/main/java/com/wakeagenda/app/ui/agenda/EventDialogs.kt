package com.wakeagenda.app.ui.agenda

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import com.wakeagenda.app.ui.components.skyKindFor
import com.wakeagenda.app.ui.components.sceneColors
import com.wakeagenda.app.ui.components.WeatherScene
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Place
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
import java.time.Instant
import androidx.compose.material.icons.rounded.Repeat
import com.wakeagenda.app.domain.model.Recurrence
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

private fun Event.time(): String = Instant.ofEpochMilli(startMillis).atZone(ZoneId.systemDefault()).toLocalTime().format(timeFmt)

/** «17:00 – 18:00» (sin hora de fin indicada, la duración por defecto es de una hora). */
internal fun Event.timeRange(): String {
    val end = Instant.ofEpochMilli(endTimeMillis).atZone(ZoneId.systemDefault()).toLocalTime().format(timeFmt)
    return "${time()} – $end"
}

/**
 * Eventos de un día en una ventana. Cada uno sale ya con su ficha completa (la misma que al abrirlo): con un solo
 * evento es la ficha tal cual y con varios se apilan, con «Editar» en cada una.
 */
@Composable
fun DayEventsDialog(date: LocalDate, events: List<Event>, onEdit: (Event) -> Unit, onDismiss: () -> Unit) {
    val sorted = events.sortedBy { it.startMillis }
    if (sorted.size == 1) {
        EventDetailDialog(sorted.first(), onEdit = { onEdit(sorted.first()) }, onDismiss = onDismiss)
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
                    ), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(
                        Modifier.heightIn(max = 520.dp).scrollWithBar(),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        sorted.forEach { event ->
                            val accent = event.category.style().accent
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(accent.copy(alpha = 0.08f))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                EventDetailBody(event)
                                BigButton(tr(
                                    "Editar",
                                    "Edit",
                                    "Modifier",
                                    "Bearbeiten",
                                    "Modifica",
                                ), { onEdit(event) }, Modifier.fillMaxWidth(), ButtonStyle.Blue, Icons.Rounded.Edit, compact = true)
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
    val accent = event.category.style().accent
    val date = Instant.ofEpochMilli(event.startMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            event.category.label,
            style = MaterialTheme.typography.labelLarge,
            color = accent,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
        )
        Text(event.title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        DetailLine(Icons.Rounded.AccessTime, "${date.longLabel()} · ${event.timeRange()}", accent)
        if (event.location.isNotBlank()) DetailLine(Icons.Rounded.Place, event.location, accent)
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
            ) + ReminderOptions.summary(event.reminders),
            accent,
        )
        if (event.description.isNotBlank()) DetailLine(Icons.Rounded.Subject, event.description, accent)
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
fun EventDetailDialog(event: Event, onEdit: () -> Unit, onDismiss: () -> Unit, onSnooze: (() -> Unit)? = null) {
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.heightIn(max = 460.dp).scrollWithBar()) { EventDetailBody(event) }
                // Solo si se llega desde el aviso del evento (no al consultar los eventos desde la agenda).
                if (onSnooze != null) {
                    BigButton(
                        text = tr("Suspender aviso…", "Snooze alert…", "Reporter le rappel…", "Erinnerung verschieben…", "Posticipa l’avviso…"),
                        onClick = onSnooze,
                        icon = Icons.Rounded.Snooze,
                        style = ButtonStyle.Soft,
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton(tr(
                        "Editar",
                        "Edit",
                        "Modifier",
                        "Bearbeiten",
                        "Modifica",
                    ), onEdit, Modifier.weight(1f), ButtonStyle.Blue, Icons.Rounded.Edit, compact = true)
                    BigButton(tr(
                        "Cerrar",
                        "Close",
                        "Fermer",
                        "Schließen",
                        "Chiudi",
                    ), onDismiss, Modifier.weight(1f), ButtonStyle.Orange, compact = true)
                }
            }
        }
    }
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
                    tr("¿Qué quieres borrar?", "What do you want to delete?", "Que voulez-vous supprimer ?", "Was möchtest du löschen?", "Cosa vuoi eliminare?"),
                    style = MaterialTheme.typography.titleLarge,
                )
                BigButton(
                    text = tr("Solo este evento", "Only this event", "Uniquement cet événement", "Nur dieses Ereignis", "Solo questo evento") +
                        " (" + date.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)) + ")",
                    onClick = onThisOne,
                    icon = Icons.Rounded.Delete,
                    modifier = Modifier.fillMaxWidth(),
                )
                BigButton(
                    text = tr("Toda la serie", "The whole series", "Toute la série", "Die ganze Serie", "Tutta la serie"),
                    onClick = onWholeSeries,
                    icon = Icons.Rounded.Delete,
                    style = ButtonStyle.Soft,
                    modifier = Modifier.fillMaxWidth(),
                )
                BigButton(
                    text = tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla"),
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
 * categoría. Pulsar uno abre su ficha y desde ahí se edita.
 */
@Composable
fun EventListDialog(events: List<Event>, onEdit: (Event) -> Unit, onDismiss: () -> Unit) {
    var category by remember { mutableStateOf<EventCategory?>(null) }
    var includePast by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<Event?>(null) }
    val zone = ZoneId.systemDefault()
    val list = remember(events, category, includePast) {
        EventListing.build(events, System.currentTimeMillis(), zone, category, includePast)
    }
    detail?.let { ev ->
        EventDetailDialog(ev, onEdit = { detail = null; onEdit(ev) }, onDismiss = { detail = null })
    }
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tr("Todos los eventos", "All events", "Tous les événements", "Alle Termine", "Tutti gli eventi"),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Box {
                    BigButton(
                        text = category?.label ?: tr("Todas las categorías", "All categories", "Toutes les catégories", "Alle Kategorien", "Tutte le categorie"),
                        onClick = { menuOpen = true },
                        style = ButtonStyle.Soft,
                        compact = true,
                        dropdown = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(tr("Todas las categorías", "All categories", "Toutes les catégories", "Alle Kategorien", "Tutte le categorie")) },
                            onClick = { category = null; menuOpen = false },
                        )
                        EventCategory.entries.forEach { c ->
                            DropdownMenuItem(text = { Text(c.label) }, onClick = { category = c; menuOpen = false })
                        }
                    }
                }
                BigButton(
                    text = if (includePast) tr("Ocultar pasados", "Hide past events", "Masquer les passés", "Vergangene ausblenden", "Nascondi passati")
                    else tr("Mostrar pasados", "Show past events", "Afficher les passés", "Vergangene anzeigen", "Mostra passati"),
                    onClick = { includePast = !includePast },
                    style = ButtonStyle.Soft,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (list.isEmpty()) {
                    Text(
                        tr("No hay eventos.", "No events.", "Aucun événement.", "Keine Termine.", "Nessun evento."),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val byDay = list.groupBy { Instant.ofEpochMilli(it.startMillis).atZone(zone).toLocalDate() }
                    Column(Modifier.heightIn(max = 460.dp).scrollWithBar(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        byDay.forEach { (day, items) ->
                            Text(day.longLabel(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            items.forEach { ev ->
                                val accent = ev.category.style().accent
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(accent.copy(alpha = 0.10f))
                                        .clickable { detail = ev }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(ev.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
                                        Text(
                                            ev.timeRange() + " · " + ev.category.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                BigButton(tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi"), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}
