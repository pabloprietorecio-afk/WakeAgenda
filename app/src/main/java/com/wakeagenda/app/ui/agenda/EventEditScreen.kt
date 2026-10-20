package com.wakeagenda.app.ui.agenda

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.domain.model.ReminderOptions
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.domain.usecase.DeleteEventUseCase
import com.wakeagenda.app.domain.usecase.SaveEventUseCase
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.BigChoiceRow
import com.wakeagenda.app.ui.components.GlassCard
import com.wakeagenda.app.weather.WeatherResult
import com.wakeagenda.app.weather.WeatherService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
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

private const val CUSTOM_REMINDER = -1

data class EventEditState(
    val loaded: Boolean = false,
    val id: Long = 0,
    val title: String = "",
    val date: LocalDate = LocalDate.now(),
    val time: LocalTime = LocalTime.of(LocalTime.now().hour, 0).plusHours(1),
    val location: String = "",
    val description: String = "",
    val category: EventCategory = EventCategory.PERSONAL,
    val reminderChoice: Int = 15,
    val customReminderText: String = "",
    val weatherLoading: Boolean = false,
    val weatherSummary: String? = null,
    val weatherAdvice: String? = null,
    val weatherMessage: String? = null,
) {
    val isNew: Boolean get() = id == 0L
    val reminderMinutes: Int
        get() = if (reminderChoice == CUSTOM_REMINDER) customReminderText.toIntOrNull()?.coerceIn(0, 60 * 24 * 30) ?: 15
        else reminderChoice
}

@HiltViewModel
class EventEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: EventRepository,
    private val saveEvent: SaveEventUseCase,
    private val deleteEvent: DeleteEventUseCase,
    private val weather: WeatherService,
) : ViewModel() {

    private val _state = MutableStateFlow(EventEditState())
    val state: StateFlow<EventEditState> = _state.asStateFlow()
    private var weatherJob: Job? = null

    init {
        val id = savedStateHandle.get<Long>("id") ?: -1L
        viewModelScope.launch {
            val event = if (id > 0) repository.getEvent(id) else null
            _state.value = if (event != null) {
                val start = Instant.ofEpochMilli(event.startMillis).atZone(ZoneId.systemDefault())
                val isPreset = ReminderOptions.presets.any { it.first == event.reminderMinutes }
                EventEditState(
                    loaded = true, id = event.id, title = event.title,
                    date = start.toLocalDate(), time = start.toLocalTime().withSecond(0).withNano(0),
                    location = event.location, description = event.description, category = event.category,
                    reminderChoice = if (isPreset) event.reminderMinutes else CUSTOM_REMINDER,
                    customReminderText = if (isPreset) "" else event.reminderMinutes.toString(),
                    weatherAdvice = event.weatherAdvice,
                )
            } else EventEditState(loaded = true)
        }
    }

    fun update(transform: (EventEditState) -> EventEditState) = _state.update(transform)

    /** Consulta la previsión de la fecha y ubicación actuales. */
    fun refreshWeather() {
        val s = _state.value
        weatherJob?.cancel()
        if (s.location.isBlank()) {
            _state.update { it.copy(weatherMessage = "Añade una ubicación para consultar el tiempo.", weatherSummary = null, weatherAdvice = null) }
            return
        }
        weatherJob = viewModelScope.launch {
            _state.update { it.copy(weatherLoading = true, weatherMessage = null) }
            val result = weather.forecastFor(s.location.trim(), s.date)
            _state.update { st ->
                when (result) {
                    is WeatherResult.Success -> st.copy(
                        weatherLoading = false,
                        weatherSummary = result.forecast.summary,
                        weatherAdvice = result.forecast.advice,
                        weatherMessage = null,
                    )
                    is WeatherResult.LocationNotFound -> st.copy(
                        weatherLoading = false, weatherSummary = null, weatherAdvice = null,
                        weatherMessage = "No encuentro «${result.query}». Prueba con ciudad o población.",
                    )
                    WeatherResult.OutOfRange -> st.copy(
                        weatherLoading = false, weatherSummary = null, weatherAdvice = null,
                        weatherMessage = "La previsión solo está disponible para los próximos 15 días.",
                    )
                    WeatherResult.NetworkError -> st.copy(
                        weatherLoading = false,
                        weatherMessage = "No se pudo consultar el tiempo. Inténtalo de nuevo.",
                    )
                }
            }
        }
    }

    fun save(onSaved: () -> Unit) {
        val s = _state.value
        viewModelScope.launch {
            val start = LocalDateTime.of(s.date, s.time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            saveEvent(
                Event(
                    id = s.id,
                    title = s.title.trim().ifBlank { "Evento" },
                    startMillis = start,
                    location = s.location.trim(),
                    description = s.description.trim(),
                    category = s.category,
                    reminderMinutes = s.reminderMinutes,
                    weatherAdvice = s.weatherAdvice,
                ),
            )
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val id = _state.value.id
        viewModelScope.launch {
            if (id > 0) deleteEvent(id)
            onDeleted()
        }
    }
}

private val dateFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.forLanguageTag("es-ES"))
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditScreen(
    onClose: () -> Unit,
    viewModel: EventEditViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }

    if (!state.loaded) return

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Cerrar", modifier = Modifier.size(32.dp))
            }
            Text(
                if (state.isNew) "Nuevo evento" else "Editar evento",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        OutlinedTextField(
            value = state.title,
            onValueChange = { v -> viewModel.update { it.copy(title = v) } },
            label = { Text("Título") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            textStyle = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            BigButton(
                text = state.date.format(dateFormatter),
                onClick = { showDate = true },
                icon = Icons.Rounded.Event,
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1.4f),
            )
            BigButton(
                text = state.time.format(timeFormatter),
                onClick = { showTime = true },
                icon = Icons.Rounded.Schedule,
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
        }

        OutlinedTextField(
            value = state.location,
            onValueChange = { v -> viewModel.update { it.copy(location = v) } },
            label = { Text("Ubicación (ciudad o población)") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { viewModel.refreshWeather() }),
            modifier = Modifier.fillMaxWidth(),
        )

        WeatherCard(state, onRefresh = viewModel::refreshWeather)

        OutlinedTextField(
            value = state.description,
            onValueChange = { v -> viewModel.update { it.copy(description = v) } },
            label = { Text("Descripción") },
            minLines = 2,
            shape = MaterialTheme.shapes.medium,
            textStyle = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth(),
        )

        Text("Categoría", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        BigChoiceRow(
            options = EventCategory.entries.map { it to it.label },
            selected = state.category,
            onSelect = { c -> viewModel.update { it.copy(category = c) } },
        )

        Text("Recordatorio", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        BigChoiceRow(
            options = ReminderOptions.presets + (CUSTOM_REMINDER to "Personalizado"),
            selected = state.reminderChoice,
            onSelect = { c -> viewModel.update { it.copy(reminderChoice = c) } },
        )
        if (state.reminderChoice == CUSTOM_REMINDER) {
            OutlinedTextField(
                value = state.customReminderText,
                onValueChange = { v -> viewModel.update { it.copy(customReminderText = v.filter(Char::isDigit).take(5)) } },
                label = { Text("Minutos antes") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = MaterialTheme.shapes.medium,
                textStyle = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(4.dp))
        BigButton(
            text = "Guardar",
            onClick = { viewModel.save(onClose) },
            icon = Icons.Rounded.Done,
            container = MaterialTheme.colorScheme.secondary,
            content = MaterialTheme.colorScheme.onSecondary,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!state.isNew) {
            BigButton(
                text = "Eliminar",
                onClick = { viewModel.delete(onClose) },
                icon = Icons.Rounded.Delete,
                container = MaterialTheme.colorScheme.error,
                content = MaterialTheme.colorScheme.onError,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        viewModel.update { it.copy(date = picked) }
                        if (state.location.isNotBlank()) viewModel.refreshWeather()
                    }
                    showDate = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancelar") } },
        ) { DatePicker(state = pickerState) }
    }

    if (showTime) {
        val pickerState = rememberTimePickerState(
            initialHour = state.time.hour, initialMinute = state.time.minute, is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.update { it.copy(time = LocalTime.of(pickerState.hour, pickerState.minute)) }
                    showTime = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("Cancelar") } },
            text = { TimePicker(state = pickerState) },
        )
    }
}

@Composable
private fun WeatherCard(state: EventEditState, onRefresh: () -> Unit) {
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.WbSunny,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(30.dp),
                )
                Text(
                    "Tiempo previsto",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).padding(start = 10.dp),
                )
                TextButton(onClick = onRefresh) {
                    Text(if (state.weatherLoading) "Consultando…" else "Consultar", style = MaterialTheme.typography.titleMedium)
                }
            }
            when {
                state.weatherSummary != null -> Text(state.weatherSummary, style = MaterialTheme.typography.bodyLarge)
                state.weatherMessage != null -> Text(
                    state.weatherMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                )
                else -> Text(
                    "Indica ubicación y fecha para ver la previsión.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                )
            }
            state.weatherAdvice?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}
