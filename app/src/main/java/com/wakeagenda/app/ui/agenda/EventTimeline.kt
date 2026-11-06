package com.wakeagenda.app.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.WeatherBadge
import com.wakeagenda.app.ui.components.weatherVisual
import com.wakeagenda.app.ui.components.style
import com.wakeagenda.app.ui.components.eventStyle
import com.wakeagenda.app.domain.model.isMultiDay
import com.wakeagenda.app.domain.model.endTimeMillis
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Línea de tiempo con hora, punto de color y tarjeta pastel por categoría. */
@Composable
fun EventTimeline(
    events: List<Event>,
    onEventClick: (Event) -> Unit,
    modifier: Modifier = Modifier,
    /** Día que se está viendo: en los de varios días se indica «Día 3 de 10», la entrada o la salida. */
    day: java.time.LocalDate? = null,
) {
    val zone = ZoneId.systemDefault()
    Column(modifier.fillMaxWidth()) {
        events.forEachIndexed { index, event ->
            val style = event.eventStyle()
            val (time, endLabel) = timelineLabels(event, day, zone)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                // Hora en una sola línea, con columna más ancha y más contraste.
                Column(Modifier.width(66.dp).padding(top = 20.dp)) {
                    Text(
                        time,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        endLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(24.dp).padding(top = 24.dp),
                ) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(style.accent))
                    if (index < events.lastIndex) {
                        Box(
                            Modifier
                                .width(2.dp)
                                .weight(1f)
                                .background(MaterialTheme.colorScheme.outline),
                        )
                    }
                }
                Box(
                    Modifier
                        .weight(1f)
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(style.soft)
                        .clickable { onEventClick(event) }
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(style.icon, tint = style.accent, background = MaterialTheme.colorScheme.surface, size = 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                event.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            // En los de varios días, el rango completo (entrada y salida); en los demás, el lugar o la categoría.
                            val sub = if (event.isMultiDay(zone)) {
                                whenLabel(event, zone)
                            } else {
                                // Si va en otra zona, de dónde son las horas («🕐 Canarias · Aeropuerto Tenerife Norte»).
                                val place = event.location.ifBlank { event.category.label }
                                com.wakeagenda.app.domain.model.EventTime.foreignZone(event, zone)?.let { foreign ->
                                    "🕐 " + com.wakeagenda.app.domain.model.EventTime.zoneLabel(foreign) + " · " + place
                                } ?: place
                            }
                            Text(
                                sub,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            event.weatherAdvice?.let {
                                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Top) {
                                    val visual = weatherVisual(event.weatherCode ?: 0)
                                    Icon(
                                        visual.icon,
                                        contentDescription = null,
                                        tint = visual.tint,
                                        modifier = Modifier.size(16.dp).padding(top = 2.dp),
                                    )
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = style.accent,
                                        modifier = Modifier.padding(start = 6.dp),
                                    )
                                }
                            }
                        }
                        if (event.location.isNotBlank()) {
                            WeatherBadge(
                                code = event.weatherCode,
                                tempC = event.weatherTempC,
                                iconSize = 26.dp,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
