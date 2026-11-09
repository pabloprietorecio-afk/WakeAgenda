package com.wakeagenda.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        tr("L", "M", "L", "M", "L", "月"), tr("M", "T", "M", "D", "M", "火"), tr("X", "W", "M", "M", "M", "水"),
        tr("J", "T", "J", "D", "G", "木"), tr("V", "F", "V", "F", "V", "金"), tr("S", "S", "S", "S", "S", "土"), tr("D", "S", "D", "S", "D", "日"),
    )

/** «vie 1 ago» (con el año solo si no es el actual). */
fun rangeDateLabel(date: LocalDate): String {
    val pattern = if (date.year == LocalDate.now().year) "EEE d MMM" else "EEE d MMM yyyy"
    return date.format(DateTimeFormatter.ofPattern(pattern, appLocale())).replace(".", "")
}

/** «9 días», «2 h 30 min», «1 h»… */
fun rangeDurationLabel(range: EventRange): String {
    if (range.allDay) {
        val n = range.dayCount
        return if (n == 1) tr("Todo el día", "All day", "Toute la journée", "Ganztägig", "Tutto il giorno", "終日")
        else tr("$n días", "$n days", "$n jours", "$n Tage", "$n giorni", "${n} 日間")
    }
    val minutes = range.duration.toMinutes().coerceAtLeast(0)
    val days = minutes / (24 * 60)
    val h = (minutes % (24 * 60)) / 60
    val m = minutes % 60
    val parts = buildList {
        if (days > 0) add(tr("$days d", "$days d", "$days j", "$days T", "$days g", "${days} 日"))
        if (h > 0) add("$h h")
        if (m > 0) add("$m min")
    }
    return parts.joinToString(" ").ifEmpty { "0 min" }
}

/** Filas del calendario: siempre 6, para que la ventana no cambie de tamaño al pasar de mes. */
private const val GRID_ROWS = 6

/**
 * Ventana a pantalla completa (dentro de la propia pantalla, no como diálogo aparte, para que respete la barra de
 * navegación del móvil) para elegir fecha y hora de inicio y de fin. TODO cabe en una pantalla sin desplazarse:
 * arriba «Desde» y «Hasta»; en medio el mes, que se encoge o estira para ocupar el hueco; abajo la hora y los minutos;
 * y al pie, siempre visibles, los botones de confirmar. Las reglas de [EventRangeRules] evitan en silencio un fin
 * anterior al inicio. Atrás cierra sin cambiar nada.
 */
@Composable
fun DateTimeRangePicker(
    initial: EventRange,
    endLinked: Boolean,
    side: RangeSide,
    accent: Color = Blue,
    onDismiss: () -> Unit,
    onConfirm: (range: EventRange, endTouched: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var range by remember { mutableStateOf(initial) }
    var current by remember { mutableStateOf(side) }
    var linked by remember { mutableStateOf(endLinked) }
    var touchedEnd by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(YearMonth.from(if (side == RangeSide.START) initial.startDate else initial.endDate)) }
    val haptics = LocalHapticFeedback.current
    BackHandler(onBack = onDismiss)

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

    Column(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // Los toques no atraviesan la ventana hasta el formulario de debajo.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .statusBarsPadding()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDismiss, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"), modifier = Modifier.size(28.dp))
            }
            Text(
                tr("Fecha y hora", "Date and time", "Date et heure", "Datum und Uhrzeit", "Data e ora", "日付と時刻"),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            Text(rangeDurationLabel(range), style = MaterialTheme.typography.titleMedium, color = accent, modifier = Modifier.padding(end = 6.dp))
        }

        // Desde | Hasta: tocar una pestaña cambia lo que se está eligiendo.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SideTab(
                label = tr("Desde", "From", "Du", "Von", "Dal", "開始"),
                date = range.startDate,
                time = range.start.toLocalTime().takeIf { !range.allDay },
                selected = current == RangeSide.START,
                accent = accent,
                onClick = { switchTo(RangeSide.START) },
                modifier = Modifier.weight(1f),
            )
            SideTab(
                label = tr("Hasta", "To", "Au", "Bis", "Al", "終了"),
                date = range.endDate,
                time = range.end.toLocalTime().takeIf { !range.allDay },
                selected = current == RangeSide.END,
                accent = accent,
                onClick = { switchTo(RangeSide.END) },
                modifier = Modifier.weight(1f),
            )
        }

        // El mes ocupa todo el hueco que queda: así nada se sale de la pantalla en ningún móvil.
        MonthGrid(
            month = month,
            range = range,
            side = current,
            accent = accent,
            onPrev = { month = month.minusMonths(1) },
            onNext = { month = month.plusMonths(1) },
            onJump = { month = it },
            onPick = ::pickDate,
            modifier = Modifier.weight(1f),
        )

        if (!range.allDay) {
            TimeChooser(side = current, range = range, accent = accent, onPick = ::pickTime)
        }

        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (current == RangeSide.START) {
                BigButton(
                    text = tr("Hasta", "To", "Au", "Bis", "Al", "終了"),
                    onClick = { switchTo(RangeSide.END) },
                    icon = Icons.Rounded.ChevronRight,
                    style = ButtonStyle.Soft,
                    modifier = Modifier.weight(1f),
                )
            }
            BigButton(
                text = tr("Aceptar", "OK", "OK", "OK", "OK", "OK"),
                onClick = { onConfirm(range, touchedEnd) },
                icon = Icons.Rounded.Done,
                style = ButtonStyle.Blue,
                modifier = Modifier.weight(1f),
            )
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
    val shape = RoundedCornerShape(20.dp)
    val background by animateColorAsState(if (selected) softOf(accent) else MaterialTheme.colorScheme.surface, label = "sideTab")
    Column(
        modifier
            .clip(shape)
            .background(background)
            .border(if (selected) 2.dp else 1.dp, if (selected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), shape)
            .clickable(role = Role.Tab, onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                rangeDateLabel(date).replaceFirstChar { it.titlecase(appLocale()) },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (time != null) {
                Spacer(Modifier.width(8.dp))
                Text("%02d:%02d".format(time.hour, time.minute), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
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
    onJump: (YearMonth) -> Unit,
    onPick: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    var choosingMonth by remember { mutableStateOf(false) }
    if (choosingMonth) {
        MonthYearDialog(
            current = month,
            accent = accent,
            onPick = { onJump(it); choosingMonth = false },
            onDismiss = { choosingMonth = false },
        )
    }
    val band = softOf(accent)
    val shape = RoundedCornerShape(24.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), shape)
            .swipeToNavigate(onPrev, onNext)
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = tr("Mes anterior", "Previous month", "Mois précédent", "Vorheriger Monat", "Mese precedente", "前の月"), modifier = Modifier.size(30.dp))
            }
            // Mes y año: al tocarlo se elige otro mes u otro año de golpe (con flechas, ir de 1906 a hoy era eterno).
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = androidx.compose.ui.semantics.Role.Button) { choosingMonth = true }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    month.month.getDisplayName(TextStyle.FULL_STANDALONE, appLocale()).replaceFirstChar { it.titlecase(appLocale()) } + " " + month.year,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                DropdownBadge(accent, size = 24.dp, modifier = Modifier.padding(start = 6.dp))
            }
            IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = tr("Mes siguiente", "Next month", "Mois suivant", "Nächster Monat", "Mese successivo", "次の月"), modifier = Modifier.size(30.dp))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            weekLettersOf.forEach {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        val blanks = month.atDay(1).dayOfWeek.value - 1
        val start = range.startDate
        val end = range.endDate
        // Las filas se reparten el alto disponible y el círculo de cada día se ajusta a él.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val rowHeight = maxHeight / GRID_ROWS
            val circle: Dp = minOf(rowHeight - 4.dp, maxWidth / 7 - 4.dp, 44.dp).coerceAtLeast(24.dp)
            Column(Modifier.fillMaxSize()) {
                repeat(GRID_ROWS) { row ->
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        repeat(7) { col ->
                            val day = row * 7 + col - blanks + 1
                            if (day < 1 || day > month.lengthOfMonth()) {
                                Box(Modifier.weight(1f).fillMaxHeight())
                            } else {
                                val date = month.atDay(day)
                                val inRange = start != end && !date.isBefore(start) && !date.isAfter(end)
                                val isEndpoint = date == start || date == end
                                // En «Hasta» no se puede elegir un día anterior al inicio.
                                val enabled = side == RangeSide.START || !date.isBefore(start)
                                val r = circle / 2
                                val bandShape: Shape = when {
                                    date == start && date == end -> RoundedCornerShape(r)
                                    date == start -> RoundedCornerShape(topStart = r, bottomStart = r)
                                    date == end -> RoundedCornerShape(topEnd = r, bottomEnd = r)
                                    else -> RoundedCornerShape(0.dp)
                                }
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .alpha(if (enabled) 1f else 0.3f)
                                        .clickable(enabled = enabled, role = Role.Button) { onPick(date) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    // Franja continua del rango, a la altura del círculo y sin huecos entre días.
                                    if (inRange) Box(Modifier.fillMaxWidth().height(circle).clip(bandShape).background(band))
                                    Box(
                                        Modifier
                                            .size(circle)
                                            .clip(CircleShape)
                                            .background(if (isEndpoint) accent else Color.Transparent)
                                            .then(if (date == today && !isEndpoint) Modifier.border(2.dp, accent, CircleShape) else Modifier),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            day.toString(),
                                            fontSize = if (circle < 34.dp) 15.sp else 17.sp,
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
}

@Composable
private fun TimeChooser(side: RangeSide, range: EventRange, accent: Color, onPick: (LocalTime) -> Unit) {
    val selected = if (side == RangeSide.START) range.start.toLocalTime() else range.end.toLocalTime()
    // En «Hasta» el mismo día que el inicio, las horas anteriores no se pueden elegir.
    val sameDay = side == RangeSide.END && range.endDate == range.startDate
    val minStart = range.start.toLocalTime()
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), shape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChipRow(
            title = tr("Hora", "Hour", "Heure", "Std.", "Ora", "時刻"),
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
        ChipRow(
            title = tr("Min", "Min", "Min", "Min", "Min", "最低"),
            values = ((0..55 step 5).toList() + selected.minute).distinct().sorted(),
            selected = selected.minute,
            label = { "%02d".format(it) },
            enabled = { m -> !sameDay || selected.hour > minStart.hour || m > minStart.minute },
            accent = accent,
            scrollKey = side,
            onPick = { m -> onPick(LocalTime.of(selected.hour, m)) },
        )
    }
}

/** Una fila de botones grandes desplazable a los lados, con su título fijo a la izquierda. */
@Composable
private fun <T> ChipRow(
    title: String,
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
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(44.dp),
        )
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
            modifier = Modifier.weight(1f),
        ) {
            items(values) { value ->
                val isSelected = value == selected
                val ok = enabled(value)
                Box(
                    Modifier
                        .size(width = 58.dp, height = 50.dp)
                        .clip(RoundedCornerShape(16.dp))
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
}

/**
 * Elegir mes y año de golpe: el año con botones grandes (de uno en uno y de diez en diez, y «Este año») y los doce
 * meses en una rejilla. Para fechas lejanas, como un cumpleaños guardado en el año de nacimiento.
 */
@Composable
private fun MonthYearDialog(current: YearMonth, accent: Color, onPick: (YearMonth) -> Unit, onDismiss: () -> Unit) {
    var year by remember { mutableStateOf(current.year) }
    val thisYear = LocalDate.now().year
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    tr("Ir a…", "Go to…", "Aller à…", "Gehe zu …", "Vai a…", "移動…"),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    YearStep("−10", tr("10 años antes", "10 years back", "10 ans avant", "10 Jahre zurück", "10 anni prima", "10 年前へ")) { year -= 10 }
                    YearStep("−1", tr("Año anterior", "Previous year", "Année précédente", "Vorheriges Jahr", "Anno precedente", "前の年")) { year -= 1 }
                    Text(
                        year.toString(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    YearStep("+1", tr("Año siguiente", "Next year", "Année suivante", "Nächstes Jahr", "Anno successivo", "次の年")) { year += 1 }
                    YearStep("+10", tr("10 años después", "10 years ahead", "10 ans après", "10 Jahre vor", "10 anni dopo", "10 年後へ")) { year += 10 }
                }
                if (year != thisYear) {
                    Text(
                        tr("Este año", "This year", "Cette année", "Dieses Jahr", "Quest’anno", "今年") + " ($thisYear)",
                        style = MaterialTheme.typography.titleMedium,
                        color = accent,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(softOf(accent))
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) { year = thisYear }
                            .padding(vertical = 12.dp),
                    )
                }
                (1..12).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { m ->
                            val selected = year == current.year && m == current.monthValue
                            Text(
                                java.time.Month.of(m).getDisplayName(TextStyle.SHORT_STANDALONE, appLocale()).replaceFirstChar { it.titlecase(appLocale()) }.trimEnd('.'),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) accent else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable(role = androidx.compose.ui.semantics.Role.Button) { onPick(YearMonth.of(year, m)) }
                                    .padding(vertical = 14.dp),
                            )
                        }
                    }
                }
                BigButton(
                    text = tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"),
                    onClick = onDismiss,
                    style = ButtonStyle.Soft,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun YearStep(label: String, description: String, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .size(width = 52.dp, height = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = description, onClick = onClick)
            .wrapContentHeight(Alignment.CenterVertically),
    )
}
