package com.wakeagenda.app.ui.agenda

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.ui.components.style
import com.wakeagenda.app.ui.theme.ErrorRed
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.util.longLabel
import com.wakeagenda.app.ui.util.monthYearLabel
import com.wakeagenda.app.i18n.appLocale
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle

private val weekLetters = listOf("L", "M", "X", "J", "V", "S", "D")

private fun String.cap() = replaceFirstChar { it.titlecase(appLocale()) }

private fun monthName(month: YearMonth): String = month.month.getDisplayName(TextStyle.FULL, appLocale()).cap()

private fun shortMonth(date: LocalDate): String = date.month.getDisplayName(TextStyle.SHORT, appLocale()).replace(".", "")

/** Texto bajo el título «Agenda» según la vista elegida. */
internal fun AgendaUiState.headerSubtitle(): String = when (mode) {
    AgendaMode.DAY, AgendaMode.MONTH -> selected.monthYearLabel()
    AgendaMode.WEEK -> {
        val start = weekStart
        val end = start.plusDays(6)
        "${start.dayOfMonth} ${shortMonth(start)} – ${end.dayOfMonth} ${shortMonth(end)} ${end.year}"
    }
    AgendaMode.YEAR -> selected.year.toString()
}

/** Cuatro botones grandes: Día · Semana · Mes · Año. */
@Composable
internal fun ModeSelector(current: AgendaMode, onSelect: (AgendaMode) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AgendaMode.entries.forEach { mode ->
            val selected = mode == current
            Surface(
                onClick = { onSelect(mode) },
                shape = RoundedCornerShape(20.dp),
                color = if (selected) Blue else MaterialTheme.colorScheme.surface,
                contentColor = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(mode.label, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun NavRow(title: String, onPrev: () -> Unit, onNext: () -> Unit, prevLabel: String, nextLabel: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrev, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Rounded.ChevronLeft, contentDescription = prevLabel, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onBackground)
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = nextLabel, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onBackground)
        }
    }
}

/** Semana: los siete días seguidos, cada uno con sus eventos. Tocar el día lo abre en la vista Día. */
@Composable
internal fun WeekView(
    state: AgendaUiState,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onEdit: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    Column(modifier) {
        NavRow(state.headerSubtitle(), onPrev, onNext, tr(
            "Semana anterior",
            "Previous week",
            "Semaine précédente",
            "Vorherige Woche",
            "Settimana precedente",
        ), tr(
            "Semana siguiente",
            "Next week",
            "Semaine suivante",
            "Nächste Woche",
            "Settimana successiva",
        ))
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .scrollWithBar(),
        ) {
            (0L..6L).map { state.weekStart.plusDays(it) }.forEach { date ->
                val events = state.eventsByDate[date].orEmpty()
                val isToday = date == today
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onOpenDay(date) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isToday) Orange else BlueSoft),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isToday) Color.White else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        date.longLabel(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (events.isEmpty()) tr(
                            "Libre",
                            "Free",
                            "Libre",
                            "Frei",
                            "Libero",
                        ) else if (events.size == 1) tr(
                            "1 evento",
                            "1 event",
                            "1 événement",
                            "1 Termin",
                            "1 evento",
                        ) else tr(
                            "${events.size} eventos",
                            "${events.size} events",
                            "${events.size} événements",
                            "${events.size} Termine",
                            "${events.size} eventi",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (events.isNotEmpty()) EventTimeline(events = events, onEventClick = { onEdit(it.id) })
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Primer día de la cuadrícula (lunes) y número de huecos vacíos antes del día 1. */
private fun leadingBlanks(month: YearMonth): Int = month.atDay(1).dayOfWeek.value - 1

/** Mes: cuadrícula con puntos en los días con eventos; el día elegido muestra su lista debajo. */
@Composable
internal fun MonthView(
    state: AgendaUiState,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSelect: (LocalDate) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onEdit: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val month = YearMonth.from(state.selected)
    val today = LocalDate.now()
    var detail by rememberSaveable { mutableStateOf(false) }
    var openDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var openEventId by rememberSaveable { mutableStateOf<Long?>(null) }
    if (detail) {
        DetailMonthDialog(
            state = state,
            onPrev = onPrev,
            onNext = onNext,
            onPickDay = { date ->
                onSelect(date)
                openDay = date.toEpochDay()
            },
            onDismiss = { detail = false },
        )
    }
    // La lista de eventos del día y el detalle de cada evento se abren encima, desde el mes normal o desde el detalle.
    openDay?.let { epoch ->
        val day = LocalDate.ofEpochDay(epoch)
        val dayEvents = state.eventsByDate[day].orEmpty()
        val event = openEventId?.let { id -> dayEvents.firstOrNull { it.id == id } }
        if (event != null) {
            EventDetailDialog(
                event,
                onEdit = {
                    openEventId = null
                    openDay = null
                    detail = false
                    onEdit(event.id)
                },
                onDismiss = { openEventId = null },
            )
        } else {
            DayEventsDialog(day, dayEvents, onOpenEvent = { openEventId = it.id }, onDismiss = { openDay = null })
        }
    }
    Column(modifier) {
        NavRow("${monthName(month)} ${month.year}", onPrev, onNext, tr(
            "Mes anterior",
            "Previous month",
            "Mois précédent",
            "Vorheriger Monat",
            "Mese precedente",
        ), tr(
            "Mes siguiente",
            "Next month",
            "Mois suivant",
            "Nächster Monat",
            "Mese successivo",
        ))
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.End) {
            Surface(
                onClick = { detail = true },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ViewAgenda, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(tr("Detalle", "Details", "Détail", "Details", "Dettaglio"), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .scrollWithBar(),
        ) {
            SoftCard(contentPadding = 10.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        weekLetters.forEach { letter ->
                            Text(
                                letter,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    val cells = leadingBlanks(month) + month.lengthOfMonth()
                    val rows = (cells + 6) / 7
                    repeat(rows) { row ->
                        Row(Modifier.fillMaxWidth()) {
                            repeat(7) { col ->
                                val day = row * 7 + col - leadingBlanks(month) + 1
                                if (day < 1 || day > month.lengthOfMonth()) {
                                    Box(Modifier.weight(1f).height(44.dp))
                                } else {
                                    val date = month.atDay(day)
                                    DayCell(
                                        date = date,
                                        selected = date == state.selected,
                                        isToday = date == today,
                                        eventCount = state.eventsByDate[date]?.size ?: 0,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            onSelect(date)
                                            if (!state.eventsByDate[date].isNullOrEmpty()) openDay = date.toEpochDay()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                state.selected.longLabel(),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 10.dp),
            )
            if (state.selectedEvents.isEmpty()) {
                Text(
                    tr(
                        "Sin eventos este día.",
                        "No events this day.",
                        "Aucun événement ce jour-là.",
                        "An diesem Tag gibt es keine Termine.",
                        "Nessun evento in questo giorno.",
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                EventTimeline(events = state.selectedEvents, onEventClick = { onEdit(it.id) })
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/**
 * Ventana flotante con el mes en detalle: cada día muestra sus eventos (hora y título). Las semanas sin
 * eventos se quedan bajas; las que tienen eventos crecen lo justo. Tocar un día lo selecciona y cierra la
 * ventana, así su lista aparece debajo del calendario.
 */
@Composable
private fun DetailMonthDialog(
    state: AgendaUiState,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPickDay: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val month = YearMonth.from(state.selected)
    val today = LocalDate.now()
    val blanks = leadingBlanks(month)
    val rows = (blanks + month.lengthOfMonth() + 6) / 7
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrev, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = tr(
                        "Mes anterior",
                        "Previous month",
                        "Mois précédent",
                        "Vorheriger Monat",
                        "Mese precedente",
                    ), tint = MaterialTheme.colorScheme.onSurface)
                }
                Text(
                    "${monthName(month)} ${month.year}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onNext, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = tr(
                        "Mes siguiente",
                        "Next month",
                        "Mois suivant",
                        "Nächster Monat",
                        "Mese successivo",
                    ), tint = MaterialTheme.colorScheme.onSurface)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = tr(
                        "Cerrar",
                        "Close",
                        "Fermer",
                        "Schließen",
                        "Chiudi",
                    ), tint = MaterialTheme.colorScheme.onSurface)
                }
            }
            Row(Modifier.fillMaxWidth()) {
                weekLetters.forEach { letter ->
                    Text(
                        letter,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Column(Modifier.weight(1f, fill = false).scrollWithBar()) {
                repeat(rows) { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        repeat(7) { col ->
                            val day = row * 7 + col - blanks + 1
                            if (day < 1 || day > month.lengthOfMonth()) {
                                Box(Modifier.weight(1f).fillMaxHeight())
                            } else {
                                val date = month.atDay(day)
                                DetailCell(
                                    date = date,
                                    events = (state.eventsByDate[date] ?: emptyList()).sortedBy { it.startMillis },
                                    selected = date == state.selected,
                                    isToday = date == today,
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    onClick = { onPickDay(date) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val DETAIL_MAX_EVENTS = 4
private val detailTime = java.time.format.DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun DetailCell(
    date: LocalDate,
    events: List<Event>,
    selected: Boolean,
    isToday: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val zone = java.time.ZoneId.systemDefault()
    val shown = events.take(DETAIL_MAX_EVENTS)
    Column(
        modifier
            .heightIn(min = 46.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp, horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // El mismo número que en el mes normal.
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(
                    when {
                        selected -> Blue
                        isToday -> BlueSoft
                        else -> Color.Transparent
                    },
                )
                .then(if (isToday && !selected) Modifier.border(2.dp, Orange, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            )
        }
        shown.forEach { event ->
            val accent = event.category.style().accent
            val time = java.time.Instant.ofEpochMilli(event.startMillis).atZone(zone).toLocalTime().format(detailTime)
            Row(
                Modifier
                    .padding(top = 3.dp)
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(6.dp))
                    .background(accent.copy(alpha = 0.18f)),
            ) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(accent))
                Column(Modifier.padding(horizontal = 3.dp, vertical = 2.dp)) {
                    Text(time, fontSize = 10.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, color = accent)
                    Text(
                        event.title,
                        fontSize = 12.sp,
                        lineHeight = 13.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        val hidden = events.size - shown.size
        if (hidden > 0) {
            Text(tr(
                "+$hidden más",
                "+$hidden more",
                "+$hidden de plus",
                "+$hidden weitere",
                "+$hidden altri",
            ), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    selected: Boolean,
    isToday: Boolean,
    eventCount: Int,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(modifier.height(44.dp), contentAlignment = Alignment.Center) {
    Box(
        Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(
                when {
                    selected -> Blue
                    isToday -> BlueSoft
                    else -> Color.Transparent
                },
            )
            .then(if (isToday && !selected) Modifier.border(2.dp, Orange, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.height(6.dp)) {
                repeat(minOf(eventCount, 3)) {
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Blue),
                    )
                }
            }
        }
    }
    }
}

/** Año: los doce meses a la vista; tocar uno abre ese mes. */
@Composable
internal fun YearView(
    state: AgendaUiState,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenMonth: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
) {
    val year = state.selected.year
    val today = LocalDate.now()
    Column(modifier) {
        NavRow(year.toString(), onPrev, onNext, tr(
            "Año anterior",
            "Previous year",
            "Année précédente",
            "Vorheriges Jahr",
            "Anno precedente",
        ), tr(
            "Año siguiente",
            "Next year",
            "Année suivante",
            "Nächstes Jahr",
            "Anno successivo",
        ))
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .scrollWithBar(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            (1..12).chunked(3).forEach { months ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    months.forEach { m ->
                        MiniMonth(
                            month = YearMonth.of(year, m),
                            today = today,
                            eventDates = state.datesWithEvents,
                            modifier = Modifier.weight(1f),
                            onClick = onOpenMonth,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MiniMonth(
    month: YearMonth,
    today: LocalDate,
    eventDates: Set<LocalDate>,
    modifier: Modifier,
    onClick: (YearMonth) -> Unit,
) {
    val isCurrent = YearMonth.from(today) == month
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (isCurrent) BlueSoft else MaterialTheme.colorScheme.surface)
            .clickable { onClick(month) }
            .padding(6.dp),
    ) {
        Text(
            monthName(month),
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
            color = if (isCurrent) Blue else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.padding(bottom = 4.dp, start = 2.dp),
        )
        val blanks = leadingBlanks(month)
        val rows = (blanks + month.lengthOfMonth() + 6) / 7
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth()) {
                repeat(7) { col ->
                    val day = row * 7 + col - blanks + 1
                    val valid = day in 1..month.lengthOfMonth()
                    val date = if (valid) month.atDay(day) else null
                    val hasEvents = date != null && date in eventDates
                    val isToday = date == today
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isToday -> Orange
                                    hasEvents -> Blue
                                    else -> Color.Transparent
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (valid) {
                            Text(
                                day.toString(),
                                fontSize = 8.sp,
                                fontWeight = if (hasEvents || isToday) FontWeight.Bold else FontWeight.Normal,
                                color = if (hasEvents || isToday) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}
