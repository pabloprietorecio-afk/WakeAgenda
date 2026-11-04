package com.wakeagenda.app.ui.agenda

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.agenda.PendingEventOpen
import com.wakeagenda.app.domain.model.Event
import com.wakeagenda.app.domain.model.atOccurrence
import com.wakeagenda.app.domain.repository.EventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EventOpenViewModel @Inject constructor(
    private val repository: EventRepository,
    private val scheduler: com.wakeagenda.app.domain.scheduling.EventReminderScheduler,
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val deleteEventUseCase: com.wakeagenda.app.domain.usecase.DeleteEventUseCase,
    private val deleteOccurrenceUseCase: com.wakeagenda.app.domain.usecase.DeleteEventOccurrenceUseCase,
) : ViewModel() {

    /** Borra desde la ficha: en una serie, [wholeSeries] decide entre toda la serie o solo la ocurrencia vista. */
    fun delete(event: Event, wholeSeries: Boolean) {
        viewModelScope.launch {
            if (wholeSeries || event.repeat == com.wakeagenda.app.domain.model.EventRepeat.NONE) {
                deleteEventUseCase(event.id)
            } else {
                val day = java.time.Instant.ofEpochMilli(event.startMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
                deleteOccurrenceUseCase(event.id, day)
            }
        }
    }
    private val _event = MutableStateFlow<Event?>(null)
    val event: StateFlow<Event?> = _event.asStateFlow()

    /** Suspende el aviso del evento abierto [minutes] minutos y quita el aviso de la barra. */
    fun snooze(event: Event, minutes: Int) {
        context.getSystemService(android.app.NotificationManager::class.java)
            .cancel(com.wakeagenda.app.agenda.eventNotificationId(event.id))
        scheduler.snooze(event.id, event.startMillis, minutes)
    }

    fun load(request: Pair<Long, Long>?) {
        if (request == null) {
            _event.value = null
            return
        }
        viewModelScope.launch {
            _event.value = repository.getEvent(request.first)?.atOccurrence(request.second)
            // Si el evento ya no existe, se descarta la petición.
            if (_event.value == null) PendingEventOpen.clear()
        }
    }
}

/** Muestra la ficha del evento pedido desde su aviso («Ver»); «Editar» abre su edición. */
@Composable
fun EventDetailHost(onEdit: (Event) -> Unit, viewModel: EventOpenViewModel = hiltViewModel()) {
    val request by PendingEventOpen.request.collectAsStateWithLifecycle()
    val event by viewModel.event.collectAsStateWithLifecycle()
    LaunchedEffect(request) { viewModel.load(request) }
    var picking by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    event?.let { shown ->
        if (picking) {
            SnoozePickerDialog(
                initialMinutes = com.wakeagenda.app.alarm.SnoozePrefs.get(context),
                onConfirm = { minutes ->
                    viewModel.snooze(shown, minutes)
                    picking = false
                    PendingEventOpen.clear()
                },
                onDismiss = { picking = false },
            )
        } else {
            // Esta ficha solo se abre desde el aviso de un evento: aquí sí se ofrece suspenderlo.
            EventDetailDialog(
                shown,
                onEdit = { PendingEventOpen.clear(); onEdit(shown) },
                onDismiss = { PendingEventOpen.clear() },
                onSnooze = { picking = true },
            )
        }
    }
}
