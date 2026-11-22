package com.wakeagenda.app.ui.agenda

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Surface
import com.wakeagenda.app.ui.theme.Orange
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.calendar.touchesPhoneCalendar
import com.wakeagenda.app.domain.model.Recurrence
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.ScreenHeader
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.util.longLabel
import com.wakeagenda.app.ui.util.monthYearLabel
import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.weather.EventWeatherRefresher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import javax.inject.Inject
import com.wakeagenda.app.domain.model.EventSpan
import com.wakeagenda.app.domain.model.dayOrder
import com.wakeagenda.app.domain.model.daysWithin
import com.wakeagenda.app.domain.model.startDate

enum class AgendaMode(private val es: String, private val en: String, private val fr: String, private val de: String, private val ita: String, private val ja: String) {
    DAY("Día", "Day", "Jour", "Tag", "Giorno", "日"), WEEK("Semana", "Week", "Semaine", "Woche", "Settimana", "週"), MONTH("Mes", "Month", "Mois", "Monat", "Mese", "月"), YEAR("Año", "Year", "Année", "Jahr", "Anno", "年");

    val label: String get() = tr(es, en, fr, de, ita, ja)
}

data class AgendaUiState(
    val selected: LocalDate = LocalDate.now(),
    val events: List<Event> = emptyList(),
    /** Eventos tal como están guardados (las series, sin expandir): para el listado general. */
    val allEvents: List<Event> = emptyList(),
    val mode: AgendaMode = AgendaMode.MONTH,
    /** Vista «Mes detalle»: el mes con los eventos de cada día dentro de su casilla. */
    val monthDetail: Boolean = false,
) {
    val weekStart: LocalDate get() = selected.with(DayOfWeek.MONDAY)

    /**
     * Eventos de cada día. Uno de varios días aparece en TODOS los días que ocupa (no solo en el de inicio); dentro de
     * cada día van primero las franjas de todo el día / varios días y después los eventos con hora.
     */
    val eventsByDate: Map<LocalDate, List<Event>> by lazy {
        val zone = ZoneId.systemDefault()
        val map = HashMap<LocalDate, MutableList<Event>>()
        for (e in events) {
            val first = e.startDate(zone)
            for (day in e.daysWithin(first, first.plusDays(EventSpan.MAX_DAYS.toLong()), zone)) map.getOrPut(day) { ArrayList() } += e
        }
        val order = dayOrder(zone)
        map.mapValues { (_, list) -> list.sortedWith(order) }
    }
    val datesWithEvents: Set<LocalDate> get() = eventsByDate.keys
    val selectedEvents: List<Event> get() = eventsByDate[selected].orEmpty()
}


@HiltViewModel
class AgendaViewModel @Inject constructor(
    private val repository: EventRepository,
    private val weatherRefresher: EventWeatherRefresher,
    private val prefs: UserPrefs,
    private val deleteEventUseCase: com.wakeagenda.app.domain.usecase.DeleteEventUseCase,
    private val deleteOccurrenceUseCase: com.wakeagenda.app.domain.usecase.DeleteEventOccurrenceUseCase,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
) : ViewModel() {

    /**
     * Borra [event] desde las listas de la agenda. En una serie, [wholeSeries] decide entre toda la serie o solo la
     * ocurrencia que se está viendo. Si el borrado no llega al calendario del móvil (Google…), se avisa.
     */
    fun deleteEvent(event: Event, wholeSeries: Boolean) {
        viewModelScope.launch {
            val result = if (wholeSeries || event.repeat == com.wakeagenda.app.domain.model.EventRepeat.NONE) {
                deleteEventUseCase(event.id)
            } else {
                val day = java.time.Instant.ofEpochMilli(event.startMillis).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
                deleteOccurrenceUseCase(event.id, day)
            }
            showCalendarWriteNotice(context, result, CalendarChange.DELETE)
        }
    }

    /** Borra los eventos marcados en «Todos los eventos» (las series, enteras). */
    fun deleteEvents(ids: Set<Long>) {
        viewModelScope.launch {
            val results = ids.map { deleteEventUseCase(it) }
            // Un solo aviso, con el problema más relevante (falta de permiso antes que el resto).
            val worst = results.filter { it.needsNotice }.minByOrNull { it.ordinal }
            worst?.let { showCalendarWriteNotice(context, it, CalendarChange.DELETE) }
        }
    }

    init {
        // Renueva el tiempo previsto de los eventos próximos con ubicación (en segundo plano).
        viewModelScope.launch {
            weatherRefresher.refresh(repository.getUpcoming(System.currentTimeMillis()))
        }
    }

    private val selected = MutableStateFlow(LocalDate.now())
    /** La vista que el usuario eligió la última vez; la primera vez, el mes. */
    private val mode = MutableStateFlow(
        runCatching { AgendaMode.valueOf(prefs.agendaModeName.orEmpty()) }.getOrDefault(AgendaMode.MONTH),
    )

    private val monthDetail = MutableStateFlow(prefs.agendaDetail)

    val state: StateFlow<AgendaUiState> = combine(repository.observeEvents(), selected, mode, monthDetail) { events, sel, m, detail ->
        // Las series que se repiten se convierten en sus ocurrencias del año visible (y un mes a cada lado).
        val zone = ZoneId.systemDefault()
        val from = LocalDate.of(sel.year, 1, 1).minusMonths(1)
        val to = LocalDate.of(sel.year, 12, 31).plusMonths(1)
        AgendaUiState(selected = sel, events = Recurrence.expandForRange(events, from, to, zone), allEvents = events, mode = m, monthDetail = detail)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AgendaUiState(mode = mode.value, monthDetail = monthDetail.value))

    fun select(date: LocalDate) = selected.update { date }
    fun goToday() = selected.update { LocalDate.now() }
    fun setMode(value: AgendaMode) = changeMode(value)

    /** Pulsar «Mes» estando ya en el mes alterna entre «Mes» y «Mes detalle» (y se recuerda). */
    fun toggleMonthDetail() {
        val value = !monthDetail.value
        monthDetail.value = value
        prefs.setAgendaDetail(value)
    }

    private fun changeMode(value: AgendaMode) {
        mode.update { value }
        prefs.setAgendaModeName(value.name)
    }
    fun shiftWeek(weeks: Long) = selected.update { it.plusWeeks(weeks) }

    /** Avanza o retrocede una unidad de la vista actual: semana, mes o año. */
    fun shift(direction: Long) = selected.update {
        when (mode.value) {
            AgendaMode.DAY, AgendaMode.WEEK -> it.plusWeeks(direction)
            AgendaMode.MONTH -> it.plusMonths(direction)
            AgendaMode.YEAR -> it.plusYears(direction)
        }
    }

    fun openDay(date: LocalDate) {
        selected.update { date }
        changeMode(AgendaMode.DAY)
    }

    fun openMonth(month: YearMonth) {
        selected.update { if (YearMonth.from(it) == month) it else month.atDay(1) }
        changeMode(AgendaMode.MONTH)
    }
}

@Composable
fun AgendaScreen(
    onEdit: (Event) -> Unit,
    /** «Nuevo evento»: se abre con el día que está elegido en la agenda. */
    onNew: (LocalDate) -> Unit,
    onOpenPremium: () -> Unit = {},
    /** Notas sin fecha (pósits): lo que se apunta sin día va allí. */
    onOpenNotes: () -> Unit = {},
    viewModel: AgendaViewModel = hiltViewModel(),
    adsViewModel: com.wakeagenda.app.ads.AdsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Borrar un evento unido a Google Calendar necesita permiso para modificarlo: si falta, se pide antes.
    val calendarGate = rememberCalendarWriteGate()
    val deleteEvent: (Event, Boolean) -> Unit = { event, whole ->
        calendarGate(event.touchesPhoneCalendar) { viewModel.deleteEvent(event, whole) }
    }
    val deleteEvents: (Set<Long>) -> Unit = { ids ->
        calendarGate(state.allEvents.any { it.id in ids && it.touchesPhoneCalendar }) { viewModel.deleteEvents(ids) }
    }
    var showList by remember { mutableStateOf(false) }
    val isPremium by adsViewModel.isPremium.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("wakeagenda_prefs", android.content.Context.MODE_PRIVATE) }
    var premiumHint by remember { mutableStateOf(false) }
    // Calendario del mes a ventana completa (solo Premium) y aviso que se enseña a quien no lo es.
    var fullMonth by remember { mutableStateOf(false) }
    var fullHint by remember { mutableStateOf(false) }
    /** Evento cuya ficha (detalle) está abierta; null = ninguna. */
    var detail by remember { mutableStateOf<Event?>(null) }
    if (fullHint) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { fullHint = false }) {
            SoftCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        tr("Calendario a ventana completa", "Full-window calendar", "Calendrier en plein écran", "Kalender im Vollbild", "Calendario a schermo intero", "全画面カレンダー"),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        tr(
                            "Es una función Premium: el mes con todo el detalle ocupando toda la pantalla.",
                            "This is a Premium feature: the month with full detail filling the whole screen.",
                            "C’est une fonction Premium : le mois détaillé sur tout l’écran.",
                            "Das ist eine Premium-Funktion: der Monat mit allen Details im Vollbild.",
                            "È una funzione Premium: il mese con tutti i dettagli a schermo intero.",
                            "これは Premium の機能です：1 か月の詳細を画面いっぱいに表示します。",
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BigButton(
                        text = tr("Ver Premium", "See Premium", "Voir Premium", "Premium ansehen", "Vedi Premium", "Premium を見る"),
                        onClick = { fullHint = false; onOpenPremium() },
                        style = ButtonStyle.Blue,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    BigButton(
                        text = tr("Ahora no", "Not now", "Pas maintenant", "Nicht jetzt", "Non ora", "今はしない"),
                        onClick = { fullHint = false },
                        style = ButtonStyle.Soft,
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
    if (fullMonth && isPremium) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { fullMonth = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            com.wakeagenda.app.ui.components.AppBackground(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            tr("Agenda", "Agenda", "Agenda", "Agenda", "Agenda", "アジェンダ"),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                        )
                        Surface(
                            onClick = { fullMonth = false },
                            shape = CircleShape,
                            color = BlueSoft,
                            contentColor = Blue,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.FullscreenExit, contentDescription = tr(
                                    "Salir de la ventana completa", "Exit full window", "Quitter le plein écran", "Vollbild beenden", "Esci dallo schermo intero", "全画面を終了",
                                ), modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                    MonthView(
                        state = state,
                        onPrev = { viewModel.shift(-1) },
                        onNext = { viewModel.shift(1) },
                        onSelect = viewModel::select,
                        onOpenDay = viewModel::openDay,
                        onEdit = { fullMonth = false; onEdit(it) },
                        onDelete = deleteEvent,
                        onOpen = { detail = it },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
    // Ficha del evento tocado (la misma que al tocar un día): primero se consulta y, si se quiere, «Editar».
    detail?.let { shown ->
        DayEventsDialog(
            date = java.time.Instant.ofEpochMilli(shown.startMillis).atZone(ZoneId.systemDefault()).toLocalDate(),
            events = listOf(shown),
            onEdit = { detail = null; fullMonth = false; onEdit(it) },
            onDelete = deleteEvent,
            onDismiss = { detail = null },
        )
    }
    if (premiumHint) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { premiumHint = false; viewModel.toggleMonthDetail() }) {
            SoftCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        tr("Mes detalle", "Month detail", "Mois détail", "Monat Detail", "Mese dettaglio", "月の詳細"),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        tr(
                            "Pásate a Premium para ver el Mes en pantalla completa (sin anuncios).",
                            "Go Premium to see the month full screen (no ads).",
                            "Passe à Premium pour voir le mois en plein écran (sans pub).",
                            "Wechsle zu Premium, um den Monat im Vollbild zu sehen (ohne Werbung).",
                            "Passa a Premium per vedere il mese a schermo intero (senza annunci).",
                            "Premium にすると 1 か月を全画面で表示できます（広告なし）。",
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BigButton(
                        text = tr("Ver Premium", "See Premium", "Voir Premium", "Premium ansehen", "Vedi Premium", "Premium を見る"),
                        onClick = { premiumHint = false; viewModel.toggleMonthDetail(); onOpenPremium() },
                        style = ButtonStyle.Blue,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    BigButton(
                        text = tr("Continuar", "Continue", "Continuer", "Weiter", "Continua", "続ける"),
                        onClick = { premiumHint = false; viewModel.toggleMonthDetail() },
                        style = ButtonStyle.Soft,
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
    if (showList) {
        EventListDialog(
            events = state.allEvents,
            onEdit = { showList = false; onEdit(it) },
            onDelete = deleteEvent,
            onDeleteMany = deleteEvents,
            onDismiss = { showList = false },
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            ScreenHeader(tr("Agenda", "Agenda", "Agenda", "Agenda", "Agenda", "アジェンダ"), state.headerSubtitle())
            Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
                // Lupa: abre la lista de todos los eventos con el buscador. Sólida, como «Nuevo evento», para que se vea.
                AgendaHeaderButton(
                    icon = Icons.Rounded.Search,
                    description = tr("Buscar eventos", "Search events", "Rechercher des événements", "Termine suchen", "Cerca eventi", "予定を検索"),
                    primary = true,
                    onClick = { showList = true },
                )
                Spacer(Modifier.width(10.dp))
                // En «Mes detalle»: ventana completa del calendario (Premium). Secundaria: superficie con sombra.
                if (state.mode == AgendaMode.MONTH && state.monthDetail) {
                    AgendaHeaderButton(
                        icon = Icons.Rounded.Fullscreen,
                        description = tr(
                            "Calendario a ventana completa", "Full-window calendar", "Calendrier en plein écran", "Kalender im Vollbild", "Calendario a schermo intero", "全画面カレンダー",
                        ),
                        primary = false,
                        onClick = { if (isPremium) fullMonth = true else fullHint = true },
                    )
                    Spacer(Modifier.width(8.dp))
                }
            if (state.selected != LocalDate.now()) {
                Surface(
                    onClick = viewModel::goToday,
                    shape = RoundedCornerShape(24.dp),
                    color = Orange,
                    contentColor = Color.White,
                    shadowElevation = 4.dp,
                ) {
                    Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Today, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(tr("Hoy", "Today", "Aujourd’hui", "Heute", "Oggi", "今日"), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            }
        }
        ModeSelector(state.mode, state.monthDetail) { picked ->
            if (picked == AgendaMode.MONTH && state.mode == AgendaMode.MONTH) {
                // La primera vez que se pasa a «Mes detalle» (sin Premium) se sugiere Premium: pantalla completa, sin anuncios.
                if (!state.monthDetail && !isPremium && !prefs.getBoolean("premium_detail_hint_shown", false)) {
                    prefs.edit().putBoolean("premium_detail_hint_shown", true).apply()
                    premiumHint = true
                } else viewModel.toggleMonthDetail()
            } else viewModel.setMode(picked)
        }
        Spacer(Modifier.height(12.dp))

        when (state.mode) {
            AgendaMode.DAY -> {
                WeekStrip(
                    state = state,
                    onSelect = viewModel::select,
                    onPrev = { viewModel.shiftWeek(-1) },
                    onNext = { viewModel.shiftWeek(1) },
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    state.selected.longLabel(),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .swipeToNavigate({ viewModel.shiftWeek(-1) }, { viewModel.shiftWeek(1) })
                        .padding(bottom = 10.dp),
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .scrollWithBar(),
                ) {
                    if (state.selectedEvents.isEmpty()) {
                        EmptyDay(Modifier.padding(top = 24.dp))
                    } else {
                        EventTimeline(events = state.selectedEvents, onEventClick = { detail = it }, day = state.selected)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            AgendaMode.WEEK -> WeekView(
                state = state,
                onPrev = { viewModel.shift(-1) },
                onNext = { viewModel.shift(1) },
                onOpenDay = viewModel::openDay,
                onOpen = { detail = it },
                modifier = Modifier.weight(1f),
            )
            AgendaMode.MONTH -> MonthView(
                state = state,
                onPrev = { viewModel.shift(-1) },
                onNext = { viewModel.shift(1) },
                onSelect = viewModel::select,
                onOpenDay = viewModel::openDay,
                onEdit = onEdit,
                onDelete = deleteEvent,
                onOpen = { detail = it },
                modifier = Modifier.weight(1f),
            )
            AgendaMode.YEAR -> YearView(
                state = state,
                onPrev = { viewModel.shift(-1) },
                onNext = { viewModel.shift(1) },
                onOpenMonth = viewModel::openMonth,
                modifier = Modifier.weight(1f),
            )
        }

        // «Nuevo evento» y, al lado, el micrófono para dictarlo («apunta el viernes a las 10 reunión con Luis»).
        val context = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            BigButton(
                text = tr("Nuevo evento", "New event", "Nouvel événement", "Neuer Termin", "Nuovo evento", "新しい予定"),
                onClick = { onNew(state.selected) },
                icon = Icons.Rounded.Add,
                style = ButtonStyle.Blue,
                compact = true,
                modifier = Modifier.weight(1f),
            )
            // Notas sin fecha: el tablero de pósits (lo que se apunta sin día va allí).
            androidx.compose.material3.Surface(
                onClick = onOpenNotes,
                shape = androidx.compose.foundation.shape.CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                modifier = Modifier.size(54.dp),
            ) {
                androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                    androidx.compose.material3.Icon(
                        Icons.Rounded.StickyNote2,
                        contentDescription = tr("Notas", "Notes", "Notes", "Notizen", "Note", "メモ"),
                        tint = com.wakeagenda.app.ui.theme.Amber,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            androidx.compose.material3.Surface(
                onClick = { context.startActivity(com.wakeagenda.app.voice.VoiceCommandActivity.intent(context, event = true)) },
                shape = androidx.compose.foundation.shape.CircleShape,
                color = androidx.compose.ui.graphics.Color.Transparent,
                shadowElevation = 4.dp,
                modifier = Modifier.size(54.dp),
            ) {
                androidx.compose.foundation.layout.Box(
                    Modifier.background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(androidx.compose.ui.graphics.Color(0xFFFF7A59), androidx.compose.ui.graphics.Color(0xFFE5484D)),
                        ),
                    ),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(
                        Icons.Rounded.Mic,
                        contentDescription = tr("Dictar un evento", "Dictate an event", "Dicter un événement", "Termin diktieren", "Detta un evento", "予定を音声で入力"),
                        tint = androidx.compose.ui.graphics.Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WeekStrip(
    state: AgendaUiState,
    onSelect: (LocalDate) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    val today = LocalDate.now()
    SoftCard(contentPadding = 10.dp) {
        Row(Modifier.swipeToNavigate(onPrev, onNext), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrev, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = tr(
                    "Semana anterior",
                    "Previous week",
                    "Semaine précédente",
                    "Vorherige Woche",
                    "Settimana precedente",
                    "前の週",
                ), tint = MaterialTheme.colorScheme.onSurface)
            }
            Row(Modifier.weight(1f)) {
                (0L..6L).map { state.weekStart.plusDays(it) }.forEach { date ->
                    val isSelected = date == state.selected
                    val isToday = date == today
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onSelect(date) }
                            .padding(vertical = 4.dp),
                    ) {
                        Text(
                            date.dayOfWeek.getDisplayName(TextStyle.SHORT, appLocale())
                                .take(3).replaceFirstChar { it.titlecase(appLocale()) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) Blue else if (isToday) BlueSoft else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                date.dayOfMonth.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (date in state.datesWithEvents) Blue else Color.Transparent),
                        )
                    }
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = tr(
                    "Semana siguiente",
                    "Next week",
                    "Semaine suivante",
                    "Nächste Woche",
                    "Settimana successiva",
                    "次の週",
                ), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun EmptyDay(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(Icons.Rounded.CalendarMonth, tint = Blue, background = BlueSoft, size = 96.dp)
        Spacer(Modifier.height(12.dp))
        Text(tr(
            "Día libre",
            "Day off",
            "Jour de repos",
            "Freier Tag",
            "Giorno libero",
            "休日",
        ), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
        Text(
            tr(
                "No hay eventos. Añade uno y verás la previsión del tiempo.",
                "No events. Add one and you will see the weather forecast.",
                "Aucun événement. Ajoutes-en un et tu verras la météo.",
                "Keine Termine. Füge einen hinzu und du siehst die Wettervorhersage.",
                "Nessun evento. Aggiungine uno e vedrai le previsioni del tempo.",
                "予定はありません。予定を追加すると天気予報が表示されます。",
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Botón redondo de la cabecera de la Agenda. Sobre el cielo ilustrado tiene que destacar: el principal va con el
 * degradado de «Nuevo evento» y el icono en blanco; el secundario, en la superficie de la app con el icono azul. Los dos
 * con sombra.
 */
@Composable
private fun AgendaHeaderButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val shape = CircleShape
    val glow = if (primary) Color(0x662F7BF5) else Color(0x33202840)
    Box(
        Modifier
            .size(52.dp)
            .shadow(8.dp, shape, ambientColor = glow, spotColor = glow)
            .clip(shape)
            .then(
                if (primary) Modifier.background(
                    androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(com.wakeagenda.app.ui.theme.BlueLight, com.wakeagenda.app.ui.theme.BlueViolet),
                    ),
                ) else Modifier.background(MaterialTheme.colorScheme.surface),
            )
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (primary) Color.White else com.wakeagenda.app.ui.theme.Blue,
            modifier = Modifier.size(28.dp),
        )
    }
}
