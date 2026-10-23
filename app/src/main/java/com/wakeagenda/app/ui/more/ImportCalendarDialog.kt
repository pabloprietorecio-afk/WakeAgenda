package com.wakeagenda.app.ui.more

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.calendar.CalendarImport
import com.wakeagenda.app.calendar.DeviceCalendar
import com.wakeagenda.app.calendar.DeviceCalendarSource
import com.wakeagenda.app.domain.repository.EventRepository
import com.wakeagenda.app.domain.usecase.SaveEventUseCase
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class ImportUiState(
    val hasPermission: Boolean = false,
    val loading: Boolean = false,
    val calendars: List<DeviceCalendar> = emptyList(),
    val selected: Set<Long> = emptySet(),
    val resultMessage: String? = null,
)

@HiltViewModel
class ImportCalendarViewModel @Inject constructor(
    private val source: DeviceCalendarSource,
    private val events: EventRepository,
    private val saveEvent: SaveEventUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(ImportUiState(hasPermission = source.hasPermission()))
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    fun refresh() {
        val granted = source.hasPermission()
        _state.update { it.copy(hasPermission = granted, loading = granted) }
        if (!granted) return
        viewModelScope.launch {
            val list = source.calendars()
            _state.update { it.copy(loading = false, calendars = list, selected = it.selected.ifEmpty { list.map { c -> c.id }.toSet() }) }
        }
    }

    fun toggle(id: Long) = _state.update { it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id) }

    fun import() {
        val ids = _state.value.selected
        if (ids.isEmpty()) return
        _state.update { it.copy(loading = true, resultMessage = null) }
        viewModelScope.launch {
            val zone = ZoneId.systemDefault()
            val from = LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli()
            val to = LocalDate.now().plusDays(IMPORT_DAYS).atStartOfDay(zone).toInstant().toEpochMilli()
            val incoming = source.instances(ids, from, to).map { CalendarImport.toEvent(it, zone) }
            val merged = CalendarImport.merge(events.getImported(), incoming)
            merged.forEach { saveEvent(it) }
            _state.update {
                it.copy(
                    loading = false,
                    resultMessage = if (merged.isEmpty()) tr("No hay eventos próximos en los calendarios elegidos.", "There are no upcoming events in the chosen calendars.")
                    else tr("Listo: ${merged.size} eventos al día en tu agenda.", "Done: ${merged.size} events up to date in your agenda."),
                )
            }
        }
    }

    private companion object {
        const val IMPORT_DAYS = 365L
    }
}

@Composable
fun ImportCalendarDialog(onDismiss: () -> Unit, viewModel: ImportCalendarViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refresh() }
    LaunchedEffect(Unit) { viewModel.refresh() }

    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Importar calendario del móvil", "Import phone calendar"), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                when {
                    !state.hasPermission -> {
                        Text(
                            tr("Necesito leer los calendarios de tu teléfono (Google, Outlook/Hotmail… los que tengas añadidos en sus ajustes). Solo los leo; no cambio nada en ellos.", "I need to read the calendars on your phone (Google, Outlook/Hotmail… whichever you have added in its settings). I only read them; I don't change anything in them."),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        BigButton(tr("Dar permiso", "Grant permission"), { launcher.launch(Manifest.permission.READ_CALENDAR) }, Modifier.fillMaxWidth(), ButtonStyle.Blue, Icons.Rounded.CalendarMonth)
                    }
                    state.loading -> CircularProgressIndicator()
                    state.resultMessage != null -> Text(state.resultMessage.orEmpty(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
                    state.calendars.isEmpty() -> Text(
                        tr("No encuentro calendarios en el teléfono. Añade tu cuenta de Google u Outlook en Ajustes del móvil y vuelve a intentarlo.", "I can't find any calendars on the phone. Add your Google or Outlook account in your phone's Settings and try again."),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> {
                        Text(
                            tr("Elige qué calendarios traer (los próximos 12 meses). Se puede repetir sin duplicar.", "Choose which calendars to bring in (the next 12 months). You can repeat it without creating duplicates."),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(Modifier.heightIn(max = 280.dp).scrollWithBar()) {
                            state.calendars.forEach { cal ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { viewModel.toggle(cal.id) }.heightIn(min = 56.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(checked = cal.id in state.selected, onCheckedChange = { viewModel.toggle(cal.id) })
                                    Spacer(Modifier.width(6.dp))
                                    Column(Modifier.padding(vertical = 6.dp)) {
                                        Text(cal.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                        if (cal.account.isNotBlank()) Text(cal.account, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                        BigButton(tr("Importar", "Import"), viewModel::import, Modifier.fillMaxWidth(), ButtonStyle.Orange, enabled = state.selected.isNotEmpty())
                    }
                }
                BigButton(tr("Cerrar", "Close"), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Soft)
            }
        }
    }
}
