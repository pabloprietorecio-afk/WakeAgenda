package com.wakeagenda.app.ui.agenda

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
                    Text("Sin eventos este día.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(
                        Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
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
                BigButton("Cerrar", onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}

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
                        .verticalScroll(rememberScrollState()),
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
                    DetailLine(
                        Icons.Rounded.Notifications,
                        "Aviso: " + (ReminderOptions.presets.firstOrNull { it.first == event.reminderMinutes }?.second ?: "${event.reminderMinutes} min antes"),
                        accent,
                    )
                    if (event.description.isNotBlank()) DetailLine(Icons.Rounded.Subject, event.description, accent)
                    event.weatherCode?.let { code ->
                        val visual = weatherVisual(code)
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(visual.icon, contentDescription = null, tint = visual.tint, modifier = Modifier.size(30.dp))
                                Text(
                                    "  ${visual.label}" + (event.weatherTempC?.let { " · $it°" } ?: ""),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            event.weatherAdvice?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("Editar", onEdit, Modifier.weight(1f), ButtonStyle.Blue, Icons.Rounded.Edit, compact = true)
                    BigButton("Cerrar", onDismiss, Modifier.weight(1f), ButtonStyle.Orange, compact = true)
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
