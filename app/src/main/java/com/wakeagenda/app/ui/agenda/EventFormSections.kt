package com.wakeagenda.app.ui.agenda

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventRange
import com.wakeagenda.app.domain.model.EventRangeRules
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.QuickRange
import com.wakeagenda.app.domain.model.Recurrence
import com.wakeagenda.app.domain.model.ReminderOptions
import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.EventColors
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.RangeSide
import com.wakeagenda.app.ui.components.SectionTitle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.appSwitchColors
import com.wakeagenda.app.ui.components.onAccent
import com.wakeagenda.app.ui.components.rangeDateLabel
import com.wakeagenda.app.ui.components.rangeDurationLabel
import com.wakeagenda.app.ui.components.softOf
import com.wakeagenda.app.ui.components.style
import java.time.LocalDate

/** Categoría como desplegable grande: icono y color de la categoría, flecha ▾ y lista con iconos. */
@Composable
internal fun CategoryPicker(selected: EventCategory, onSelect: (EventCategory) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val style = selected.style()
    SoftCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionTitle(tr("Categoría", "Category", "Catégorie", "Kategorie", "Categoria", "カテゴリ"))
            Box {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .clip(RoundedCornerShape(30.dp))
                        .background(style.soft)
                        .clickable(role = Role.DropdownList) { open = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconBadge(style.icon, tint = style.accent, background = MaterialTheme.colorScheme.surface, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(selected.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(30.dp))
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    EventCategory.entries.forEach { category ->
                        val s = category.style()
                        DropdownMenuItem(
                            leadingIcon = { IconBadge(s.icon, tint = s.accent, background = s.soft, size = 36.dp) },
                            text = { Text(category.label, style = MaterialTheme.typography.titleMedium) },
                            trailingIcon = { if (category == selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = s.accent) },
                            onClick = { open = false; onSelect(category) },
                            modifier = Modifier.heightIn(min = 56.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun QuickRange.label(): String = when (this) {
    QuickRange.TODAY -> tr("Hoy", "Today", "Aujourd’hui", "Heute", "Oggi", "今日")
    QuickRange.TOMORROW -> tr("Mañana", "Tomorrow", "Demain", "Morgen", "Domani", "明日")
    QuickRange.WEEKEND -> tr("Fin de semana", "Weekend", "Week-end", "Wochenende", "Weekend", "週末")
    QuickRange.THIS_WEEK -> tr("Esta semana", "This week", "Cette semaine", "Diese Woche", "Questa settimana", "今週")
    QuickRange.NEXT_WEEK -> tr("Próxima semana", "Next week", "Semaine prochaine", "Nächste Woche", "Prossima settimana", "次の週")
}

/**
 * «Cuándo»: atajos de un toque, interruptor de todo el día y las dos filas Desde/Hasta (fecha y hora). Tocar una fila
 * abre la ventana de fecha y hora en ese extremo.
 */
@Composable
internal fun WhenCard(
    range: EventRange,
    accent: Color,
    onQuick: (QuickRange) -> Unit,
    onAllDay: (Boolean) -> Unit,
    onOpen: (RangeSide) -> Unit,
) {
    val active = EventRangeRules.matching(range, LocalDate.now())
    SoftCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(tr("Cuándo", "When", "Quand", "Wann", "Quando", "日時"), Modifier.weight(1f))
                Text(rangeDurationLabel(range), style = MaterialTheme.typography.titleMedium, color = accent)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickRange.entries.forEach { kind ->
                    QuickChip(kind.label(), selected = kind == active, accent = accent) { onQuick(kind) }
                }
            }
            AllDayRow(checked = range.allDay, accent = accent, onChange = onAllDay)
            RangeRow(
                label = tr("Desde", "From", "Du", "Von", "Dal", "開始"),
                date = range.startDate,
                time = range.start.toLocalTime().takeIf { !range.allDay },
                onClick = { onOpen(RangeSide.START) },
            )
            RangeRow(
                label = tr("Hasta", "To", "Au", "Bis", "Al", "終了"),
                date = range.endDate,
                time = range.end.toLocalTime().takeIf { !range.allDay },
                onClick = { onOpen(RangeSide.END) },
            )
        }
    }
}

@Composable
private fun QuickChip(text: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (selected) accent else softOf(accent))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) onAccent(accent) else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun AllDayRow(checked: Boolean, accent: Color, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (checked) softOf(accent) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(role = Role.Switch) { onChange(!checked) }
            .heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = accent, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            tr("Evento de todo el día", "All-day event", "Toute la journée", "Ganztägiger Termin", "Evento di tutto il giorno", "終日の予定"),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onChange, colors = appSwitchColors(accent))
    }
}

/** Una fila «Desde» o «Hasta»: etiqueta, botón de fecha y (si no es de todo el día) botón de hora. */
@Composable
private fun RangeRow(label: String, date: LocalDate, time: java.time.LocalTime?, onClick: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            BigButton(
                text = rangeDateLabel(date).replaceFirstChar { it.titlecase(appLocale()) },
                onClick = onClick,
                icon = Icons.Rounded.Event,
                style = ButtonStyle.Soft,
                modifier = Modifier.weight(if (time != null) 1.5f else 1f),
            )
            if (time != null) {
                BigButton(
                    text = "%02d:%02d".format(time.hour, time.minute),
                    onClick = onClick,
                    icon = Icons.Rounded.Schedule,
                    style = ButtonStyle.Soft,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Color del evento: el de la categoría (por defecto) o uno de la paleta, con círculos grandes. */
@Composable
internal fun ColorPicker(categoryColor: Color, selected: Int?, onSelect: (Int?) -> Unit) {
    SoftCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(tr("Color", "Colour", "Couleur", "Farbe", "Colore", "色"), Modifier.weight(1f))
                Text(
                    EventColors.swatches.firstOrNull { it.argb == selected }?.name?.invoke()
                        ?: tr("El de la categoría", "Category colour", "Celle de la catégorie", "Farbe der Kategorie", "Quello della categoria", "カテゴリの色"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ColorDot(categoryColor, selected == null, tr("El de la categoría", "Category colour", "Celle de la catégorie", "Farbe der Kategorie", "Quello della categoria", "カテゴリの色"), auto = true) { onSelect(null) }
                EventColors.swatches.forEach { swatch ->
                    ColorDot(Color(swatch.argb), selected == swatch.argb, swatch.name()) { onSelect(swatch.argb) }
                }
            }
        }
    }
}

@Composable
private fun ColorDot(color: Color, selected: Boolean, name: String, auto: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .border(if (selected) 3.dp else 0.dp, if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
            .padding(5.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name; this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        when {
            selected -> Icon(Icons.Rounded.Check, contentDescription = null, tint = onAccent(color), modifier = Modifier.size(24.dp))
            auto -> Text("A", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = onAccent(color))
        }
    }
}

/** Cabecera plegable de «Más opciones», con un resumen de lo que hay dentro para no tener que abrirla. */
@Composable
internal fun MoreOptionsHeader(open: Boolean, summary: String, onToggle: () -> Unit) {
    val rotation by animateFloatAsState(if (open) 180f else 0f, label = "moreArrow")
    SoftCard(onClick = onToggle) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    tr("Más opciones", "More options", "Plus d’options", "Weitere Optionen", "Altre opzioni", "その他のオプション"),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(32.dp).rotate(rotation))
        }
    }
}

/** «Sin ubicación · 15 minutos antes · No se repite · 2 calendarios». */
internal fun moreSummary(state: EventEditState, pick: CalendarPickState): String = buildList {
    add(state.location.trim().ifBlank { tr("Sin ubicación", "No location", "Sans lieu", "Kein Ort", "Nessun luogo", "場所なし") })
    add(ReminderOptions.summary(state.reminders.toList()))
    if (state.repeat != EventRepeat.NONE) add(Recurrence.everyLabel(state.repeat, state.repeatEvery))
    if (!state.imported && pick.loaded && pick.selected.isNotEmpty()) {
        val n = pick.selected.size
        add(if (n == 1) tr("1 calendario", "1 calendar", "1 calendrier", "1 Kalender", "1 calendario", "1 件のカレンダー") else tr("$n calendarios", "$n calendars", "$n calendriers", "$n Kalender", "$n calendari", "${n} 件のカレンダー"))
    }
}.joinToString(" · ")
