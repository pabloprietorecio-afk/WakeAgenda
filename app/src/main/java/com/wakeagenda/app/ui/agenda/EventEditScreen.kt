package com.wakeagenda.app.ui.agenda

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.ClockTimePickerDialog
import com.wakeagenda.app.calendar.CalendarExport
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.calendar.DeviceCalendar
import com.wakeagenda.app.calendar.DeviceCalendarSource
import com.wakeagenda.app.calendar.DeviceCalendarWriter
import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Color
import com.wakeagenda.app.ui.components.WeatherScene
import com.wakeagenda.app.ui.components.SceneColors
import com.wakeagenda.app.ui.components.sceneColors
import com.wakeagenda.app.ui.components.skyKindFor
import com.wakeagenda.app.ui.components.weatherVisual
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.Switch
import androidx.compose.ui.focus.onFocusChanged
import com.wakeagenda.app.ui.components.appSwitchColors
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.wakeagenda.app.ads.AdsViewModel
import com.wakeagenda.app.ui.premium.findActivity
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.endTimeMillis
import com.wakeagenda.app.domain.model.EventRange
import com.wakeagenda.app.domain.model.EventRangeRules
import com.wakeagenda.app.domain.model.EventStorage
import com.wakeagenda.app.domain.model.QuickRange
import com.wakeagenda.app.domain.model.Recurrence
import com.wakeagenda.app.domain.model.ReminderOptions
import com.wakeagenda.app.domain.model.DescriptionSuggestion
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.domain.usecase.DeleteEventOccurrenceUseCase
import com.wakeagenda.app.domain.usecase.DeleteEventUseCase
import com.wakeagenda.app.domain.usecase.SaveEventUseCase
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.BigChoiceRow
import com.wakeagenda.app.ui.components.BigMultiChoiceRow
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.DictationButton
import com.wakeagenda.app.ui.components.appendDictated
import com.wakeagenda.app.ui.components.dictatedText
import com.wakeagenda.app.ui.components.rememberFieldValue
import com.wakeagenda.app.ui.components.selectAllOnDoubleTap
import com.wakeagenda.app.ui.components.allSelected
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.NavDestination
import com.wakeagenda.app.ui.components.NavigateButton
import com.wakeagenda.app.ui.components.SectionTitle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.WeatherBadge
import com.wakeagenda.app.ui.components.style
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.AmberSoft
import com.wakeagenda.app.weather.AddressSearchService
import com.wakeagenda.app.weather.AddressSuggestion
import com.wakeagenda.app.weather.Place
import com.wakeagenda.app.weather.PlaceService
import com.wakeagenda.app.weather.WeatherResult
import com.wakeagenda.app.weather.WeatherService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

/** Marca interna de la opción «Personalizado» entre los avisos (no es un aviso real). */
private const val CUSTOM_REMINDER = -1

/**
 * Valor con el que arranca el aviso «Personalizado»: el primer aviso del evento que no es una de las opciones fijas
 * (p. ej. 10 minutos → «10 Minutos», 2 horas → «2 Horas»); sin ninguno, 1 minuto.
 */
internal fun customStart(reminders: List<Int>): Pair<Int, com.wakeagenda.app.domain.model.ReminderUnit> {
    val presets = ReminderOptions.presets.map { it.first }.toSet()
    val minutes = reminders.firstOrNull { it > 0 && it !in presets }
        ?: return 1 to com.wakeagenda.app.domain.model.ReminderUnit.MINUTES
    val unit = com.wakeagenda.app.domain.model.ReminderUnit.entries.reversed().firstOrNull { minutes % it.minutes == 0 }
        ?: com.wakeagenda.app.domain.model.ReminderUnit.MINUTES
    return (minutes / unit.minutes).coerceIn(1, 99) to unit
}

data class EventEditState(
    val loaded: Boolean = false,
    val id: Long = 0,
    val title: String = "",
    /** Desde/Hasta (fecha y hora) y si es de todo el día. Nuevo: próxima hora en punto, una hora, mismo día. */
    val range: EventRange = EventRangeRules.newEvent(LocalDate.now(), LocalTime.now()),
    /** El usuario ya eligió «Hasta»: al mover el inicio, el fin solo se corrige si quedaría antes de él. */
    val endTouched: Boolean = false,
    /** Color propio del evento (ARGB); null = el de la categoría. */
    val colorArgb: Int? = null,
    /** «Más opciones» (lugar, tiempo, avisos, repetición y calendarios) desplegado. */
    val moreOpen: Boolean = false,
    val location: String = "",
    val description: String = "",
    /** La descripción es la sugerida a partir del título (se sigue actualizando con él hasta que el usuario la toque). */
    val descriptionAuto: Boolean = false,
    /** «Recordatorio con alarma»: los avisos suenan como una alarma. */
    val alarmReminder: Boolean = false,
    val category: EventCategory = EventCategory.PERSONAL,
    /** Avisos marcados (minutos antes). Se pueden marcar varios; ninguno = sin aviso. */
    val reminders: Set<Int> = setOf(15),
    val customReminderOpen: Boolean = false,
    /** «Personalizado»: cantidad (1, 2, 3…) y unidad (minutos, horas, días, meses). */
    val customReminderCount: Int = 1,
    val customReminderUnit: com.wakeagenda.app.domain.model.ReminderUnit = com.wakeagenda.app.domain.model.ReminderUnit.MINUTES,
    val weatherLoading: Boolean = false,
    val weatherSummary: String? = null,
    val weatherAdvice: String? = null,
    val weatherMessage: String? = null,
    val place: Place? = null,
    val locating: Boolean = false,
    val locationMessage: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val weatherCode: Int? = null,
    val weatherTempC: Int? = null,
    val repeat: EventRepeat = EventRepeat.NONE,
    val repeatEvery: Int = 1,
    val repeatUntil: LocalDate? = null,
    /** Evento traído del calendario del móvil: no se copia de vuelta (esa importación es de solo lectura). */
    val imported: Boolean = false,
    /** Zona del evento en su calendario original (se conserva al guardar); null = la del móvil. */
    val timeZone: String? = null,
    val endTimeZone: String? = null,
) {
    val isNew: Boolean get() = id == 0L

    /** Día de inicio (para el tiempo previsto y la repetición). */
    val date: LocalDate get() = range.startDate

    /** Hora de referencia para el tiempo previsto: la de inicio o, en los de todo el día, mediodía. */
    val time: LocalTime get() = if (range.allDay) LocalTime.NOON else range.start.toLocalTime()
}

/** Formulario de un evento nuevo relleno con lo que manda otra app («Añadir al calendario»). */
private fun com.wakeagenda.app.calendar.ExternalEventDraft.toEditState(): EventEditState {
    val base = EventEditState(loaded = true)
    val timed = if (date != null && start != null && end != null) {
        val from = date.atTime(start)
        // Sin fecha de fin, el fin es el mismo día (o el siguiente si la hora de fin es anterior: pasa de medianoche).
        val to = endDate?.atTime(end) ?: date.atTime(end).let { if (it.isAfter(from)) it else it.plusDays(1) }
        base.copy(range = EventRange(from, to, allDay = allDay), endTouched = true)
    } else base
    val guests = if (attendees.isEmpty()) "" else tr(
        "Invitados: ",
        "Guests: ",
        "Invités : ",
        "Gäste: ",
        "Invitati: ",
        "招待客：",
    ) + attendees.joinToString(", ")
    val notes = listOf(description, guests).filter { it.isNotBlank() }.joinToString("\n\n")
    return timed.copy(
        title = title,
        location = location,
        // Sin descripción de la otra app se sugiere una por el título, igual que al escribirlo a mano.
        description = notes.ifBlank { DescriptionSuggestion.suggest(title) },
        descriptionAuto = notes.isBlank(),
        category = category,
        repeat = repeat,
        repeatEvery = repeatEvery,
        repeatUntil = repeatUntil,
    )
}

/**
 * Llega una actualización de un evento compartido que ya está en la agenda: se aplican sus datos nuevos (título, fecha
 * y hora, lugar, descripción, categoría y repetición) y se conservan los propios (avisos, color, calendarios…).
 */
private fun EventEditState.withSharedUpdate(draft: com.wakeagenda.app.calendar.ExternalEventDraft): EventEditState {
    val fresh = draft.toEditState()
    val newLocation = draft.location.trim()
    val moved = newLocation != location
    return copy(
        title = draft.title.ifBlank { title },
        description = draft.description,
        descriptionAuto = false,
        location = newLocation,
        place = if (moved) null else place,
        latitude = if (moved) null else latitude,
        longitude = if (moved) null else longitude,
        range = if (draft.date != null) fresh.range else range,
        endTouched = true,
        category = draft.category,
        repeat = draft.repeat,
        repeatEvery = draft.repeatEvery,
        repeatUntil = draft.repeatUntil,
    )
}

/** Otra app pide editar un evento que ya está en WakeAgenda: solo se aplican los textos que manda. */
private fun EventEditState.withExternalText(draft: com.wakeagenda.app.calendar.ExternalEventDraft): EventEditState {
    val newLocation = draft.location.ifBlank { location }
    val moved = newLocation != location
    return copy(
        title = draft.title.ifBlank { title },
        description = draft.description.ifBlank { description },
        location = newLocation,
        place = if (moved) null else place,
        latitude = if (moved) null else latitude,
        longitude = if (moved) null else longitude,
    )
}

/** Calendarios del móvil en los que se puede copiar el evento y cuáles están marcados. */
data class CalendarPickState(
    val permission: Boolean = false,
    /** Se pudo leer la lista de calendarios; si no, no se toca ninguna copia al guardar. */
    val loaded: Boolean = false,
    val calendars: List<DeviceCalendar> = emptyList(),
    val selected: Set<Long> = emptySet(),
)

@HiltViewModel
class EventEditViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: EventRepository,
    private val saveEvent: SaveEventUseCase,
    private val deleteEvent: DeleteEventUseCase,
    private val deleteOccurrence: DeleteEventOccurrenceUseCase,
    private val weather: WeatherService,
    private val places: PlaceService,
    private val addresses: AddressSearchService,
    private val calendarSource: DeviceCalendarSource,
    private val calendarWriter: DeviceCalendarWriter,
    private val prefs: UserPrefs,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
) : ViewModel() {

    /**
     * El evento está unido a un calendario del móvil (importado o copiado): borrarlo o editarlo lo cambia también
     * allí, así que antes hay que tener permiso para modificar el calendario.
     */
    val touchesPhoneCalendar: Boolean get() = _state.value.imported || linkedCalendarIds.isNotEmpty()

    private val _calendarPick = MutableStateFlow(CalendarPickState())
    val calendarPick: StateFlow<CalendarPickState> = _calendarPick.asStateFlow()
    private var calendarsInitialised = false
    private var linkedCalendarIds: Set<Long> = emptySet()

    /**
     * Lee los calendarios del móvil donde se puede escribir. La primera vez marca todos si el evento es nuevo, o solo
     * aquellos donde ya tiene copia si es uno existente. Se llama al abrir y al volver de pedir el permiso.
     */
    fun refreshCalendars() {
        viewModelScope.launch {
            if (!calendarWriter.hasWritePermission()) {
                _calendarPick.value = CalendarPickState(permission = false)
                return@launch
            }
            val list = try {
                calendarSource.calendars().filter { it.writable }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _calendarPick.value = CalendarPickState(permission = true, loaded = false)
                return@launch
            }
            val ids = list.map { it.id }.toSet()
            val current = _calendarPick.value
            val selected = when {
                calendarsInitialised -> current.selected.intersect(ids)
                _state.value.isNew -> {
                    // Los calendarios que se usaron la última vez; la primera vez (o si ya no existe ninguno), todos.
                    val last = prefs.lastEventCalendarIds
                    val remembered = last?.intersect(ids).orEmpty()
                    if (last == null || (remembered.isEmpty() && last.isNotEmpty())) ids else remembered
                }
                else -> linkedCalendarIds.intersect(ids)
            }
            calendarsInitialised = true
            _calendarPick.value = CalendarPickState(permission = true, loaded = true, calendars = list, selected = selected)
        }
    }

    fun toggleCalendar(id: Long) = _calendarPick.update {
        it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id)
    }

    private val _addressSearch = MutableStateFlow(AddressSearchUi())
    /** Ventana de búsqueda de direcciones (abierta, texto, sugerencias). */
    val addressSearch: StateFlow<AddressSearchUi> = _addressSearch.asStateFlow()
    private var searchJob: Job? = null

    /** Se toca el campo de ubicación: se abre la ventana con lo que ya hay escrito. */
    fun openAddressSearch() {
        val current = _state.value.location
        searchJob?.cancel()
        _addressSearch.value = AddressSearchUi(open = true, query = current)
        runAddressSearch(current, immediate = true)
    }

    /** El usuario escribe en la ventana: se buscan direcciones tras una breve pausa. */
    fun onAddressQuery(text: String) {
        _addressSearch.update { it.copy(query = text) }
        if (text.trim().length < MIN_ADDRESS_CHARS) {
            searchJob?.cancel()
            _addressSearch.update { it.copy(results = emptyList(), loading = false, searched = false, offline = false) }
            return
        }
        runAddressSearch(text, immediate = false)
    }

    private fun runAddressSearch(text: String, immediate: Boolean) {
        val q = text.trim()
        searchJob?.cancel()
        if (q.length < MIN_ADDRESS_CHARS) return
        searchJob = viewModelScope.launch {
            if (!immediate) delay(ADDRESS_DEBOUNCE_MS)
            _addressSearch.update { it.copy(loading = true) }
            val result = addresses.suggest(q)
            _addressSearch.update {
                // Solo si sigue siendo lo escrito (una respuesta lenta no pisa una búsqueda más reciente).
                if (it.open && it.query.trim() == q) {
                    it.copy(results = result.items, resultsFor = q, loading = false, searched = true, offline = result.offline)
                } else it
            }
        }
    }

    /** Se elige una sugerencia: dirección completa y coordenadas exactas (para el tiempo y para «Ir»). */
    fun pickAddress(suggestion: AddressSuggestion) {
        searchJob?.cancel()
        _addressSearch.value = AddressSearchUi()
        _state.update {
            it.copy(
                location = suggestion.fullAddress, place = suggestion.toPlace(), locationMessage = null,
                latitude = suggestion.latitude, longitude = suggestion.longitude,
            )
        }
        refreshWeather()
    }

    /**
     * Se cierra la ventana (atrás, «Usar tal cual» o tocando fuera): lo escrito se queda como ubicación aunque no se
     * haya elegido sugerencia; sus coordenadas se buscan al consultar el tiempo.
     */
    fun closeAddressSearch() {
        val typed = _addressSearch.value.query.trim()
        searchJob?.cancel()
        _addressSearch.value = AddressSearchUi()
        if (typed == _state.value.location.trim()) return
        _state.update {
            it.copy(
                location = typed, place = null, locationMessage = null,
                latitude = null, longitude = null, weatherCode = null, weatherTempC = null,
            )
        }
        refreshWeather()
    }

    /**
     * Tecla «buscar» del teclado: la sugerencia más probable (la primera) o, si no hay, el texto tal cual.
     * Si se pulsa antes de que lleguen las sugerencias de lo último escrito, se buscan en ese momento.
     */
    fun acceptTopAddress() {
        val ui = _addressSearch.value
        val q = ui.query.trim()
        if (ui.resultsFor == q || q.length < MIN_ADDRESS_CHARS) {
            val top = ui.results.firstOrNull()
            if (top != null && ui.resultsFor == q) pickAddress(top) else closeAddressSearch()
            return
        }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _addressSearch.update { it.copy(loading = true) }
            val top = addresses.suggest(q).items.firstOrNull()
            if (!_addressSearch.value.open || _addressSearch.value.query.trim() != q) return@launch
            if (top != null) pickAddress(top) else closeAddressSearch()
        }
    }

    fun locationPermissionDenied() {
        _state.update { it.copy(locationMessage = tr(
            "Sin permiso de ubicación. Puedes escribir el lugar a mano.",
            "No location permission. You can type the place by hand.",
            "Pas d’autorisation de localisation. Tu peux saisir le lieu à la main.",
            "Keine Standortberechtigung. Du kannst den Ort manuell eingeben.",
            "Nessun permesso di posizione. Puoi scrivere il luogo a mano.",
            "位置情報の許可がありません。場所を手入力できます。",
        )) }
    }

    fun useCurrentLocation() {
        searchJob?.cancel()
        _addressSearch.value = AddressSearchUi()
        viewModelScope.launch {
            _state.update { it.copy(locating = true, locationMessage = null) }
            val fix = places.currentLocation()
            if (fix == null) {
                _state.update { it.copy(locating = false, locationMessage = tr(
                    "No se pudo obtener tu ubicación. Activa la ubicación del móvil e inténtalo de nuevo.",
                    "Could not get your location. Turn on your phone's location and try again.",
                    "Impossible d’obtenir ta position. Active la localisation du téléphone et réessaie.",
                    "Dein Standort konnte nicht ermittelt werden. Schalte die Standortfreigabe deines Handys ein und versuche es erneut.",
                    "Impossibile ottenere la tua posizione. Attiva la posizione del telefono e riprova.",
                    "現在地を取得できませんでした。スマホの位置情報をオンにしてもう一度お試しください。",
                )) }
                return@launch
            }
            // Primero la dirección completa (calle y número); si no se puede, al menos la población.
            val address = addresses.reverse(fix.latitude, fix.longitude)
            if (address != null) {
                _state.update {
                    it.copy(
                        locating = false, location = address.fullAddress, place = address.toPlace(),
                        latitude = fix.latitude, longitude = fix.longitude,
                    )
                }
                refreshWeather()
                return@launch
            }
            val place = places.reverse(fix.latitude, fix.longitude)
            if (place == null) {
                _state.update { it.copy(locating = false, locationMessage = tr(
                    "Ubicación obtenida, pero no se pudo averiguar el nombre del lugar. Escríbelo a mano.",
                    "Location found, but the place name could not be determined. Type it by hand.",
                    "Position trouvée, mais le nom du lieu n’a pas pu être déterminé. Saisis-le à la main.",
                    "Standort gefunden, aber der Ortsname konnte nicht ermittelt werden. Gib ihn manuell ein.",
                    "Posizione trovata, ma non è stato possibile determinare il nome del luogo. Scrivilo a mano.",
                    "現在地は見つかりましたが、地名がわかりませんでした。手入力してください。",
                )) }
                return@launch
            }
            _state.update {
                it.copy(
                    locating = false, location = place.label, place = place,
                    latitude = place.latitude, longitude = place.longitude,
                )
            }
            refreshWeather()
        }
    }

    private val _state = MutableStateFlow(EventEditState())
    val state: StateFlow<EventEditState> = _state.asStateFlow()
    private var weatherJob: Job? = null

    init {
        val id = savedStateHandle.get<Long>("id") ?: -1L
        // Lo que otra app pidió añadir al calendario (ver ExternalEventActivity); null si se abre desde WakeAgenda.
        val external = com.wakeagenda.app.agenda.ExternalEventArgs.read(savedStateHandle)
        // Actualización de un evento compartido por enlace que ya está en la agenda (ver SharedEventIds).
        val sharedUpdate = savedStateHandle.get<Boolean>(com.wakeagenda.app.agenda.SHARED_UPDATE) == true
        viewModelScope.launch {
            val event = if (id > 0) repository.getEvent(id) else null
            _state.value = if (event != null) {
                EventEditState(
                    loaded = true, id = event.id, title = event.title,
                    range = EventStorage.rangeOf(event, ZoneId.systemDefault()),
                    endTouched = true,
                    colorArgb = event.colorArgb,
                    // Al editar se ve todo: lugar, avisos, repetición…
                    moreOpen = true,
                    location = event.location, description = event.description, category = event.category,
                    reminders = event.reminders.toSet(),
                    alarmReminder = event.alarmReminder,
                    customReminderCount = customStart(event.reminders).first,
                    customReminderUnit = customStart(event.reminders).second,
                    weatherAdvice = event.weatherAdvice,
                    latitude = event.latitude, longitude = event.longitude,
                    weatherCode = event.weatherCode, weatherTempC = event.weatherTempC,
                    repeat = event.repeat, repeatEvery = event.repeatEvery,
                    repeatUntil = event.repeatUntilEpochDay?.let(LocalDate::ofEpochDay),
                    imported = event.externalId != null,
                    timeZone = event.timeZone,
                    endTimeZone = event.endTimeZone,
                    place = if (event.latitude != null && event.longitude != null) {
                        Place(event.location, "", "", event.latitude, event.longitude)
                    } else null,
                ).let {
                    when {
                        external == null -> it
                        sharedUpdate -> it.withSharedUpdate(external)
                        else -> it.withExternalText(external)
                    }
                }
            } else if (external != null) {
                external.toEditState()
            } else {
                // Un evento nuevo arranca en el día elegido en la agenda (si no se indica, hoy).
                val picked = savedStateHandle.get<Long>("date")?.takeIf { it >= 0 }?.let(LocalDate::ofEpochDay)
                // Fecha fin = fecha inicio y hora fin = inicio + 1 hora.
                if (picked != null) EventEditState(loaded = true, range = EventRangeRules.newEvent(picked, LocalTime.now()), descriptionAuto = true)
                else EventEditState(loaded = true, descriptionAuto = true)
            }
            linkedCalendarIds = event?.let { CalendarExport.parseLinks(it.calendarLinks).map { l -> l.calendarId }.toSet() }.orEmpty()
            if (!_state.value.imported) refreshCalendars()
            // Al abrir un evento con ubicación (o uno que trae otra app) se consulta el tiempo de su día y hora exactos.
            if ((event != null || external != null) && _state.value.location.isNotBlank()) refreshWeather()
        }
    }

    fun update(transform: (EventEditState) -> EventEditState) = _state.update(transform)

    /** Nuevo rango desde la ventana de fecha y hora (o un atajo). Si cambió el día o la hora, se renueva el tiempo. */
    fun setRange(range: EventRange, endTouched: Boolean = false) {
        val before = _state.value
        _state.update { it.copy(range = range, endTouched = it.endTouched || endTouched) }
        if (before.location.isNotBlank() && (before.date != range.startDate || before.time != _state.value.time)) refreshWeather()
    }

    fun setAllDay(allDay: Boolean) = setRange(EventRangeRules.withAllDay(_state.value.range, allDay))

    fun applyQuick(kind: QuickRange) = setRange(EventRangeRules.quick(kind, LocalDate.now(), _state.value.range), endTouched = true)

    /** Consulta la previsión de la fecha y ubicación actuales. */
    fun refreshWeather() {
        val s = _state.value
        weatherJob?.cancel()
        if (s.location.isBlank()) {
            _state.update {
                it.copy(
                    weatherMessage = tr(
                        "Añade una ubicación para consultar el tiempo.",
                        "Add a location to check the weather.",
                        "Ajoute un lieu pour consulter la météo.",
                        "Füge einen Ort hinzu, um das Wetter zu sehen.",
                        "Aggiungi un luogo per vedere il meteo.",
                        "場所を追加すると天気を確認できます。",
                    ),
                    weatherSummary = null, weatherAdvice = null, weatherCode = null, weatherTempC = null,
                )
            }
            return
        }
        weatherJob = viewModelScope.launch {
            _state.update { it.copy(weatherLoading = true, weatherMessage = null) }
            val result = weather.forecastFor(s.location.trim(), s.date, s.place, s.time)
            _state.update { st ->
                when (result) {
                    is WeatherResult.Success -> st.copy(
                        weatherLoading = false,
                        weatherSummary = result.forecast.summary,
                        weatherAdvice = result.forecast.advice,
                        weatherMessage = null,
                        weatherCode = result.forecast.code,
                        weatherTempC = result.forecast.tempC,
                    )
                    is WeatherResult.LocationNotFound -> st.copy(
                        weatherLoading = false, weatherSummary = null, weatherAdvice = null,
                        weatherCode = null, weatherTempC = null,
                        weatherMessage = tr(
                            "No encuentro «${result.query}». Escribe calle y población o elige una sugerencia.",
                            "I can't find “${result.query}”. Type the street and town or pick a suggestion.",
                            "Je ne trouve pas «\u00A0${result.query}\u00A0». Saisis la rue et la ville ou choisis une suggestion.",
                            "Ich finde „${result.query}“ nicht. Gib Straße und Ort ein oder wähle einen Vorschlag.",
                            "Non trovo «${result.query}». Scrivi via e città o scegli un suggerimento.",
                            "「${result.query}」が見つかりません。通りと市区町村を入力するか、候補を選んでください。",
                        ),
                    )
                    WeatherResult.OutOfRange -> st.copy(
                        weatherLoading = false, weatherSummary = null, weatherAdvice = null,
                        weatherMessage = tr(
                            "La previsión solo está disponible para los próximos 9 días.",
                            "The forecast is only available for the next 9 days.",
                            "Les prévisions ne sont disponibles que pour les 9 prochains jours.",
                            "Die Vorhersage ist nur für die nächsten 9 Tage verfügbar.",
                            "Le previsioni sono disponibili solo per i prossimi 9 giorni.",
                            "天気予報は今後 9 日間のみ利用できます。",
                        ),
                    )
                    WeatherResult.NetworkError -> st.copy(
                        weatherLoading = false,
                        weatherMessage = tr(
                            "No se pudo consultar el tiempo. Inténtalo de nuevo.",
                            "Could not check the weather. Try again.",
                            "Impossible de consulter la météo. Réessaie.",
                            "Das Wetter konnte nicht abgerufen werden. Versuche es erneut.",
                            "Impossibile controllare il meteo. Riprova.",
                            "天気を確認できませんでした。もう一度お試しください。",
                        ),
                    )
                }
            }
        }
    }

    fun save(onSaved: () -> Unit) {
        val s = _state.value
        val pick = _calendarPick.value
        // null = no tocar los calendarios (sin permiso, lista no leída o evento importado). Las copias en calendarios
        // que no se muestran (p. ej. ya no editables) se conservan en vez de borrarse.
        val calendarIds: Set<Long>? = if (pick.loaded && !s.imported) {
            pick.selected + (linkedCalendarIds - pick.calendars.map { it.id }.toSet())
        } else null
        // Se recuerda la elección para los próximos eventos nuevos.
        if (pick.loaded && !s.imported) prefs.setLastEventCalendarIds(pick.selected)
        viewModelScope.launch {
            val zone = ZoneId.systemDefault()
            val start = EventStorage.startMillis(s.range, zone)
            val end = EventStorage.endMillis(s.range, zone)
            val savedId = saveEvent(
                Event(
                    id = s.id,
                    title = s.title.trim().ifBlank { tr("Evento", "Event", "Événement", "Termin", "Evento", "予定") },
                    startMillis = start,
                    location = s.location.trim(),
                    description = s.description.trim(),
                    category = s.category,
                    reminders = s.reminders.sorted(),
                    alarmReminder = s.alarmReminder,
                    endMillis = end,
                    allDay = s.range.allDay,
                    colorArgb = s.colorArgb,
                    weatherAdvice = s.weatherAdvice,
                    latitude = s.place?.latitude ?: s.latitude,
                    longitude = s.place?.longitude ?: s.longitude,
                    weatherCode = s.weatherCode,
                    weatherTempC = s.weatherTempC,
                    weatherUpdatedAt = if (s.weatherCode != null) System.currentTimeMillis() else 0L,
                    repeat = s.repeat,
                    repeatEvery = s.repeatEvery.coerceIn(1, Recurrence.MAX_EVERY),
                    repeatUntilEpochDay = if (s.repeat == EventRepeat.NONE) null else s.repeatUntil?.toEpochDay(),
                    timeZone = s.timeZone,
                    endTimeZone = s.endTimeZone,
                ),
                calendarIds,
                onCalendarResult = { showCalendarWriteNotice(appContext, it, CalendarChange.EDIT) },
            )
            // Evento recibido por enlace: se recuerda cuál es aquí, para que sus actualizaciones lo cambien en vez de duplicarlo.
            savedStateHandle.get<String>(com.wakeagenda.app.agenda.SHARED_UID)?.let {
                com.wakeagenda.app.agenda.SharedEventIds.remember(appContext, it, savedId)
            }
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val id = _state.value.id
        viewModelScope.launch {
            if (id > 0) showCalendarWriteNotice(appContext, deleteEvent(id), CalendarChange.DELETE)
            onDeleted()
        }
    }

    /** Fecha de la ocurrencia desde la que se abrió el evento (si no se sabe, la primera de la serie). */
    val occurrenceDate: LocalDate
        get() = savedStateHandle.get<Long>("occ")?.takeIf { it >= 0 }?.let(LocalDate::ofEpochDay) ?: _state.value.date

    /** Borra solo la ocurrencia de [occurrenceDate]; el resto de la serie se queda. */
    fun deleteThisOccurrence(onDeleted: () -> Unit) {
        val id = _state.value.id
        val day = occurrenceDate.toEpochDay()
        viewModelScope.launch {
            if (id > 0) showCalendarWriteNotice(appContext, deleteOccurrence(id, day), CalendarChange.DELETE)
            onDeleted()
        }
    }
}

private fun dateFormatter(): DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy", com.wakeagenda.app.i18n.appLocale())
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditScreen(
    onClose: () -> Unit,
    /** Tras guardar (por defecto, lo mismo que cerrar). */
    onSaved: () -> Unit = onClose,
    /** Anuncio tras guardar: no cuando el formulario lo abre otra app, que espera volver a su pantalla enseguida. */
    showAdOnSave: Boolean = true,
    /** Tarjeta opcional bajo el título (p. ej. de qué app viene el evento). */
    header: (@Composable () -> Unit)? = null,
    viewModel: EventEditViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    /** Extremo que se está eligiendo en la ventana de fecha y hora (null = cerrada). */
    var pickerSide by remember { mutableStateOf<com.wakeagenda.app.ui.components.RangeSide?>(null) }
    var showUntil by remember { mutableStateOf(false) }
    var showRepeatMenu by remember { mutableStateOf(false) }
    var showDeleteChoice by remember { mutableStateOf(false) }
    val addressSearch by viewModel.addressSearch.collectAsStateWithLifecycle()
    val calendarPick by viewModel.calendarPick.collectAsStateWithLifecycle()
    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { viewModel.refreshCalendars() }
    // Borrar o editar un evento unido a Google Calendar necesita permiso para modificarlo: si falta, se pide antes.
    val calendarGate = rememberCalendarWriteGate()
    val context = LocalContext.current
    val adsViewModel: AdsViewModel = hiltViewModel()
    val activity = context.findActivity()
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        // Si se mantiene la ubicación aproximada tras pedir más precisión, sigue siendo válida.
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (result.values.any { it } || coarse) viewModel.useCurrentLocation() else viewModel.locationPermissionDenied()
    }
    val adsEnabled by adsViewModel.adsEnabled.collectAsStateWithLifecycle()
    fun requestCurrentLocation() {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        // Solo una acción explícita que necesita localizar el evento puede solicitar más precisión.
        if (fine) viewModel.useCurrentLocation()
        else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }

    if (!state.loaded) return

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .scrollWithBar()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = tr(
                        "Volver",
                        "Back",
                        "Retour",
                        "Zurück",
                        "Indietro",
                        "戻る",
                    ), modifier = Modifier.size(30.dp))
                }
                Text(
                    if (state.isNew) tr(
                        "Crear evento",
                        "Create event",
                        "Créer un événement",
                        "Termin erstellen",
                        "Crea evento",
                        "予定を作成",
                    ) else tr(
                        "Editar evento",
                        "Edit event",
                        "Modifier l’événement",
                        "Termin bearbeiten",
                        "Modifica evento",
                        "予定を編集",
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            header?.invoke()

            SoftCard {
                // Mientras la descripción sea la sugerida, acompaña al título.
                fun setTitle(v: String) = viewModel.update {
                    if (it.descriptionAuto) it.copy(title = v, description = DescriptionSuggestion.suggest(v)) else it.copy(title = v)
                }
                val titleField = rememberFieldValue(state.title)
                // Lo que había antes de pulsar el micro, para devolverlo si el dictado se cancela.
                var titleBeforeDictation by remember { mutableStateOf<String?>(null) }
                OutlinedTextField(
                    value = titleField.value,
                    onValueChange = { v ->
                        titleField.value = v
                        if (v.text != state.title) setTitle(v.text)
                    },
                    label = { Text(tr("Título del evento", "Event title", "Titre de l’événement", "Titel des Termins", "Titolo dell’evento", "予定のタイトル")) },
                    trailingIcon = {
                        // Al pulsar el micro se borra lo escrito: lo dictado lo sustituye.
                        // Desde el micrófono del widget «Mi día» el dictado del título se abre solo (una vez).
                        val dictateNow = remember { com.wakeagenda.app.widget.PendingDictation.consume() }
                        DictationButton(
                            onStart = { titleBeforeDictation = state.title; setTitle("") },
                            onResult = { spoken -> titleBeforeDictation = null; setTitle(dictatedText(spoken)) },
                            onCancel = { titleBeforeDictation?.let(::setTitle); titleBeforeDictation = null },
                            autoStart = dictateNow,
                        )
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    textStyle = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().selectAllOnDoubleTap(titleField),
                )
            }

            CategoryPicker(
                selected = state.category,
                onSelect = { c -> viewModel.update { it.copy(category = c) } },
            )

            WhenCard(
                range = state.range,
                accent = state.colorArgb?.let { Color(it) } ?: state.category.style().accent,
                onQuick = viewModel::applyQuick,
                onAllDay = viewModel::setAllDay,
                onOpen = { side -> pickerSide = side },
            )
            ForeignZoneNote(state)

            ColorPicker(
                categoryColor = state.category.style().accent,
                selected = state.colorArgb,
                onSelect = { argb -> viewModel.update { it.copy(colorArgb = argb) } },
            )

            SoftCard {
                DescriptionField(
                    text = state.description,
                    auto = state.descriptionAuto,
                    onChange = { v -> viewModel.update { it.copy(description = v, descriptionAuto = false) } },
                )
            }

            MoreOptionsHeader(
                open = state.moreOpen,
                summary = moreSummary(state, calendarPick),
                onToggle = { viewModel.update { it.copy(moreOpen = !it.moreOpen) } },
            )
            AnimatedVisibility(visible = state.moreOpen) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SoftCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBadge(Icons.Rounded.LocationOn, tint = Blue, background = BlueSoft, size = 40.dp)
                                Spacer(Modifier.width(10.dp))
                                SectionTitle(tr("Dónde", "Where", "Où", "Wo", "Dove", "場所"))
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Al tocarlo se abre la ventana de búsqueda arriba (las sugerencias no quedan bajo el teclado).
                                AddressFieldButton(
                                    value = state.location,
                                    onClick = viewModel::openAddressSearch,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(10.dp))
                                NavigateButton(
                                    destination = NavDestination(
                                        label = state.location.trim(),
                                        latitude = state.place?.latitude ?: state.latitude,
                                        longitude = state.place?.longitude ?: state.longitude,
                                    ),
                                )
                            }
                            BigButton(
                                text = if (state.locating) tr(
                                    "Buscando tu ubicación…",
                                    "Finding your location…",
                                    "Recherche de ta position…",
                                    "Standort wird ermittelt …",
                                    "Ricerca della tua posizione…",
                                    "現在地を探しています…",
                                ) else tr(
                                    "Usar mi ubicación (GPS)",
                                    "Use my location (GPS)",
                                    "Utiliser ma position (GPS)",
                                    "Meinen Standort verwenden (GPS)",
                                    "Usa la mia posizione (GPS)",
                                    "現在地を使う（GPS）",
                                ),
                                onClick = { requestCurrentLocation() },
                                icon = Icons.Rounded.MyLocation,
                                style = ButtonStyle.Soft,
                                enabled = !state.locating,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            state.locationMessage?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    WeatherCard(state)

                    SoftCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBadge(Icons.Rounded.Notifications, tint = Amber, background = AmberSoft, size = 40.dp)
                                Spacer(Modifier.width(10.dp))
                                SectionTitle(tr("Recordatorio", "Reminder", "Rappel", "Erinnerung", "Promemoria", "リマインダー"))
                            }
                            // Se pueden marcar varios avisos a la vez (p. ej. 5 minutos antes y 1 día antes).
                            val customValues = state.reminders.filter { m -> ReminderOptions.presets.none { it.first == m } }.sorted()
                            BigMultiChoiceRow(
                                options = ReminderOptions.presets + customValues.map { it to ReminderOptions.label(it) } +
                                    (CUSTOM_REMINDER to tr("Personalizado", "Custom", "Personnalisé", "Benutzerdefiniert", "Personalizzato", "カスタム")),
                                selected = state.reminders + (if (state.customReminderOpen) setOf(CUSTOM_REMINDER) else emptySet()),
                                onToggle = { m ->
                                    viewModel.update {
                                        when {
                                            m == CUSTOM_REMINDER -> it.copy(customReminderOpen = !it.customReminderOpen)
                                            m in it.reminders -> it.copy(reminders = it.reminders - m)
                                            else -> it.copy(reminders = it.reminders + m)
                                        }
                                    }
                                },
                                accent = Blue,
                            )
                            if (state.customReminderOpen) {
                                var unitMenu by remember { mutableStateOf(false) }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    // Menos · cantidad · Más
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(28.dp))
                                            .background(BlueSoft)
                                            .padding(horizontal = 4.dp, vertical = 4.dp),
                                    ) {
                                        IconButton(
                                            onClick = { viewModel.update { it.copy(customReminderCount = (it.customReminderCount - 1).coerceAtLeast(1)) } },
                                            enabled = state.customReminderCount > 1,
                                        ) { Icon(Icons.Rounded.Remove, contentDescription = tr("Menos", "Less", "Moins", "Weniger", "Meno", "減らす"), tint = Blue) }
                                        Text(
                                            state.customReminderCount.toString(),
                                            style = MaterialTheme.typography.headlineSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        IconButton(
                                            onClick = { viewModel.update { it.copy(customReminderCount = (it.customReminderCount + 1).coerceAtMost(99)) } },
                                            enabled = state.customReminderCount < 99,
                                        ) { Icon(Icons.Rounded.Add, contentDescription = tr("Más", "More", "Plus", "Mehr", "Più", "増やす"), tint = Blue) }
                                    }
                                    Box(Modifier.weight(1f)) {
                                        BigButton(
                                            text = state.customReminderUnit.label,
                                            onClick = { unitMenu = true },
                                            style = ButtonStyle.Soft,
                                            compact = true,
                                            dropdown = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        DropdownMenu(expanded = unitMenu, onDismissRequest = { unitMenu = false }) {
                                            com.wakeagenda.app.domain.model.ReminderUnit.entries.forEach { unit ->
                                                DropdownMenuItem(
                                                    text = { Text(unit.label) },
                                                    onClick = { viewModel.update { it.copy(customReminderUnit = unit) }; unitMenu = false },
                                                )
                                            }
                                        }
                                    }
                                }
                                val customMinutes = ReminderOptions.minutesOf(state.customReminderCount, state.customReminderUnit)
                                BigButton(
                                    text = tr("Añadir aviso", "Add reminder", "Ajouter le rappel", "Erinnerung hinzufügen", "Aggiungi promemoria", "リマインダーを追加") +
                                        " · " + ReminderOptions.label(customMinutes),
                                    onClick = {
                                        viewModel.update { it.copy(reminders = it.reminders + customMinutes, customReminderCount = 1) }
                                    },
                                    icon = Icons.Rounded.Add,
                                    style = ButtonStyle.Soft,
                                    enabled = customMinutes > 0 && customMinutes !in state.reminders,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Text(
                                ReminderOptions.summary(state.reminders.toList()),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            AlarmReminderRow(
                                checked = state.alarmReminder,
                                onChange = { v -> viewModel.update { it.copy(alarmReminder = v) } },
                            )
                        }
                    }

                    SoftCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconBadge(Icons.Rounded.Repeat, tint = Blue, background = BlueSoft, size = 40.dp)
                                Spacer(Modifier.width(10.dp))
                                SectionTitle(tr("Repetir", "Repeat", "Répéter", "Wiederholen", "Ripeti", "繰り返し"))
                            }
                            Box(Modifier.fillMaxWidth()) {
                                BigButton(
                                    text = if (state.repeat == EventRepeat.NONE) EventRepeat.NONE.label else Recurrence.everyLabel(state.repeat, state.repeatEvery),
                                    onClick = { showRepeatMenu = true },
                                    icon = Icons.Rounded.Repeat,
                                    style = ButtonStyle.Soft,
                                    modifier = Modifier.fillMaxWidth(),
                                    dropdown = true,
                                )
                                DropdownMenu(expanded = showRepeatMenu, onDismissRequest = { showRepeatMenu = false }) {
                                    EventRepeat.entries.forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(option.label, style = MaterialTheme.typography.titleMedium) },
                                            onClick = {
                                                showRepeatMenu = false
                                                viewModel.update { it.copy(repeat = option) }
                                            },
                                            modifier = Modifier.heightIn(min = 52.dp),
                                        )
                                    }
                                }
                            }
                            if (state.repeat != EventRepeat.NONE) {
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    BigButton(
                                        text = "−",
                                        onClick = { viewModel.update { it.copy(repeatEvery = (it.repeatEvery - 1).coerceAtLeast(1)) } },
                                        style = ButtonStyle.Soft,
                                        enabled = state.repeatEvery > 1,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        state.repeatEvery.toString(),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    )
                                    BigButton(
                                        text = "+",
                                        onClick = { viewModel.update { it.copy(repeatEvery = (it.repeatEvery + 1).coerceAtMost(Recurrence.MAX_EVERY)) } },
                                        style = ButtonStyle.Soft,
                                        enabled = state.repeatEvery < Recurrence.MAX_EVERY,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Recurrence.describe(state.repeat, state.repeatEvery, state.date, state.repeatUntil?.toEpochDay())?.let {
                                    Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                BigButton(
                                    text = state.repeatUntil?.let { tr("Hasta el ", "Until ", "Jusqu’au ", "Bis ", "Fino al ", "終了日：") + it.format(dateFormatter()) }
                                        ?: tr("Sin fecha de fin", "No end date", "Sans date de fin", "Kein Enddatum", "Senza data di fine", "終了日なし"),
                                    onClick = { showUntil = true },
                                    icon = Icons.Rounded.Event,
                                    style = ButtonStyle.Soft,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (state.repeatUntil != null) {
                                    TextButton(onClick = { viewModel.update { it.copy(repeatUntil = null) } }) {
                                        Text(tr(
                                            "Quitar fecha de fin",
                                            "Remove end date",
                                            "Supprimer la date de fin",
                                            "Enddatum entfernen",
                                            "Rimuovi la data di fine",
                                            "終了日を削除",
                                        ))
                                    }
                                }
                                if (!state.isNew) {
                                    Text(
                                        tr(
                                            "Los cambios y el borrado afectan a toda la serie.",
                                            "Changes and deletion apply to the whole series.",
                                            "Les modifications et la suppression s’appliquent à toute la série.",
                                            "Änderungen und Löschen gelten für die gesamte Serie.",
                                            "Le modifiche e l’eliminazione si applicano a tutta la serie.",
                                            "変更と削除はシリーズ全体に適用されます。",
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    if (!state.imported) {
                        CalendarPickCard(
                            pick = calendarPick,
                            onToggle = viewModel::toggleCalendar,
                            onRequestPermission = { calendarPermission.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) },
                        )
                    }

                }
            }

            if (!state.isNew) {
                BigButton(
                    text = tr("Eliminar evento", "Delete event", "Supprimer l’événement", "Termin löschen", "Elimina evento", "予定を削除"),
                    onClick = {
                        if (state.repeat != EventRepeat.NONE) showDeleteChoice = true
                        else calendarGate(viewModel.touchesPhoneCalendar) { viewModel.delete(onClose) }
                    },
                    icon = Icons.Rounded.Delete,
                    style = ButtonStyle.Danger,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // Hueco para que el botón fijo de «Guardar» no tape lo último.
            Spacer(Modifier.height(96.dp))
        }
        // «Guardar» siempre a la vista, abajo (encima del teclado si está abierto).
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(Color.Transparent, MaterialTheme.colorScheme.background.copy(alpha = 0.92f), MaterialTheme.colorScheme.background),
                    ),
                )
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp),
        ) {
            BigButton(
                text = tr("Guardar", "Save", "Enregistrer", "Speichern", "Salva", "保存"),
                onClick = {
                    val noReminders = state.reminders.isEmpty()
                    calendarGate(state.imported) { viewModel.save {
                        if (noReminders) {
                            android.widget.Toast.makeText(
                                context,
                                tr(
                                    "Atención, este evento no se notificará al carecer de recordatorio. Podrás verlo en tu agenda.",
                                    "Heads up: this event won’t send a notification because it has no reminder. You’ll see it in your agenda.",
                                    "Attention : cet événement ne sera pas notifié, faute de rappel. Tu le retrouveras dans ton agenda.",
                                    "Achtung: Für diesen Termin gibt es keine Benachrichtigung, da keine Erinnerung gesetzt ist. Du findest ihn in deiner Agenda.",
                                    "Attenzione: questo evento non verrà notificato perché senza promemoria. Lo vedrai nella tua agenda.",
                                    "ご注意：リマインダーがないため、この予定は通知されません。アジェンダで確認できます。",
                                ),
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                        }
                        onSaved(); if (showAdOnSave) activity?.let(adsViewModel::onItemSaved)
                    } }
                },
                icon = Icons.Rounded.Done,
                style = ButtonStyle.Blue,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // Fecha y hora a pantalla completa, sobre el formulario (respeta la barra de navegación del móvil).
        pickerSide?.let { side ->
            com.wakeagenda.app.ui.components.DateTimeRangePicker(
                initial = state.range,
                endLinked = !state.endTouched,
                side = side,
                accent = state.colorArgb?.let { Color(it) } ?: state.category.style().accent,
                onDismiss = { pickerSide = null },
                onConfirm = { range, endTouched ->
                    viewModel.setRange(range, endTouched)
                    pickerSide = null
                },
            )
        }
        // Ventana de búsqueda de direcciones: arriba, sobre el formulario, con el teclado debajo.
        AddressSearchOverlay(
            ui = addressSearch,
            showAds = adsEnabled,
            onQueryChange = viewModel::onAddressQuery,
            onPick = viewModel::pickAddress,
            onAcceptTop = viewModel::acceptTopAddress,
            onClose = viewModel::closeAddressSearch,
            onUseGps = {
                viewModel.closeAddressSearch()
                requestCurrentLocation()
            },
            onRemoveAds = {},
        )
    }

    if (showUntil) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (state.repeatUntil ?: state.date.plusMonths(1)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showUntil = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        viewModel.update { it.copy(repeatUntil = if (picked.isBefore(it.date)) it.date else picked) }
                    }
                    showUntil = false
                }) { Text(tr("Aceptar", "OK", "OK", "OK", "OK", "OK")) }
            },
            dismissButton = { TextButton(onClick = { showUntil = false }) { Text(tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル")) } },
        ) { DatePicker(state = pickerState) }
    }

    if (showDeleteChoice) {
        DeleteSeriesDialog(
            date = viewModel.occurrenceDate,
            onThisOne = { showDeleteChoice = false; calendarGate(state.imported) { viewModel.deleteThisOccurrence(onClose) } },
            onWholeSeries = { showDeleteChoice = false; calendarGate(viewModel.touchesPhoneCalendar) { viewModel.delete(onClose) } },
            onDismiss = { showDeleteChoice = false },
        )
    }
}

@Composable
private fun WeatherCard(state: EventEditState) {
    val code = state.weatherCode
    if (code == null) {
        // Sin previsión todavía: tarjeta sencilla como antes.
        SoftCard(container = AmberSoft) { WeatherCardContent(state, null) }
        return
    }
    val kind = skyKindFor(code)
    val night = state.time.hour !in 7..20
    val autumn = state.date.monthValue in 9..11
    val shape = RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxWidth().shadow(6.dp, shape).clip(shape)) {
        Crossfade(targetState = Triple(kind, night, autumn), label = "weatherScene", modifier = Modifier.matchParentSize()) { (k, n, a) ->
            WeatherScene(k, n, a, Modifier.fillMaxSize())
        }
        Box(Modifier.padding(18.dp)) { WeatherCardContent(state, sceneColors(kind, night)) }
    }
}

private val summaryRegex = Regex("""(.+?) · (?:máx|max) (-?\d+)° / (?:mín|min) (-?\d+)° · (?:lluvia|rain) (\d+)%""")

@Composable
private fun WeatherCardContent(state: EventEditState, scene: SceneColors?) {
    val ink = when {
        scene == null -> MaterialTheme.colorScheme.onSurface
        scene.dark -> Color.White
        else -> Color(0xFF1B2440)
    }
    val soft = ink.copy(alpha = 0.75f)
    val parsed = state.weatherSummary?.let { summaryRegex.matchEntire(it) }?.destructured
    CompositionLocalProvider(LocalContentColor provides ink) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Fila superior: icono y temperatura a la izquierda; el título, pequeño, arriba a la derecha.
            Row(verticalAlignment = Alignment.Top) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    if (state.weatherCode == null) {
                        Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = Amber, modifier = Modifier.size(34.dp))
                    } else {
                        val visual = weatherVisual(state.weatherCode)
                        Icon(visual.icon, contentDescription = visual.label, tint = if (scene?.dark == true) Color.White else visual.tint, modifier = Modifier.size(44.dp))
                        state.weatherTempC?.let {
                            Text("$it°", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.padding(start = 10.dp))
                        }
                    }
                }
                Text(
                    if (state.weatherLoading) tr(
                        "Actualizando…",
                        "Updating…",
                        "Mise à jour…",
                        "Wird aktualisiert …",
                        "Aggiornamento…",
                        "更新中…",
                    ) else tr(
                        "Tiempo previsto",
                        "Forecast",
                        "Prévisions",
                        "Vorhersage",
                        "Previsioni",
                        "天気予報",
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = soft,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (parsed != null) {
                val (sky, max, min, rain) = parsed
                Text(sky, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = ink)
                // Tres datos siempre en las mismas columnas.
                Row(Modifier.fillMaxWidth()) {
                    WeatherStat(tr("Máx", "Max", "Max", "Max", "Max", "最高"), "$max°", ink, soft, Modifier.weight(1f))
                    WeatherStat(tr("Mín", "Min", "Min", "Min", "Min", "最低"), "$min°", ink, soft, Modifier.weight(1f))
                    WeatherStat(tr("Lluvia", "Rain", "Pluie", "Regen", "Pioggia", "降水"), "$rain%", ink, soft, Modifier.weight(1f))
                }
            } else {
                when {
                    state.weatherSummary != null -> Text(state.weatherSummary, style = MaterialTheme.typography.bodyLarge, color = ink)
                    state.weatherMessage != null -> Text(state.weatherMessage, style = MaterialTheme.typography.bodyMedium, color = soft)
                    else -> Text(tr(
                        "Indica ubicación y fecha para ver la previsión.",
                        "Enter a location and date to see the forecast.",
                        "Indique un lieu et une date pour voir les prévisions.",
                        "Gib einen Ort und ein Datum ein, um die Vorhersage zu sehen.",
                        "Inserisci un luogo e una data per vedere le previsioni.",
                        "場所と日付を入力すると天気予報が表示されます。",
                    ), style = MaterialTheme.typography.bodyMedium, color = soft)
                }
            }
            state.weatherAdvice?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = ink)
            }
        }
    }
}

@Composable
private fun WeatherStat(label: String, value: String, ink: Color, soft: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = soft)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ink)
    }
}

/** Casillas para copiar el evento a los calendarios del móvil (Google, Outlook…); todas marcadas por defecto en los eventos nuevos. */
@Composable
private fun CalendarPickCard(pick: CalendarPickState, onToggle: (Long) -> Unit, onRequestPermission: () -> Unit) {
    SoftCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Event, tint = Blue, background = BlueSoft, size = 40.dp)
                Spacer(Modifier.width(10.dp))
                SectionTitle(tr(
                    "Guardar también en tu calendario",
                    "Also save to your calendar",
                    "Enregistrer aussi dans ton calendrier",
                    "Auch in deinem Kalender speichern",
                    "Salva anche nel tuo calendario",
                    "カレンダーにも保存する",
                ))
            }
            when {
                !pick.permission -> {
                    Text(
                        tr(
                            "Para copiar el evento a Google Calendar u otro calendario del móvil, y ver aquí los cambios que hagas allí, necesito permiso para leer y escribir en tu calendario. Si el aviso no aparece, actívalo en Ajustes del móvil → Apps → WakeAgenda → Permisos.",
                            "To copy the event to Google Calendar or another calendar on your phone, and see the changes you make there, I need permission to read and write your calendar. If the prompt doesn't appear, turn it on in your phone's Settings → Apps → WakeAgenda → Permissions.",
                            "Pour copier l’événement dans Google Agenda ou un autre calendrier de ton téléphone, et voir les modifications que tu y fais, j’ai besoin de l’autorisation de lire et d’écrire dans ton calendrier. Si la demande n’apparaît pas, active-la dans Réglages → Applications → WakeAgenda → Autorisations de ton téléphone.",
                            "Um den Termin in Google Kalender oder einen anderen Kalender auf deinem Handy zu kopieren und die Änderungen dort zu sehen, brauche ich die Berechtigung, deinen Kalender zu lesen und zu schreiben. Wenn die Abfrage nicht erscheint, aktiviere sie in den Handy-Einstellungen unter Apps → WakeAgenda → Berechtigungen.",
                            "Per copiare l’evento in Google Calendar o in un altro calendario del telefono, e vedere le modifiche che fai lì, ho bisogno del permesso di leggere e scrivere il tuo calendario. Se la richiesta non compare, attivalo in Impostazioni → App → WakeAgenda → Autorizzazioni del telefono.",
                            "予定を Google カレンダーやスマホの他のカレンダーにコピーし、そこでの変更も反映するには、カレンダーの読み書きの許可が必要です。確認画面が表示されない場合は、スマホの「設定」→「アプリ」→「WakeAgenda」→「権限」でオンにしてください。",
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BigButton(tr(
                        "Permitir acceso al calendario",
                        "Allow calendar access",
                        "Autoriser l’accès au calendrier",
                        "Kalenderzugriff erlauben",
                        "Consenti l’accesso al calendario",
                        "カレンダーへのアクセスを許可",
                    ), onRequestPermission, Modifier.fillMaxWidth(), ButtonStyle.Soft, Icons.Rounded.Event)
                }
                !pick.loaded -> Text(
                    tr(
                        "No he podido leer los calendarios del móvil. El evento se guardará solo en WakeAgenda.",
                        "I couldn't read the phone's calendars. The event will be saved only in WakeAgenda.",
                        "Je n’ai pas pu lire les calendriers du téléphone. L’événement sera enregistré uniquement dans WakeAgenda.",
                        "Ich konnte die Kalender des Handys nicht lesen. Der Termin wird nur in WakeAgenda gespeichert.",
                        "Non è stato possibile leggere i calendari del telefono. L’evento verrà salvato solo in WakeAgenda.",
                        "スマホのカレンダーを読み込めませんでした。予定は WakeAgenda にのみ保存されます。",
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                pick.calendars.isEmpty() -> Text(
                    tr(
                        "No hay calendarios del móvil en los que se pueda escribir.",
                        "There are no phone calendars you can write to.",
                        "Aucun calendrier du téléphone n’est modifiable.",
                        "Es gibt keine Handy-Kalender, in die du schreiben kannst.",
                        "Non ci sono calendari del telefono in cui si possa scrivere.",
                        "書き込みできるスマホのカレンダーがありません。",
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> {
                    Text(
                        tr(
                            "Se copiará a los calendarios marcados y los cambios en cualquiera de los dos sitios se reflejarán en el otro.",
                            "It will be copied to the checked calendars, and changes in either place will show up in the other.",
                            "Il sera copié dans les calendriers cochés, et les modifications faites d’un côté apparaîtront de l’autre.",
                            "Er wird in die markierten Kalender kopiert, und Änderungen an einer Stelle erscheinen auch an der anderen.",
                            "Verrà copiato nei calendari selezionati e le modifiche fatte in un posto compariranno anche nell’altro.",
                            "チェックしたカレンダーにコピーされ、どちらで変更しても両方に反映されます。",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    pick.calendars.forEach { cal ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onToggle(cal.id) }.heightIn(min = 56.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Checkbox(checked = cal.id in pick.selected, onCheckedChange = { onToggle(cal.id) })
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.padding(vertical = 6.dp)) {
                                Text(cal.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                if (cal.account.isNotBlank()) Text(cal.account, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (!cal.syncEnabled) Text(
                                    tr(
                                        "Sin sincronizar en el móvil: no llegará a la nube hasta que lo actives en los ajustes de la cuenta",
                                        "Not synced on the phone: it won't reach the cloud until you turn it on in the account settings",
                                        "Non synchronisé sur le téléphone\u00A0: il n’atteindra le cloud que lorsque tu l’activeras dans les réglages du compte",
                                        "Nicht auf dem Handy synchronisiert: Er gelangt erst in die Cloud, wenn du es in den Kontoeinstellungen aktivierst",
                                        "Non sincronizzato sul telefono: non arriverà nel cloud finché non lo attivi nelle impostazioni dell’account",
                                        "スマホで同期されていません。アカウント設定でオンにするまでクラウドには届きません",
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Descripción del evento, con el mismo estilo que el título. Si es la sugerida, al pulsarla se selecciona entera para
 * que la primera letra que escriba el usuario la sustituya.
 */
@Composable
private fun DescriptionField(text: String, auto: Boolean, onChange: (String) -> Unit) {
    val field = rememberFieldValue(text)
    var focused by remember { mutableStateOf(false) }
    // Lo que había antes de pulsar el micro, para devolverlo si el dictado se cancela.
    var beforeDictation by remember { mutableStateOf<String?>(null) }
    // Al enfocar la sugerencia se selecciona todo. Se aplica tras el toque, que si no recoloca el cursor encima.
    androidx.compose.runtime.LaunchedEffect(focused) {
        if (focused && auto && field.value.text.isNotEmpty()) {
            kotlinx.coroutines.delay(60)
            field.value = field.value.allSelected()
        }
    }
    OutlinedTextField(
        value = field.value,
        onValueChange = { v ->
            field.value = v
            if (v.text != text) onChange(v.text)
        },
        label = { Text(tr("Descripción", "Description", "Description", "Beschreibung", "Descrizione", "説明")) },
        trailingIcon = {
            // Al pulsar el micro se borra lo escrito: lo dictado lo sustituye.
            DictationButton(
                onStart = { beforeDictation = text; onChange("") },
                onResult = { spoken -> beforeDictation = null; onChange(dictatedText(spoken)) },
                onCancel = { beforeDictation?.let(onChange); beforeDictation = null },
            )
        },
        minLines = 2,
        shape = MaterialTheme.shapes.medium,
        textStyle = MaterialTheme.typography.titleMedium,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .selectAllOnDoubleTap(field),
    )
}

/** Interruptor «Recordatorio con alarma»: el aviso suena como una alarma, sin el resumen final de tiempo y noticias. */
@Composable
private fun AlarmReminderRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (checked) AmberSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable { onChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Alarm, contentDescription = null, tint = Amber, modifier = Modifier.size(30.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                tr("Recordatorio con alarma", "Reminder with alarm", "Rappel avec alarme", "Erinnerung mit Wecker", "Promemoria con sveglia", "アラーム付きリマインダー"),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                tr(
                    "Suena como una alarma, sin el resumen final de tiempo y noticias.",
                    "Rings like an alarm, without the final weather and news summary.",
                    "Sonne comme une alarme, sans le résumé final météo et actualités.",
                    "Klingelt wie ein Wecker, ohne die abschließende Wetter- und Nachrichtenübersicht.",
                    "Suona come una sveglia, senza il riepilogo finale di meteo e notizie.",
                    "アラームのように鳴ります（最後の天気とニュースのまとめはありません）。",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange, colors = appSwitchColors(Amber))
    }
}
/**
 * Si el evento va en otra zona (un vuelo desde Tenerife), las horas de arriba están en la del móvil; aquí se dice cuáles
 * son en la del evento, para no confundirse al editarlas.
 */
@Composable
private fun ForeignZoneNote(state: EventEditState) {
    if (state.range.allDay) return
    val device = ZoneId.systemDefault()
    val start = EventStorage.startMillis(state.range, device)
    val foreign = com.wakeagenda.app.domain.model.EventTime.foreignZone(state.timeZone, start, device) ?: return
    val end = EventStorage.endMillis(state.range, device)
    val place = com.wakeagenda.app.domain.model.EventTime.zoneLabel(foreign)
    val here = com.wakeagenda.app.domain.model.EventTime.zoneLabel(device)
    val local = com.wakeagenda.app.domain.model.EventTime.hm(start, foreign) + " – " +
        com.wakeagenda.app.domain.model.EventTime.hm(end, foreign)
    Text(
        tr(
            "Horas en la zona de tu móvil ($here). En $place: $local",
            "Times in your phone’s zone ($here). In $place: $local",
            "Heures dans le fuseau de ton téléphone ($here). À $place : $local",
            "Zeiten in der Zone deines Handys ($here). In $place: $local",
            "Orari nel fuso del telefono ($here). A $place: $local",
            "時刻はスマホのタイムゾーン（${here}）です。${place} では ${local}",
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}
