package com.wakeagenda.app.ui.agenda

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
class EventOpenViewModel @Inject constructor(private val repository: EventRepository) : ViewModel() {
    private val _event = MutableStateFlow<Event?>(null)
    val event: StateFlow<Event?> = _event.asStateFlow()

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
    event?.let { shown ->
        EventDetailDialog(
            shown,
            onEdit = { PendingEventOpen.clear(); onEdit(shown) },
            onDismiss = { PendingEventOpen.clear() },
        )
    }
}
