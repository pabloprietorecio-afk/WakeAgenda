package com.wakeagenda.app.ui.home

import com.wakeagenda.app.i18n.tr
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bolt
import com.wakeagenda.app.ui.components.QuickActionIcon
import androidx.compose.material.icons.automirrored.rounded.Undo
import com.wakeagenda.app.ui.alarms.nextRingText
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.Surface
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.alarm.NextAlarmCalculator
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.Recurrence
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.domain.usecase.SetAlarmEnabledUseCase
import com.wakeagenda.app.ui.agenda.EventTimeline
import com.wakeagenda.app.domain.model.isMultiDay
import com.wakeagenda.app.domain.model.lastDate
import com.wakeagenda.app.ui.alarms.repeatSummary
import com.wakeagenda.app.ui.alarms.timeText
import com.wakeagenda.app.ui.components.Avatar
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.SunriseHeader
import com.wakeagenda.app.ui.components.WakeLogo
import com.wakeagenda.app.ui.components.appSwitchColors
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.Green
import com.wakeagenda.app.ui.theme.GreenSoft
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft
import com.wakeagenda.app.ui.util.Quotes
import com.wakeagenda.app.ui.util.RotatingQuoteText
import com.wakeagenda.app.ui.util.DayPeriod
import com.wakeagenda.app.ui.util.dayPeriodFor
import com.wakeagenda.app.ui.util.greetingFor
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import com.wakeagenda.app.ui.theme.Violet
import com.wakeagenda.app.ui.util.relativeLabel
import com.wakeagenda.app.ui.util.rememberClockText
import com.wakeagenda.app.ui.components.WeatherBadge
import com.wakeagenda.app.ui.components.weatherVisual
import androidx.compose.ui.text.font.FontWeight
import com.wakeagenda.app.weather.EventWeatherRefresher
import com.wakeagenda.app.weather.WeatherService
import com.wakeagenda.app.weather.NearbyPlace
import com.wakeagenda.app.weather.NearbyPlacesService
import com.wakeagenda.app.weather.PlaceInfo
import com.wakeagenda.app.weather.PlaceInfoService
import com.wakeagenda.app.weather.PlaceKind
import com.wakeagenda.app.weather.NearbyResult
import kotlinx.coroutines.Job
import com.wakeagenda.app.ui.components.SkyKind
import com.wakeagenda.app.ui.components.WINDY_KMH
import com.wakeagenda.app.ui.components.skyKindFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject

data class NextAlarm(val alarm: Alarm, val at: ZonedDateTime)

data class HomeUiState(
    val name: String = "",
    val avatar: String = "",
    val nextAlarm: NextAlarm? = null,
    val nextEvent: Event? = null,
    val todayEvents: List<Event> = emptyList(),
    /** Cielo animado de la cabecera, según el tiempo de ahora en la ciudad elegida. */
    val sky: SkyKind = SkyKind.CLEAR,
    val windy: Boolean = false,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    alarms: AlarmRepository,
    events: EventRepository,
    prefs: UserPrefs,
    private val setEnabled: SetAlarmEnabledUseCase,
    private val eventRepository: EventRepository,
    private val weatherRefresher: EventWeatherRefresher,
    private val weatherService: WeatherService,
    private val userPrefs: UserPrefs,
    private val nearby: NearbyPlacesService,
    private val placeInfo: PlaceInfoService,
    private val newsService: com.wakeagenda.app.morning.NewsService,
    private val placeService: com.wakeagenda.app.weather.PlaceService,
    private val homeLocator: com.wakeagenda.app.weather.HomeLocator,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val radioPlayer: com.wakeagenda.app.morning.RadioPlayer,
    private val tvChannelsService: com.wakeagenda.app.tv.TvChannelsService,
    private val timer: com.wakeagenda.app.alarm.TimerManager,
    private val saveAlarm: com.wakeagenda.app.domain.usecase.SaveAlarmUseCase,
    skyNow: com.wakeagenda.app.scenery.SkyNow,
) : ViewModel() {

    fun startTimer(minutes: Int) = timer.start(minutes)
    fun pauseTimer(id: Long) = timer.pause(id)
    fun resumeTimer(id: Long) = timer.resume(id)
    fun removeTimer(id: Long) = timer.remove(id)

    /** Alarma rápida: guarda una alarma de una sola vez que suena dentro de [minutes] y avisa con el texto «Sonará en…». */
    fun quickAlarm(minutes: Int, label: String, onSaved: (com.wakeagenda.app.domain.model.Alarm) -> Unit) {
        val at = com.wakeagenda.app.alarm.QuickTime.alarmTime(java.time.ZonedDateTime.now(), minutes)
        val alarm = com.wakeagenda.app.domain.model.Alarm(
            hour = at.hour, minute = at.minute, label = label,
            repeatMode = com.wakeagenda.app.domain.model.RepeatMode.ONCE,
            dateEpochDay = at.toLocalDate().toEpochDay(),
        )
        viewModelScope.launch { onSaved(alarm.copy(id = saveAlarm(alarm))) }
    }

    /** Todos los temporizadores (en marcha y pausados): las tarjetas de la pantalla principal. */
    val timers: StateFlow<List<com.wakeagenda.app.alarm.RunningTimer>> = timer.countdowns

    private val _tvChannels = MutableStateFlow<com.wakeagenda.app.tv.TvChannelsResult?>(null)
    val tvChannels: StateFlow<com.wakeagenda.app.tv.TvChannelsResult?> = _tvChannels

    fun loadTvChannels() {
        if (_tvChannels.value is com.wakeagenda.app.tv.TvChannelsResult.Ready) return
        _tvChannels.value = null
        viewModelScope.launch { _tvChannels.value = tvChannelsService.load() }
    }


    val favoriteTv: StateFlow<Set<String>> = userPrefs.favoriteTv
    val favoriteRadio: StateFlow<Set<String>> = userPrefs.favoriteRadio
    fun toggleFavoriteTv(name: String) = userPrefs.toggleFavoriteTv(name)
    fun toggleFavoriteRadio(name: String) = userPrefs.toggleFavoriteRadio(name)

    val radioState: StateFlow<com.wakeagenda.app.morning.RadioState> = radioPlayer.state
    fun playRadio(station: com.wakeagenda.app.morning.RadioStation) = radioPlayer.play(station)
    fun stopRadio() = radioPlayer.stop()
    fun restartRadio() = radioPlayer.restart()


    private val _tip = MutableStateFlow<TipState>(TipState.Loading)
    val tip: StateFlow<TipState> = _tip
    suspend fun describePlace(place: NearbyPlace, kind: PlaceKind): PlaceInfo = placeInfo.describe(place, kind)

    private var tipShift = 0
    private var tipJob: Job? = null

    /** Busca un lugar real cerca de la ciudad elegida; [another] pasa a la siguiente categoría. */
    fun loadTip(another: Boolean = false) {
        if (another) tipShift++
        tipJob?.cancel()
        tipJob = viewModelScope.launch {
            _tip.value = TipState.Loading
            // Ubicación actual del móvil si hay permiso; si no, la ciudad elegida.
            val where = locate(withName = true)
            if (where == null) {
                _tip.value = TipState.NoCity
                return@launch
            }
            val (lat, lon) = where.first
            val cityName = where.second.orEmpty()
            val fromGps = where.third
            val today = LocalDate.now()
            // Si la categoría de hoy no tiene resultados se prueba la siguiente (máx. 3).
            var networkDetail: String? = null
            repeat(3) { attempt ->
                val kind = DailyTip.kindFor(today, tipShift + attempt)
                when (val result = nearby.search(kind, lat, lon)) {
                    is NearbyResult.Success -> {
                        val top = result.places.sortedBy { it.distanceMeters }.take(5)
                        if (top.isNotEmpty()) {
                            val place = top[DailyTip.pickIndex(today, tipShift, top.size)]
                            tipShift += attempt
                            _tip.value = TipState.Ready(kind, place, cityName, fromGps)
                            return@launch
                        }
                    }
                    is NearbyResult.NetworkError -> networkDetail = result.detail
                    else -> Unit
                }
            }
            _tip.value = TipState.Failed(
                if (networkDetail != null) {
                    tr(
                        "No he podido consultar los lugares. Comprueba tu conexión e inténtalo de nuevo.",
                        "Could not look up places. Check your connection and try again.",
                        "Impossible de rechercher des lieux. Vérifie ta connexion et réessaie.",
                        "Orte konnten nicht gesucht werden. Prüfe deine Verbindung und versuche es erneut.",
                        "Impossibile cercare i luoghi. Controlla la connessione e riprova.",
                        "場所を検索できませんでした。接続を確認してもう一度お試しください。",
                    ) +
                        if (networkDetail!!.isBlank()) "" else "\n($networkDetail)"
                } else {
                    tr(
                        "No he encontrado planes cerca de tu ciudad ahora mismo.",
                        "I couldn't find plans near your city right now.",
                        "Je n’ai pas trouvé de plans près de ta ville pour le moment.",
                        "Ich habe gerade keine Pläne in der Nähe deiner Stadt gefunden.",
                        "Al momento non ho trovato piani vicino alla tua città.",
                        "今はあなたの都市の近くでプランが見つかりませんでした。",
                    )
                },
            )
        }
    }

    // Compartido con el paisaje de las demás pestañas.
    private val skyState = skyNow.state

    /** Tiempo de ahora en la ciudad elegida (para el icono del botón); null si aún no se conoce. */
    private val _current = MutableStateFlow<com.wakeagenda.app.weather.CurrentWeather?>(null)
    val current: StateFlow<com.wakeagenda.app.weather.CurrentWeather?> = _current

    /** Titulares de la zona; null mientras se descargan. */
    private val _news = MutableStateFlow<com.wakeagenda.app.morning.NewsResult?>(null)
    val news: StateFlow<com.wakeagenda.app.morning.NewsResult?> = _news

    fun homeCountry(): String? = userPrefs.homePlace.value?.countryCode

    fun loadNews() {
        _news.value = null
        viewModelScope.launch {
            _news.value = newsService.headlines(userPrefs.homePlace.value?.countryCode, maxItems = 24)
        }
    }

    /** Índice del titular que se está leyendo en voz alta; -1 si no se lee nada. */
    private val _reading = MutableStateFlow(-1)
    val reading: StateFlow<Int> = _reading
    private var newsSpeaker: com.wakeagenda.app.morning.MorningSpeaker? = null
    private var readJob: Job? = null

    fun toggleReadNews() {
        if (_reading.value >= 0) stopReading() else startReading()
    }

    private fun startReading() {
        val items = (_news.value as? com.wakeagenda.app.morning.NewsResult.Headlines)?.items ?: return
        readJob?.cancel()
        readJob = viewModelScope.launch {
            val voice = newsSpeaker ?: com.wakeagenda.app.morning.MorningSpeaker(
                appContext, android.media.AudioAttributes.USAGE_MEDIA,
            ).also { newsSpeaker = it }
            for ((index, item) in items.withIndex()) {
                _reading.value = index
                if (!voice.speak(item.spoken, com.wakeagenda.app.morning.NewsService.headlinesLocale())) break
            }
            _reading.value = -1
        }
    }

    fun stopReading() {
        readJob?.cancel()
        newsSpeaker?.stop()
        _reading.value = -1
    }

    override fun onCleared() {
        stopReading()
        newsSpeaker?.shutdown()
        // La radio no se para aquí: sigue de fondo hasta que se pare desde la app o la notificación.
        super.onCleared()
    }

    /** Detecta la ciudad y el país con el GPS (ver [com.wakeagenda.app.weather.HomeLocator]). */
    fun detectHome() {
        viewModelScope.launch { homeLocator.detect() }
    }

    fun locationAskedAtStart(): Boolean = userPrefs.locationPermissionAsked
    fun markLocationAskedAtStart() { userPrefs.locationPermissionAsked = true }
    fun hasLocationPermission(): Boolean = placeService.hasLocationPermission()

    private val _forecast = MutableStateFlow<ForecastState>(ForecastState.Loading)
    val forecast: StateFlow<ForecastState> = _forecast
    private var forecastJob: Job? = null

    /**
     * Coordenadas del tiempo: la ubicación actual del móvil si hay permiso y responde; si no, la ciudad
     * elegida en «Más → Mi ciudad». Devuelve también el nombre y si viene del GPS.
     */
    private suspend fun locate(withName: Boolean): Triple<Pair<Double, Double>, String?, Boolean>? {
        if (placeService.hasLocationPermission()) {
            val fix = placeService.currentLocation()
            if (fix != null) {
                val name = if (withName) placeService.reverse(fix.latitude, fix.longitude)?.name else null
                return Triple(fix.latitude to fix.longitude, name ?: if (withName) tr(
                    "Tu ubicación",
                    "Your location",
                    "Ta position",
                    "Dein Standort",
                    "La tua posizione",
                    "現在地",
                ) else null, true)
            }
        }
        val home = userPrefs.homePlace.value ?: return null
        return Triple(home.latitude to home.longitude, home.name, false)
    }

    /** Lugar elegido en la ventana del tiempo para consultar otro sitio (null = donde está el usuario). Solo para esa ventana. */
    private var forecastPlace: com.wakeagenda.app.weather.Place? = null

    /** Consulta el tiempo de [place] en la ventana del tiempo; null vuelve a la ubicación del usuario. */
    fun chooseForecastPlace(place: com.wakeagenda.app.weather.Place?) {
        forecastPlace = place
        loadForecast()
    }

    /** Al cerrar la ventana del tiempo, la próxima vez vuelve a abrirse con la ubicación del usuario. */
    fun resetForecastPlace() {
        forecastPlace = null
    }

    suspend fun searchPlaces(query: String): List<com.wakeagenda.app.weather.Place> =
        runCatching { placeService.search(query) }.getOrDefault(emptyList())

    /** Descarga hoy y los 5 días siguientes del lugar donde está el usuario (o su ciudad elegida, o el lugar consultado). */
    fun loadForecast() {
        forecastJob?.cancel()
        forecastJob = viewModelScope.launch {
            _forecast.value = ForecastState.Loading
            val place = forecastPlace
            val where = place?.let { Triple(it.latitude to it.longitude, it.name, false) }
                ?: locate(withName = true)
            if (where == null) {
                _forecast.value = ForecastState.NoCity
                return@launch
            }
            // Otro lugar: horas, amanecer y anochecer en su hora local (Canarias va una hora por detrás de Madrid).
            val device = java.time.ZoneId.systemDefault()
            val zone = place?.let { com.wakeagenda.app.weather.PlaceZones.zoneFor(it.countryCode, it.latitude, it.longitude) } ?: device
            val data = weatherService.weekForecast(where.first.first, where.first.second, zone)
            _forecast.value = if (data == null) ForecastState.Failed else ForecastState.Ready(
                where.second.orEmpty(),
                data,
                where.third,
                chosen = place != null,
                zone = zone.takeUnless { com.wakeagenda.app.weather.PlaceZones.sameTimeNow(it, device) },
            )
        }
    }

    init {
        detectHome()
        // Tiempo de ahora en la ciudad elegida; se renueva cada 30 min mientras la pantalla está viva.
        viewModelScope.launch {
            userPrefs.homePlace.collectLatest { home ->
                if (home == null) {
                    skyState.value = SkyKind.CLEAR to false
                    _current.value = null
                    return@collectLatest
                }
                while (true) {
                    val coords = locate(withName = false)?.first ?: (home.latitude to home.longitude)
                    weatherService.currentConditions(coords.first, coords.second)?.let {
                        _current.value = it
                        skyState.value = skyKindFor(it.code) to (it.windKmh >= WINDY_KMH)
                    }
                    delay(30 * 60_000L)
                }
            }
        }
        // Renueva el tiempo previsto de los eventos próximos con ubicación (en segundo plano).
        viewModelScope.launch {
            weatherRefresher.refresh(eventRepository.getUpcoming(System.currentTimeMillis()))
        }
    }

    val state: StateFlow<HomeUiState> = combine(
        alarms.observeAlarms(),
        events.observeEvents(),
        prefs.name,
        prefs.avatar,
        skyState,
    ) { alarmList, eventList, name, avatar, sky ->
        val now = ZonedDateTime.now()
        val zone = ZoneId.systemDefault()
        val nextAlarm = alarmList
            .filter { it.enabled }
            .mapNotNull { alarm -> NextAlarmCalculator.next(alarm, now)?.let { NextAlarm(alarm, it) } }
            .minByOrNull { it.at }
        val nowMillis = System.currentTimeMillis()
        val nextEvent = Recurrence.next(eventList, nowMillis, zone)
        val today = LocalDate.now()
        val todayEvents = Recurrence.occurrencesOn(eventList, today, zone)
        HomeUiState(name, avatar, nextAlarm, nextEvent, todayEvents, sky.first, sky.second)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun disable(alarm: Alarm) {
        viewModelScope.launch { setEnabled(alarm, false) }
    }
}

@Composable
fun HomeScreen(
    onNewAlarm: () -> Unit,
    onNewEvent: () -> Unit,
    onEditAlarm: (Long) -> Unit,
    onEditEvent: (Event) -> Unit,
    onOpenAgenda: () -> Unit,
    onOpenPremium: () -> Unit = {},
    onOpenMore: () -> Unit,
    onOpenNotes: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val timers by viewModel.timers.collectAsStateWithLifecycle()
    var showTimerList by remember { mutableStateOf(false) }
    // Ficha de un evento (al tocar «Próximo evento» o uno de hoy): la misma vista que en la agenda, sin riesgo de
    // cambiar nada sin querer; «Editar» lleva al formulario.
    var eventDetail by remember { mutableStateOf<Event?>(null) }
    val eventOpener: com.wakeagenda.app.ui.agenda.EventOpenViewModel = hiltViewModel()
    eventDetail?.let { shown ->
        com.wakeagenda.app.ui.agenda.DayEventsDialog(
            date = Instant.ofEpochMilli(shown.startMillis).atZone(ZoneId.systemDefault()).toLocalDate(),
            events = listOf(shown),
            onEdit = { eventDetail = null; onEditEvent(it) },
            onDelete = eventOpener::delete,
            onDismiss = { eventDetail = null },
        )
    }
    var showTip by rememberSaveable { mutableStateOf(false) }
    var showForecast by rememberSaveable { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    var askedLocation by rememberSaveable { mutableStateOf(false) }
    val locationPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.detectHome()
        if (showForecast) viewModel.loadForecast()
        if (showTip) viewModel.loadTip()
    }
    // Primera vez: se pide el permiso de ubicación al abrir, para detectar ciudad y país automáticamente.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!viewModel.hasLocationPermission() && !viewModel.locationAskedAtStart()) {
            viewModel.markLocationAskedAtStart()
            locationPermission.launch(
                arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION),
            )
        }
    }
    var showNews by rememberSaveable { mutableStateOf(false) }
    val premiumVm: com.wakeagenda.app.ads.AdsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
    if (showNews) {
        val news by viewModel.news.collectAsStateWithLifecycle()
        val reading by viewModel.reading.collectAsStateWithLifecycle()
        NewsDialog(
            result = news,
            readingIndex = reading,
            radioStations = com.wakeagenda.app.morning.RadioStations.forCountry(viewModel.homeCountry()),
            radioState = viewModel.radioState.collectAsStateWithLifecycle().value,
            onPlayRadio = viewModel::playRadio,
            onStopRadio = viewModel::stopRadio,
            tvChannels = viewModel.tvChannels.collectAsStateWithLifecycle().value,
            onLoadTv = viewModel::loadTvChannels,
            favoriteTv = viewModel.favoriteTv.collectAsStateWithLifecycle().value,
            onToggleFavoriteTv = viewModel::toggleFavoriteTv,
            favoriteRadio = viewModel.favoriteRadio.collectAsStateWithLifecycle().value,
            onToggleFavoriteRadio = viewModel::toggleFavoriteRadio,
            onWatchTv = {
                viewModel.stopRadio()
                viewModel.stopReading()
            },
            isPremium = premiumVm.isPremium.collectAsStateWithLifecycle().value,
            onGoPremium = {
                showNews = false
                onOpenPremium()
            },
            onToggleRead = viewModel::toggleReadNews,
            onDismiss = {
                viewModel.stopReading()
                showNews = false
            },
        )
    }
    val current by viewModel.current.collectAsStateWithLifecycle()
    if (showForecast) {
        val forecast by viewModel.forecast.collectAsStateWithLifecycle()
        WeatherForecastDialog(
            state = forecast,
            onDismiss = { showForecast = false; viewModel.resetForecastPlace() },
            onSearch = viewModel::searchPlaces,
            onChoosePlace = viewModel::chooseForecastPlace,
        )
    }
    if (showTip) {
        val tip by viewModel.tip.collectAsStateWithLifecycle()
        DailyTipDialog(
            state = tip,
            loadInfo = viewModel::describePlace,
            onAnother = { viewModel.loadTip(another = true) },
            onDismiss = { showTip = false },
        )
    }

    // Letra grande o pantalla estrecha: lo que va lado a lado se apila y la pantalla pasa a desplazarse.
    val stack = com.wakeagenda.app.ui.components.shouldStack()
    Column(
        Modifier
            .fillMaxSize()
            .then(if (stack) Modifier.verticalScroll(rememberScrollState()) else Modifier),
    ) {
        // Cabecera con amanecer, saludo y logo
        Box(Modifier.fillMaxWidth()) {
            val hour by produceState(LocalTime.now().hour) {
                while (true) {
                    delay(60_000)
                    value = LocalTime.now().hour
                }
            }
            val period = dayPeriodFor(hour)
            SunriseHeader(Modifier.matchParentSize(), period = period, hour = hour, sky = state.sky, windy = state.windy)
            Column(
                Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WakeLogo(Modifier.weight(1f))
                    val clock by rememberClockText()
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Avatar(
                            avatar = state.avatar,
                            size = 48.dp,
                            background = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .shadow(4.dp, CircleShape)
                                .clickable(onClick = onOpenMore),
                        )
                        Text(
                            clock,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        if (timers.isNotEmpty()) {
                            // Una sola píldora (la que antes acaba) y, si hay más, un «+N»: dos píldoras juntas
                            // estrechaban el logo hasta ponerlo en vertical.
                            val next = timers.minByOrNull { t ->
                                t.endAt?.minus(System.currentTimeMillis()) ?: (t.remainingMs ?: Long.MAX_VALUE)
                            }!!
                            Box(Modifier.padding(top = 6.dp)) {
                                HomeTimerChip(next) { showTimerList = true }
                                if (timers.size > 1) {
                                    Text(
                                        "+${timers.size - 1}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 6.dp, y = (-6).dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFFF8A3D))
                                            .padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Mismo tamaño que el título «WakeAgenda»: una sola línea, nombre incluido.
                    Text(
                        if (state.name.isBlank()) greetingFor(hour) else "${greetingFor(hour)}, ${state.name}",
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp, lineHeight = 28.sp),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        if (period == DayPeriod.NIGHT) Icons.Rounded.NightsStay else Icons.Rounded.WbSunny,
                        contentDescription = null,
                        tint = if (period == DayPeriod.NIGHT) Violet else Amber,
                        modifier = Modifier.size(26.dp),
                    )
                }
                val radio by viewModel.radioState.collectAsStateWithLifecycle()
                RadioStrip(radio, onStop = viewModel::stopRadio, onRestart = viewModel::restartRadio)
                // Botonera translúcida ovalada: noticias, tiempo y sugerencia del día, junto a la frase.
                com.wakeagenda.app.ui.components.StackOrRow(
                    stack = stack,
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp),
                    spacing = 10.dp,
                    first = { flex ->
                    Box(
                        flex
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.62f))
                            .heightIn(min = 64.dp)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        RotatingQuoteText(
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    },
                    second = {
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.40f))
                            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // «Avísame por voz»: el mismo dictado con bocadillo que el widget y los ajustes rápidos.
                        HeaderRoundButton(
                            icon = Icons.Rounded.Mic,
                            description = tr("Avísame por voz", "Voice reminder", "Rappel vocal", "Sprach-Erinnerung", "Promemoria vocale", "音声リマインダー"),
                            colors = listOf(Color(0xFFFF7A59), Color(0xFFE5484D)),
                            size = PanelButtonSize,
                            onClick = { context.startActivity(com.wakeagenda.app.voice.VoiceCommandActivity.intent(context)) },
                        )
                        HeaderRoundButton(
                            icon = com.wakeagenda.app.ui.icons.NewsIcon,
                            description = tr("Noticias", "News", "Actualités", "Nachrichten", "Notizie", "ニュース"),
                            colors = listOf(Color(0xFF5B8DEF), Color(0xFF3A57D6)),
                            size = PanelButtonSize,
                            onClick = {
                                showNews = true
                                viewModel.loadNews()
                            },
                        )
                        HeaderRoundButton(
                            icon = weatherIconFor(current?.code ?: 2, current?.isDay ?: (period != DayPeriod.NIGHT)),
                            description = tr(
                                "Previsión del tiempo",
                                "Weather forecast",
                                "Prévisions météo",
                                "Wettervorhersage",
                                "Previsioni del tempo",
                                "天気予報",
                            ),
                            colors = listOf(Color(0xFF38C6D9), Color(0xFF1F8FBF)),
                            size = PanelButtonSize,
                            onClick = {
                                showForecast = true
                                val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
                                    androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                if (!granted && !askedLocation) {
                                    // Se pide una sola vez, para mostrar el tiempo de donde está el usuario.
                                    askedLocation = true
                                    locationPermission.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION))
                                } else {
                                    viewModel.loadForecast()
                                }
                            },
                        )
                        HeaderRoundButton(
                            icon = Icons.Rounded.Lightbulb,
                            description = tr("Sugerencia del día", "Idea of the day", "Idée du jour", "Idee des Tages", "Idea del giorno", "今日のアイデア"),
                            colors = listOf(Color(0xFFFFC53D), Color(0xFFF08A24)),
                            size = PanelButtonSize,
                            onClick = {
                                showTip = true
                                val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
                                    androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                if (!granted && !askedLocation) {
                                    askedLocation = true
                                    locationPermission.launch(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION))
                                } else {
                                    viewModel.loadTip()
                                }
                            },
                        )
                    }
                    },
                )
            }
        }

        Column(
            Modifier
                .then(if (stack) Modifier else Modifier.weight(1f))
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            com.wakeagenda.app.ui.components.StackOrRow(
                stack = stack,
                modifier = Modifier.fillMaxWidth(),
                spacing = 14.dp,
                equalHeight = true,
                secondFlexible = true,
                first = { flex ->
                NextAlarmCard(
                    next = state.nextAlarm,
                    onClick = { state.nextAlarm?.let { onEditAlarm(it.alarm.id) } ?: onNewAlarm() },
                    onDisable = viewModel::disable,
                    modifier = flex,
                )
                },
                second = { flex ->
                NextEventCard(
                    event = state.nextEvent,
                    // Primero la ficha del evento (la misma que en la agenda); desde ella, «Editar».
                    onClick = { state.nextEvent?.let { eventDetail = it } ?: onNewEvent() },
                    modifier = flex,
                )
                },
            )

            // Atajos bajo «Nueva alarma»: alarma rápida y temporizador.
            var quickSheet by remember { mutableStateOf<com.wakeagenda.app.ui.alarms.QuickMode?>(null) }
            val context = androidx.compose.ui.platform.LocalContext.current
            // Mismo reparto que las tarjetas de arriba: mitad izquierda (los tres iconos, cuadrados, bajo «Próxima alarma»)
            // y mitad derecha («Nuevo evento», bajo «Próximo evento»), con el mismo hueco entre ambas.
            com.wakeagenda.app.ui.components.StackOrRow(
                stack = stack,
                modifier = Modifier.fillMaxWidth(),
                spacing = if (stack) 12.dp else 14.dp,
                secondFlexible = true,
                first = { flex ->
                // Apilado, los tres cuadrados no pasan de 84 dp para no ocupar media pantalla.
                Row(
                    if (stack) Modifier.fillMaxWidth().heightIn(max = 84.dp) else flex,
                    horizontalArrangement = Arrangement.spacedBy(if (stack) 12.dp else 8.dp, Alignment.CenterHorizontally),
                ) {
                    QuickActionIcon(
                        Icons.Rounded.Alarm, Icons.Rounded.Add,
                        tr("Nueva alarma", "New alarm", "Nouvelle alarme", "Neuer Wecker", "Nuova sveglia", "新しいアラーム"),
                        Modifier.weight(1f, fill = !stack).aspectRatio(1f, matchHeightConstraintsFirst = stack),
                        onClick = onNewAlarm,
                    )
                    QuickActionIcon(
                        Icons.Rounded.Alarm, Icons.Rounded.Bolt,
                        tr("Alarma rápida", "Quick alarm", "Alarme rapide", "Schnellwecker", "Sveglia rapida", "クイックアラーム"),
                        Modifier.weight(1f, fill = !stack).aspectRatio(1f, matchHeightConstraintsFirst = stack),
                    ) { quickSheet = com.wakeagenda.app.ui.alarms.QuickMode.ALARM }
                    QuickActionIcon(
                        Icons.Rounded.Timer, Icons.AutoMirrored.Rounded.Undo,
                        tr("Temporizador", "Timer", "Minuteur", "Timer", "Timer", "タイマー"),
                        Modifier.weight(1f, fill = !stack).aspectRatio(1f, matchHeightConstraintsFirst = stack),
                    ) { quickSheet = com.wakeagenda.app.ui.alarms.QuickMode.TIMER }
                }
                },
                second = { flex ->
                BigButton(
                    text = tr("Nuevo evento", "New event", "Nouvel événement", "Neuer Termin", "Nuovo evento", "新しい予定"),
                    onClick = onNewEvent,
                    icon = Icons.Rounded.Add,
                    style = ButtonStyle.Blue,
                    compact = true,
                    modifier = flex.heightIn(min = 54.dp),
                )
                },
            )
            quickSheet?.let { mode ->
                com.wakeagenda.app.ui.alarms.QuickSheet(
                    mode = mode,
                    onDismiss = { quickSheet = null },
                    timers = timers,
                    onPause = { id -> viewModel.pauseTimer(id) },
                    onResume = { id -> viewModel.resumeTimer(id) },
                    onRemove = { id -> viewModel.removeTimer(id) },
                    onStart = { minutes ->
                        quickSheet = null
                        if (mode == com.wakeagenda.app.ui.alarms.QuickMode.ALARM) {
                            viewModel.quickAlarm(minutes, tr("Alarma rápida", "Quick alarm", "Alarme rapide", "Schnellwecker", "Sveglia rapida", "クイックアラーム")) { saved ->
                                android.widget.Toast.makeText(context, saved.nextRingText(), android.widget.Toast.LENGTH_LONG).show()
                            }
                        } else {
                            viewModel.startTimer(minutes)
                            android.widget.Toast.makeText(
                                context,
                                tr("Temporizador en marcha: ${com.wakeagenda.app.alarm.QuickTime.describe(minutes)}", "Timer started: ${com.wakeagenda.app.alarm.QuickTime.describe(minutes)}", "Minuteur lancé : ${com.wakeagenda.app.alarm.QuickTime.describe(minutes)}", "Timer läuft: ${com.wakeagenda.app.alarm.QuickTime.describe(minutes)}", "Timer avviato: ${com.wakeagenda.app.alarm.QuickTime.describe(minutes)}", "タイマー開始：${com.wakeagenda.app.alarm.QuickTime.describe(minutes)}"),
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
            }

            if (showTimerList) {
                com.wakeagenda.app.ui.alarms.TimerListSheet(
                    timers = timers,
                    onDismiss = { showTimerList = false },
                    onPause = { id -> viewModel.pauseTimer(id) },
                    onResume = { id -> viewModel.resumeTimer(id) },
                    onRemove = { id -> viewModel.removeTimer(id) },
                )
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(tr(
                    "Hoy",
                    "Today",
                    "Aujourd’hui",
                    "Heute",
                    "Oggi",
                    "今日",
                ), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, maxLines = 1)
                Spacer(Modifier.width(10.dp))
                // Pósits sin fecha: acceso directo con cuántas notas hay.
                val notesVm: com.wakeagenda.app.ui.notes.NotesViewModel = hiltViewModel()
                val noteCount = notesVm.notes.collectAsStateWithLifecycle().value?.size ?: 0
                Surface(
                    onClick = onOpenNotes,
                    shape = RoundedCornerShape(18.dp),
                    color = com.wakeagenda.app.ui.theme.AmberSoft,
                    contentColor = com.wakeagenda.app.ui.theme.Amber,
                ) {
                    Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.StickyNote2, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            tr("Notas", "Notes", "Notes", "Notizen", "Note", "メモ") + if (noteCount > 0) " · $noteCount" else "",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(onClick = onOpenAgenda)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr(
                        "Ver agenda",
                        "See agenda",
                        "Voir l’agenda",
                        "Agenda ansehen",
                        "Vedi agenda",
                        "アジェンダを見る",
                    ), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Banner ocasional: a los 10 s de abrir Inicio y luego cada 2 min, 30 s cada vez. Se superpone al hueco de «Hoy».
            val adsViewModel: com.wakeagenda.app.ads.AdsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
            val adsEnabled by adsViewModel.adsEnabled.collectAsStateWithLifecycle()
            var homeAdShown by remember { mutableStateOf(false) }
            var homeAdFailed by remember { mutableStateOf(false) }
            androidx.compose.runtime.LaunchedEffect(adsEnabled) {
                if (!adsEnabled) {
                    homeAdShown = false
                    return@LaunchedEffect
                }
                kotlinx.coroutines.delay(10_000)
                while (true) {
                    homeAdShown = true
                    kotlinx.coroutines.delay(30_000)
                    homeAdShown = false
                    kotlinx.coroutines.delay(120_000)
                }
            }
            // Lo que cabe: la pantalla no se desplaza, así que se enseñan tantos eventos como espacio quede.
            BoxWithConstraints(
                (if (stack) Modifier.heightIn(min = EVENT_SLOT_HEIGHT * 2) else Modifier.weight(1f)).fillMaxWidth(),
            ) {
                // Apilada (con desplazamiento) no hay alto máximo: se enseñan todos los de hoy.
                val slots = if (maxHeight == androidx.compose.ui.unit.Dp.Infinity) Int.MAX_VALUE else (maxHeight / EVENT_SLOT_HEIGHT).toInt()
                val events = state.todayEvents
                when {
                    slots <= 0 -> Unit
                    events.isEmpty() -> SoftCard {
                        Text(
                            tr(
                                "Hoy no tienes eventos. Buen momento para planificar.",
                                "No events today. A good moment to plan ahead.",
                                "Aucun événement aujourd’hui. Bon moment pour planifier.",
                                "Heute keine Termine. Ein guter Moment zum Vorausplanen.",
                                "Nessun evento oggi. Un buon momento per pianificare.",
                                "今日は予定がありません。先の計画を立てるチャンスです。",
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> {
                        val shown = if (events.size <= slots) events.size else (slots - 1).coerceAtLeast(1)
                        Column {
                            EventTimeline(events.take(shown), onEventClick = { eventDetail = it }, day = java.time.LocalDate.now())
                            if (events.size > shown) {
                                Text(
                                    tr(
                                        "+${events.size - shown} más en la agenda",
                                        "+${events.size - shown} more in the agenda",
                                        "+${events.size - shown} de plus dans l’agenda",
                                        "+${events.size - shown} weitere in der Agenda",
                                        "+${events.size - shown} altri nell’agenda",
                                        "アジェンダにほか ${events.size - shown} 件",
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.clickable(onClick = onOpenAgenda).padding(vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                // Sale siempre que toca, encima de lo que haya en este hueco.
                if (adsEnabled && !homeAdFailed) {
                    com.wakeagenda.app.ads.BannerAd(
                        visible = homeAdShown,
                        onLoadedChange = { homeAdFailed = !it },
                        onRemoveAds = onOpenPremium,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                            .padding(vertical = 4.dp),
                    )
                }
            }
        }
    }
}

private val EVENT_SLOT_HEIGHT = 84.dp

@Composable
private fun NextAlarmCard(
    next: NextAlarm?,
    onClick: () -> Unit,
    onDisable: (Alarm) -> Unit,
    modifier: Modifier = Modifier,
) {
    SoftCard(modifier = modifier, onClick = onClick, container = OrangeSoft) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Alarm, contentDescription = null, tint = Orange, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                com.wakeagenda.app.ui.components.AutoShrinkText(tr(
                    "Próxima alarma",
                    "Next alarm",
                    "Prochaine alarme",
                    "Nächster Wecker",
                    "Prossima sveglia",
                    "次のアラーム",
                ), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            if (next != null) {
                com.wakeagenda.app.ui.components.AutoShrinkText(
                    next.alarm.timeText(),
                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 38.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    minFontSize = 22.sp,
                )
                Text(
                    next.alarm.label.ifBlank { next.alarm.repeatSummary() },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    Text(
                        next.at.toLocalDate().relativeLabel(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = true,
                        onCheckedChange = { onDisable(next.alarm) },
                        colors = appSwitchColors(Orange),
                    )
                }
            } else {
                Text(tr(
                    "Sin alarmas activas",
                    "No active alarms",
                    "Aucune alarme active",
                    "Keine aktiven Wecker",
                    "Nessuna sveglia attiva",
                    "有効なアラームはありません",
                ), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    tr(
                        "Crea una y despierta a tiempo",
                        "Create one and wake up on time",
                        "Crées-en une et réveille-toi à l’heure",
                        "Erstelle einen und wach pünktlich auf",
                        "Creane una e svegliati in orario",
                        "アラームを作って時間どおりに起きましょう",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NextEventCard(event: Event?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    SoftCard(modifier = modifier, onClick = onClick, container = BlueSoft.copy(alpha = 0.55f)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = Blue, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                com.wakeagenda.app.ui.components.AutoShrinkText(tr(
                    "Próximo evento",
                    "Next event",
                    "Prochain événement",
                    "Nächster Termin",
                    "Prossimo evento",
                    "次の予定",
                ), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            if (event != null) {
                val start = Instant.ofEpochMilli(event.startMillis).atZone(ZoneId.systemDefault())
                Text(
                    event.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        event.allDay && event.isMultiDay() -> "${start.toLocalDate().relativeLabel()} → ${event.lastDate().relativeLabel()}"
                        event.allDay -> "${start.toLocalDate().relativeLabel()} · " + tr("Todo el día", "All day", "Toute la journée", "Ganztägig", "Tutto il giorno", "終日")
                        event.isMultiDay() -> "${start.toLocalDate().relativeLabel()} ${"%02d:%02d".format(start.hour, start.minute)} → ${event.lastDate().relativeLabel()}"
                        else -> "${start.toLocalDate().relativeLabel()} · ${"%02d:%02d".format(start.hour, start.minute)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (event.location.isNotBlank()) {
                    WeatherBadge(
                        code = event.weatherCode,
                        tempC = event.weatherTempC,
                        iconSize = 26.dp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                event.weatherAdvice?.let {
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Top) {
                        val adviceVisual = weatherVisual(event.weatherCode ?: 0)
                        Icon(adviceVisual.icon, contentDescription = null, tint = adviceVisual.tint, modifier = Modifier.size(18.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            } else {
                Text(tr(
                    "Sin eventos próximos",
                    "No upcoming events",
                    "Aucun événement à venir",
                    "Keine anstehenden Termine",
                    "Nessun evento in arrivo",
                    "今後の予定はありません",
                ), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    tr(
                        "Añade uno y verás el tiempo previsto",
                        "Add one and you will see the forecast",
                        "Ajoutes-en un et tu verras les prévisions",
                        "Füge einen hinzu und du siehst die Vorhersage",
                        "Aggiungine uno e vedrai le previsioni",
                        "予定を追加すると天気予報が表示されます",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Tamaño de los cuatro botones de la botonera de la cabecera. */
private val PanelButtonSize = 46.dp

/** Botón redondo de la cabecera: degradado propio de cada función e icono blanco. */
@Composable
private fun HeaderRoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    colors: List<Color>,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp = 48.dp,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.Transparent,
        shadowElevation = 4.dp,
        modifier = Modifier.size(size),
    ) {
        Box(
            Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(colors)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(size * 0.56f))
        }
    }
}


/** Reloj digital del temporizador en marcha: píldora oscura con los dígitos en naranja que cuentan hacia atrás. */
@Composable
private fun HomeTimerChip(
    timer: com.wakeagenda.app.alarm.RunningTimer,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer.id, timer.paused, timer.endAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    val remaining = if (timer.paused) (timer.remainingMs ?: 0L) else (timer.endAt!! - now).coerceAtLeast(0L)
    val urgent = !timer.paused && remaining in 1..10_000
    Row(
        modifier
            .clickable(onClick = onClick)
            .shadow(6.dp, RoundedCornerShape(50))
            .clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(listOf(Color(0xFF2A2F45), Color(0xFF14172A))))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            if (timer.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Timer,
            contentDescription = null,
            tint = Color(0xFFFFB066),
            modifier = Modifier.size(16.dp),
        )
        Text(
            com.wakeagenda.app.alarm.QuickTime.clock(remaining),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            color = if (urgent) Color(0xFFFF6B5E) else Color(0xFFFFB066),
            maxLines = 1,
            softWrap = false,
        )
    }
}
