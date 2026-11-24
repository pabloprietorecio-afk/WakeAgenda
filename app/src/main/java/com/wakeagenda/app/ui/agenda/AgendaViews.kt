package com.wakeagenda.app.ui.agenda

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.material.icons.rounded.Close
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import com.wakeagenda.app.ui.components.accentColor
import com.wakeagenda.app.domain.model.BannerLanes
import com.wakeagenda.app.domain.model.isBanner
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
internal fun ModeSelector(current: AgendaMode, monthDetail: Boolean, onSelect: (AgendaMode) -> Unit) {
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
                    if (mode == AgendaMode.MONTH && selected) {
                        // En la vista Mes el botón avisa de que se puede cambiar: «Mes» y debajo, pequeño, la otra vista.
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(mode.label, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(2.dp))
                                Text(
                                    if (monthDetail) tr("normal", "plain", "simple", "normal", "normale", "シンプル")
                                    else tr("detalle", "detail", "détail", "Detail", "dettaglio", "詳細"),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            }
                        }
                    } else {
                        Text(mode.label, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Deslizar en horizontal equivale a pulsar las flechas: hacia la izquierda avanza (siguiente) y hacia la derecha
 * retrocede (anterior). Solo se dispara al soltar y si el recorrido supera un umbral, para no confundirlo con un toque.
 */
internal fun Modifier.swipeToNavigate(onPrev: () -> Unit, onNext: () -> Unit): Modifier = composed {
    val threshold = with(LocalDensity.current) { 48.dp.toPx() }
    val prev by rememberUpdatedState(onPrev)
    val next by rememberUpdatedState(onNext)
    pointerInput(threshold) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragCancel = { total = 0f },
            onDragEnd = {
                if (total <= -threshold) next() else if (total >= threshold) prev()
                total = 0f
            },
        ) { _, delta -> total += delta }
    }
}

@Composable
private fun NavRow(title: String, onPrev: () -> Unit, onNext: () -> Unit, prevLabel: String, nextLabel: String) {
    Row(Modifier.fillMaxWidth().swipeToNavigate(onPrev, onNext), verticalAlignment = Alignment.CenterVertically) {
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
    /** Tocar un evento abre su ficha (detalle); desde ella se puede editar. */
    onOpen: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val weekEvents = (0L..6L).flatMap { state.eventsByDate[state.weekStart.plusDays(it)].orEmpty() }
    val lanes = BannerLanes.layout(weekEvents, state.weekStart)
    Column(modifier.swipeToNavigate(onPrev, onNext)) {
        NavRow(state.headerSubtitle(), onPrev, onNext, tr(
            "Semana anterior",
            "Previous week",
            "Semaine précédente",
            "Vorherige Woche",
            "Settimana precedente",
            "前の週",
        ), tr(
            "Semana siguiente",
            "Next week",
            "Semaine suivante",
            "Nächste Woche",
            "Settimana successiva",
            "次の週",
        ))
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .scrollWithBar(),
        ) {
            // Franjas de la semana (todo el día / varios días): una barra continua por evento, como en Google Calendar.
            if (lanes.isNotEmpty()) {
                SoftCard(contentPadding = 8.dp, modifier = Modifier.padding(top = 6.dp)) {
                    Column {
                        Row(Modifier.fillMaxWidth()) {
                            (0L..6L).forEach { i ->
                                val d = state.weekStart.plusDays(i)
                                Column(Modifier.weight(1f).clickable { onOpenDay(d) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(weekLetters[i.toInt()], style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Box(
                                        Modifier.size(32.dp).clip(CircleShape).background(if (d == today) Orange else Color.Transparent),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(d.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium, color = if (d == today) Color.White else MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        BannerLanesView(lanes, maxLanes = 4, barHeight = 24.dp, onOpen = onOpen)
                    }
                }
            }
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
                            "空き",
                        ) else if (events.size == 1) tr(
                            "1 evento",
                            "1 event",
                            "1 événement",
                            "1 Termin",
                            "1 evento",
                            "1 件の予定",
                        ) else tr(
                            "${events.size} eventos",
                            "${events.size} events",
                            "${events.size} événements",
                            "${events.size} Termine",
                            "${events.size} eventi",
                            "${events.size} 件の予定",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (events.isNotEmpty()) EventTimeline(events = events, onEventClick = onOpen, day = date)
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
    onEdit: (Event) -> Unit,
    onDelete: (Event, Boolean) -> Unit,
    /** Tocar un evento (una franja o una tarjeta) abre su ficha. */
    onOpen: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    val month = YearMonth.from(state.selected)
    val today = LocalDate.now()
    var openDay by rememberSaveable { mutableStateOf<Long?>(null) }
    // Al tocar un día se abre la ventana con la ficha de sus eventos (desde el mes normal o desde el detalle).
    openDay?.let { epoch ->
        val day = LocalDate.ofEpochDay(epoch)
        DayEventsDialog(
            day,
            state.eventsByDate[day].orEmpty(),
            onEdit = { event ->
                openDay = null
                onEdit(event)
            },
            onDelete = onDelete,
            onDismiss = { openDay = null },
        )
    }
    // Deslizar sobre todo el mes (no solo sobre el título) cambia de mes, igual que las flechas.
    Column(modifier.swipeToNavigate(onPrev, onNext)) {
        NavRow("${monthName(month)} ${month.year}", onPrev, onNext, tr(
            "Mes anterior",
            "Previous month",
            "Mois précédent",
            "Vorheriger Monat",
            "Mese precedente",
            "前の月",
        ), tr(
            "Mes siguiente",
            "Next month",
            "Mois suivant",
            "Nächster Monat",
            "Mese successivo",
            "次の月",
        ))
        if (state.monthDetail) {
            DetailMonthGrid(
                state = state,
                onPickDay = { date ->
                    onSelect(date)
                    openDay = date.toEpochDay()
                },
                onOpen = onOpen,
                modifier = Modifier.weight(1f),
            )
            return@Column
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
                        val weekStart = month.atDay(1).minusDays(leadingBlanks(month).toLong()).plusDays(row * 7L)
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
                                        // Un punto por evento con hora, del color de su categoría (o del suyo propio); las
                                        // franjas de varios días se dibujan debajo, continuas.
                                        dotColors = state.eventsByDate[date].orEmpty().filter { !it.isBanner() }.take(3).map { it.accentColor() },
                                        // Más de tres eventos: tras los tres puntos aparece un "+" para indicar que hay más.
                                        hasMore = state.eventsByDate[date].orEmpty().count { !it.isBanner() } > 3,
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            onSelect(date)
                                            if (!state.eventsByDate[date].isNullOrEmpty()) openDay = date.toEpochDay()
                                        },
                                    )
                                }
                            }
                        }
                        val weekEvents = (0L..6L).flatMap { state.eventsByDate[weekStart.plusDays(it)].orEmpty() }
                        BannerLanesView(
                            BannerLanes.layout(weekEvents, weekStart, month.atDay(1), month.atEndOfMonth()),
                            maxLanes = 2,
                            barHeight = 16.dp,
                            onOpen = onOpen,
                        )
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
                        "この日の予定はありません。",
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                EventTimeline(events = state.selectedEvents, onEventClick = onOpen, day = state.selected)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/**
 * Mes en detalle: cada día muestra sus eventos (hora y título). Las semanas sin eventos se quedan bajas; las que
 * tienen eventos crecen lo justo. Tocar un día abre la ficha de sus eventos.
 */
@Composable
private fun DetailMonthGrid(
    state: AgendaUiState,
    onPickDay: (LocalDate) -> Unit,
    onOpen: (Event) -> Unit,
    modifier: Modifier = Modifier,
) {
    val month = YearMonth.from(state.selected)
    val today = LocalDate.now()
    val blanks = leadingBlanks(month)
    val rows = (blanks + month.lengthOfMonth() + 6) / 7
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(10.dp),
    ) {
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
                val weekStart = month.atDay(1).minusDays(blanks.toLong()).plusDays(row * 7L)
                // 1) números del día; 2) franjas continuas de varios días; 3) eventos con hora de cada día.
                for (part in 0..1) {
                    if (part == 1) {
                        val weekEvents = (0L..6L).flatMap { state.eventsByDate[weekStart.plusDays(it)].orEmpty() }
                        BannerLanesView(
                            BannerLanes.layout(weekEvents, weekStart, month.atDay(1), month.atEndOfMonth()),
                            maxLanes = 3,
                            barHeight = 18.dp,
                            onOpen = onOpen,
                        )
                    }
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        repeat(7) { col ->
                            val day = row * 7 + col - blanks + 1
                            if (day < 1 || day > month.lengthOfMonth()) {
                                Box(Modifier.weight(1f).fillMaxHeight())
                            } else {
                                val date = month.atDay(day)
                                DetailCell(
                                    date = date,
                                    events = state.eventsByDate[date].orEmpty().filter { !it.isBanner() },
                                    selected = date == state.selected,
                                    isToday = date == today,
                                    showNumber = part == 0,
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
    /** true: solo el número del día; false: solo sus eventos con hora (las franjas van aparte, entre medias). */
    showNumber: Boolean,
    onClick: () -> Unit,
) {
    val zone = java.time.ZoneId.systemDefault()
    val shown = if (showNumber) emptyList() else events.take(DETAIL_MAX_EVENTS)
    Column(
        modifier
            .heightIn(min = if (showNumber) 38.dp else 0.dp)
            .clickable(onClick = onClick)
            .padding(vertical = if (showNumber) 2.dp else 0.dp, horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // El mismo número que en el mes normal.
        if (showNumber) Box(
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
            val accent = event.accentColor()
            // En la hora local del evento si va en otra zona (un vuelo desde Tenerife: 16:20, no 17:20).
            val time = java.time.Instant.ofEpochMilli(event.startMillis)
                .atZone(com.wakeagenda.app.domain.model.EventTime.displayZone(event, zone)).toLocalTime().format(detailTime)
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
        val hidden = if (showNumber) 0 else events.size - shown.size
        if (hidden > 0) {
            Text(tr(
                "+$hidden más",
                "+$hidden more",
                "+$hidden de plus",
                "+$hidden weitere",
                "+$hidden altri",
                "ほか ${hidden} 件",
            ), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    selected: Boolean,
    isToday: Boolean,
    dotColors: List<Color>,
    hasMore: Boolean = false,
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
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.height(7.dp)) {
                dotColors.forEach { dot ->
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dot)
                            // En el día elegido (fondo azul) cada punto lleva un borde blanco para que se distinga.
                            .then(if (selected) Modifier.border(1.dp, Color.White, CircleShape) else Modifier),
                    )
                }
                if (hasMore) {
                    // Marca "+" dibujada con dos barras finas: hay más eventos de los que caben en puntos.
                    val plus = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    Box(Modifier.size(7.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.width(7.dp).height(2.dp).background(plus, CircleShape))
                        Box(Modifier.width(2.dp).height(7.dp).background(plus, CircleShape))
                    }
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
    Column(modifier.swipeToNavigate(onPrev, onNext)) {
        NavRow(year.toString(), onPrev, onNext, tr(
            "Año anterior",
            "Previous year",
            "Année précédente",
            "Vorheriges Jahr",
            "Anno precedente",
            "前の年",
        ), tr(
            "Año siguiente",
            "Next year",
            "Année suivante",
            "Nächstes Jahr",
            "Anno successivo",
            "次の年",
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
