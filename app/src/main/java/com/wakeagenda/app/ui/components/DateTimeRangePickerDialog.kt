package com.wakeagenda.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wakeagenda.app.domain.model.EventRange
import com.wakeagenda.app.domain.model.EventRangeRules
import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.agenda.swipeToNavigate
import com.wakeagenda.app.ui.theme.Blue
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** Qué extremo del rango se está eligiendo. */
enum class RangeSide { START, END }

private val weekLettersOf: List<String>
    get() = listOf(
        tr("L", "M", "L", "M", "L"), tr("M", "T", "M", "D", "M"), tr("X", "W", "M", "M", "M"),
        tr("J", "T", "J", "D", "G"), tr("V", "F", "V", "F", "V"), tr("S", "S", "S", "S", "S"), tr("D", "S", "D", "S", "D"),
    )

/** «vie 1 ago 2027» (el año solo si no es el actual). */
fun rangeDateLabel(date: LocalDate): String {
    val pattern = if (date.year == LocalDate.now().year) "EEE d MMM" else "EEE d MMM yyyy"
    return date.format(DateTimeFormatter.ofPattern(pattern, appLocale())).replace(".", "")
}

/** «9 días», «2 h 30 min», «1 h»… */
fun rangeDurationLabel(range: EventRange): String {
    if (range.allDay) {
        val n = range.dayCount
        return if (n == 1) tr("Todo el día", "All day", "Toute la journée", "Ganztägig", "Tutto il giorno")
        else tr("$n días", "$n days", "$n jours", "$n Tage", "$n giorni")
    }
    val minutes = range.duration.toMinutes().coerceAtLeast(0)
    val days = minutes / (24 * 60)
    val h = (minutes % (24 * 60)) / 60
    val m = minutes % 60
    val parts = buildList {
        if (days > 0) add(tr("$days d", "$days d", "$days j", "$days T", "$days g"))
        if (h > 0) add("$h h")
        if (m > 0) add("$m min")
    }
    return parts.joinToString(" ").ifEmpty { "0 min" }
}

/**
 * Ventana a pantalla completa para elegir fecha y hora de inicio y de fin. Arriba, los dos extremos («Desde» y
 * «Hasta») como pestañas grandes; en medio, el calendario del mes con el rango coloreado de forma continua; abajo, la
 * hora y los minutos con botones grandes. Primero se toca el día y después la hora; «Aceptar» siempre está a la vista.
 * Las reglas de [EventRangeRules] evitan en silencio un fin anterior al inicio.
 */
@Composable
fun DateTimeRangePickerDialog(
    initial: EventRange,
    endLinked: Boolean,
    side: RangeSide,
    accent: Color = Blue,
    onDismiss: () -> Unit,
    onConfirm: (range: EventRange, endTouched: Boolean) -> Unit,
) {
    var range by remember { mutableStateOf(initial) }
    var current by remember { mutableStateOf(side) }
    var linked by remember { mutableStateOf(endLinked) }
    var touchedEnd by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(YearMonth.from(if (side == RangeSide.START) initial.startDate else initial.endDate)) }
    val haptics = LocalHapticFeedback.current

    fun pickDate(date: LocalDate) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (current == RangeSide.START) {
            range = EventRangeRules.withStart(range, date.atTime(range.start.toLocalTime()), linked)
        } else {
            range = EventRangeRules.withEnd(range, date.atTime(range.end.toLocalTime()))
            touchedEnd = true
            linked = false
        }
    }

    fun pickTime(time: LocalTime) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (current == RangeSide.START) {
            range = EventRangeRules.withStart(range, range.startDate.atTime(time), linked)
        } else {
            range = EventRangeRules.withEnd(range, range.endDate.atTime(time))
            touchedEnd = true
            linked = false
        }
    }

    fun switchTo(target: RangeSide) {
        current = target
        month = YearMonth.from(if (target == RangeSide.START) range.startDate else range.endDate)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla"), modifier = Modifier.size(30.dp))
                    }
                    Text(
                        tr("Fecha y hora", "Date and time", "Date et heure", "Datum und Uhrzeit", "Data e ora"),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        rangeDurationLabel(range),
                        style = MaterialTheme.typography.titleMedium,
                        color = accent,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }

                // Desde | Hasta: tocar una pestaña cambia lo que se está eligiendo.
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SideTab(
                        label = tr("Desde", "From", "Du", "Von", "Dal"),
                        date = range.startDate,
                        time = range.start.toLocalTime().takeIf { !range.allDay },
                        selected = current == RangeSide.START,
                        accent = accent,
                        onClick = { switchTo(RangeSide.START) },
                        modifier = Modifier.weight(1f),
                    )
                    SideTab(
                        label = tr("Hasta", "To", "Au", "Bis", "Al"),
                        date = range.endDate,
                        time = range.end.toLocalTime().takeIf { !range.allDay },
                        selected = current == RangeSide.END,
                        accent = accent,
                        onClick = { switchTo(RangeSide.END) },
                        modifier = Modifier.weight(1f),
                    )
                }

                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Spacer(Modifier.height(4.dp))
                    MonthGrid(
                        month = month,
                        range = range,
                        side = current,
                        accent = accent,
                        onPrev = { month = month.minusMonths(1) },
                        onNext = { month = month.plusMonths(1) },
                        onPick = ::pickDate,
                    )
                    AnimatedVisibility(visible = !range.allDay) {
                        TimeChooser(
                            side = current,
                            range = range,
                            accent = accent,
                            onPick = ::pickTime,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (current == RangeSide.START) {
                        BigButton(
                            text = tr("Siguiente: Hasta", "Next: To", "Suivant : Au", "Weiter: Bis", "Avanti: Al"),
                            onClick = { switchTo(RangeSide.END) },
                            style = ButtonStyle.Soft,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    BigButton(
                        text = tr("Aceptar", "OK", "OK", "OK", "OK"),
                        onClick = { onConfirm(range, touchedEnd) },
                        icon = Icons.Rounded.Done,
                        style = ButtonStyle.Blue,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SideTab(
    label: String,
    date: LocalDate,
    time: LocalTime?,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(22.dp)
    val background by animateColorAsState(if (selected) softOf(accent) else MaterialTheme.colorScheme.surface, label = "sideTab")
    Column(
        modifier
            .clip(shape)
            .background(background)
            .border(if (selected) 2.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), shape)
            .clickable(role = Role.Tab, onClick = onClick)
            .heightIn(min = 80.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            rangeDateLabel(date).replaceFirstChar { it.titlecase(appLocale()) },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (time != null) {
            Text("%02d:%02d".format(time.hour, time.minute), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    range: EventRange,
    side: RangeSide,
    accent: Color,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val today = LocalDate.now()
    val band = softOf(accent)
    SoftCard(contentPadding = 10.dp) {
        Column(Modifier.fillMaxWidth().swipeMonths(onPrev, onNext)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrev, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = tr("Mes anterior", "Previous month", "Mois précédent", "Vorheriger Monat", "Mese precedente"), modifier = Modifier.size(32.dp))
                }
                Text(
                    month.month.getDisplayName(TextStyle.FULL_STANDALONE, appLocale()).replaceFirstChar { it.titlecase(appLocale()) } + " " + month.year,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = tr("Mes siguiente", "Next month", "Mois suivant", "Nächster Monat", "Mese successivo"), modifier = Modifier.size(32.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                weekLettersOf.forEach {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                }
            }
            val blanks = month.atDay(1).dayOfWeek.value - 1
            val rows = (blanks + month.lengthOfMonth() + 6) / 7
            val start = range.startDate
            val end = range.endDate
            repeat(rows) { row ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { col ->
                        val day = row * 7 + col - blanks + 1
                        if (day < 1 || day > month.lengthOfMonth()) {
                            Box(Modifier.weight(1f).height(48.dp))
                        } else {
                            val date = month.atDay(day)
                            val inRange = start != end && !date.isBefore(start) && !date.isAfter(end)
                            val isEndpoint = date == start || date == end
                            // En «Hasta» no se puede elegir un día anterior al inicio.
                            val enabled = side == RangeSide.START || !date.isBefore(start)
                            val bandShape: Shape = when {
                                date == start && date == end -> RoundedCornerShape(24.dp)
                                date == start -> RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
                                date == end -> RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
                                else -> RoundedCornerShape(0.dp)
                            }
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .padding(vertical = 3.dp)
                                    .then(if (inRange) Modifier.clip(bandShape).background(band) else Modifier)
                                    .alpha(if (enabled) 1f else 0.3f)
                                    .clickable(enabled = enabled, role = Role.Button) { onPick(date) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(if (isEndpoint) accent else Color.Transparent)
                                        .then(if (date == today && !isEndpoint) Modifier.border(2.dp, accent, CircleShape) else Modifier),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        day.toString(),
                                        fontSize = 18.sp,
                                        fontWeight = if (isEndpoint || date == today) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isEndpoint) onAccent(accent) else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Deslizar a los lados cambia de mes (el mismo gesto que en la agenda). */
private fun Modifier.swipeMonths(onPrev: () -> Unit, onNext: () -> Unit): Modifier = swipeToNavigate(onPrev, onNext)

@Composable
private fun TimeChooser(side: RangeSide, range: EventRange, accent: Color, onPick: (LocalTime) -> Unit) {
    val selected = if (side == RangeSide.START) range.start.toLocalTime() else range.end.toLocalTime()
    // En «Hasta» el mismo día que el inicio, las horas anteriores no se pueden elegir.
    val sameDay = side == RangeSide.END && range.endDate == range.startDate
    val minStart = range.start.toLocalTime()
    SoftCard(contentPadding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (side == RangeSide.START) tr("Hora de inicio", "Start time", "Heure de début", "Beginn", "Ora di inizio")
                    else tr("Hora de fin", "End time", "Heure de fin", "Ende", "Ora di fine"),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "%02d:%02d".format(selected.hour, selected.minute),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
            Text(tr("Hora", "Hour", "Heure", "Stunde", "Ora"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ChipRow(
                values = (0..23).toList(),
                selected = selected.hour,
                label = { "%02d".format(it) },
                enabled = { h -> !sameDay || h >= minStart.hour },
                accent = accent,
                scrollKey = side,
                onPick = { h ->
                    val minute = if (sameDay && h == minStart.hour && selected.minute <= minStart.minute) {
                        (((minStart.minute / 5) + 1) * 5).coerceAtMost(55)
                    } else selected.minute
                    onPick(LocalTime.of(h, minute))
                },
            )
            Text(tr("Minutos", "Minutes", "Minutes", "Minuten", "Minuti"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val minutes = ((0..55 step 5).toList() + selected.minute).distinct().sorted()
            ChipRow(
                values = minutes,
                selected = selected.minute,
                label = { "%02d".format(it) },
                enabled = { m -> !sameDay || selected.hour > minStart.hour || m > minStart.minute },
                accent = accent,
                scrollKey = side,
                onPick = { m -> onPick(LocalTime.of(selected.hour, m)) },
            )
        }
    }
}

@Composable
private fun <T> ChipRow(
    values: List<T>,
    selected: T,
    label: (T) -> String,
    enabled: (T) -> Boolean,
    accent: Color,
    scrollKey: Any,
    onPick: (T) -> Unit,
) {
    val index = values.indexOf(selected).coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (index - 2).coerceAtLeast(0))
    // Al cambiar de «Desde» a «Hasta» la fila se coloca en el valor elegido.
    LaunchedEffect(scrollKey) { listState.animateScrollToItem((index - 2).coerceAtLeast(0)) }
    LazyRow(state = listState, horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
        items(values) { value ->
            val isSelected = value == selected
            val ok = enabled(value)
            Box(
                Modifier
                    .size(width = 60.dp, height = 52.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isSelected) accent else softOf(accent))
                    .alpha(if (ok) 1f else 0.3f)
                    .clickable(enabled = ok, role = Role.Button) { onPick(value) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(value),
                    fontSize = 20.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) onAccent(accent) else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
