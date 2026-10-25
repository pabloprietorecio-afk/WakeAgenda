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
import com.wakeagenda.app.domain.model.ReminderOptions
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.style
import com.wakeagenda.app.ui.components.weatherVisual
import com.wakeagenda.app.ui.util.longLabel
import java.time.Instant
import androidx.compose.material.icons.rounded.Repeat
import com.wakeagenda.app.domain.model.Recurrence
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

private fun Event.time(): String = Instant.ofEpochMilli(startMillis).atZone(ZoneId.systemDefault()).toLocalTime().format(timeFmt)

/** Eventos de un día en una ventana; tocar uno abre su detalle. */
@Composable
fun DayEventsDialog(date: LocalDate, events: List<Event>, onOpenEvent: (Event) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(date.longLabel(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                if (events.isEmpty()) {
                    Text(tr(
                        "Sin eventos este día.",
                        "No events this day.",
                        "Aucun événement ce jour-là.",
                        "An diesem Tag gibt es keine Termine.",
                        "Nessun evento in questo giorno.",
                    ), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(
                        Modifier.heightIn(max = 440.dp).scrollWithBar(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        events.sortedBy { it.startMillis }.forEach { event ->
                            val accent = event.category.style().accent
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(accent.copy(alpha = 0.14f))
                                    .clickable { onOpenEvent(event) },
                            ) {
                                Box(Modifier.width(5.dp).fillMaxHeight().background(accent))
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(event.time(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = accent)
                                    Text(event.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (event.location.isNotBlank()) {
                                        Text(event.location, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                ), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}

/** Fecha de la primera ocurrencia de una serie (la repetición se describe desde ella, p. ej. «el día 15 de cada mes»). */
private fun firstDate(event: Event): LocalDate = Instant.ofEpochMilli(event.seriesStartMillis.takeIf { it > 0 } ?: event.startMillis).atZone(ZoneId.systemDefault()).toLocalDate()

/** Detalle completo de un evento, con acceso a editarlo. */
@Composable
fun EventDetailDialog(event: Event, onEdit: () -> Unit, onDismiss: () -> Unit) {
    val accent = event.category.style().accent
    val date = Instant.ofEpochMilli(event.startMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(
                    Modifier
                        .heightIn(max = 460.dp)
                        .scrollWithBar(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        event.category.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(accent.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                    Text(event.title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                    DetailLine(Icons.Rounded.AccessTime, "${date.longLabel()} · ${event.time()}", accent)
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
                        ) + (ReminderOptions.presets.firstOrNull { it.first == event.reminderMinutes }?.second ?: tr(
                            "${event.reminderMinutes} min antes",
                            "${event.reminderMinutes} min before",
                            "${event.reminderMinutes} min avant",
                            "${event.reminderMinutes} Min. vorher",
                            "${event.reminderMinutes} min prima",
                        )),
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
