package com.wakeagenda.app.ui.more

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.calendar.CalendarSyncer
import com.wakeagenda.app.calendar.DeviceCalendar
import com.wakeagenda.app.calendar.DeviceCalendarSource
import com.wakeagenda.app.calendar.SyncResult
import com.wakeagenda.app.data.prefs.UserPrefs
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.appSwitchColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ImportUiState(
    val hasPermission: Boolean = false,
    /** Se pidió el permiso y sigue sin concederse: Android ya no vuelve a preguntar, hay que ir a Ajustes. */
    val permissionDenied: Boolean = false,
    val loading: Boolean = false,
    val calendars: List<DeviceCalendar> = emptyList(),
    val selected: Set<Long> = emptySet(),
    /** Eventos próximos que tiene cada calendario en el móvil (para ver de un vistazo cuál trae qué). */
    val counts: Map<Long, Int> = emptyMap(),
    /** Mantener la agenda al día sola (al abrir la app y mientras está abierta). */
    val keepSynced: Boolean = true,
    val resultMessage: String? = null,
    val resultIsError: Boolean = false,
)

@HiltViewModel
class ImportCalendarViewModel @Inject constructor(
    private val source: DeviceCalendarSource,
    private val syncer: CalendarSyncer,
    private val prefs: UserPrefs,
) : ViewModel() {

    private val _state = MutableStateFlow(
        ImportUiState(
            hasPermission = source.hasPermission(),
            // Quien ya había sincronizado conserva su elección; quien llega por primera vez lo tiene activado.
            keepSynced = prefs.calendarSyncIds.isEmpty() || prefs.calendarAutoSync,
        ),
    )
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    /** Aviso de una sincronización terminada sin problemas: el diálogo se cierra y muestra este mensaje. Es un evento (no estado) para que no se repita al reabrir. */
    private val _completed = Channel<String>(Channel.BUFFERED)
    val completed = _completed.receiveAsFlow()

    /** Se llama al abrir el diálogo y al volver de pedir el permiso o de los ajustes. Limpia el resultado anterior. */
    fun refresh(afterPermissionRequest: Boolean = false) {
        val granted = source.hasPermission()
        _state.update {
            it.copy(
                hasPermission = granted,
                permissionDenied = !granted && (afterPermissionRequest || it.permissionDenied),
                loading = granted,
                resultMessage = null,
                resultIsError = false,
            )
        }
        if (!granted) return
        viewModelScope.launch {
            val list = try {
                source.calendars()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (list == null) {
                _state.update {
                    it.copy(
                        loading = false,
                        resultMessage = tr("No he podido leer los calendarios del móvil. Inténtalo de nuevo.", "I couldn't read the phone's calendars. Try again."),
                        resultIsError = true,
                    )
                }
                return@launch
            }
            val available = list.map { c -> c.id }.toSet()
            // Primero lo que se eligió la última vez; si no, los calendarios que el móvil sí está sincronizando.
            val remembered = prefs.calendarSyncIds.intersect(available)
            val defaults = list.filter { c -> c.syncEnabled }.map { c -> c.id }.toSet()
            val counts = try {
                val today = java.time.LocalDate.now()
                val zone = java.time.ZoneId.systemDefault()
                source.instanceCounts(
                    today.atStartOfDay(zone).toInstant().toEpochMilli(),
                    today.plusDays(365).atStartOfDay(zone).toInstant().toEpochMilli(),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyMap()
            }
            _state.update { it.copy(loading = false, calendars = list, counts = counts, selected = it.selected.ifEmpty { remembered.ifEmpty { defaults } }) }
        }
    }

    fun toggle(id: Long) = _state.update { it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id) }

    fun setKeepSynced(value: Boolean) = _state.update { it.copy(keepSynced = value) }

    fun import() {
        val current = _state.value
        val ids = current.selected
        if (ids.isEmpty() || current.loading) return
        _state.update { it.copy(loading = true, resultMessage = null, resultIsError = false) }
        viewModelScope.launch {
            val result = syncer.sync(ids)
            if (result is SyncResult.Done) prefs.setCalendarSync(ids, current.keepSynced)
            val text = message(result)
            _state.update {
                it.copy(
                    loading = false,
                    hasPermission = result !is SyncResult.NoPermission,
                    resultMessage = text,
                    resultIsError = result !is SyncResult.Done || result.failed > 0,
                )
            }
            // Con eventos sincronizados y sin fallos no hay nada más que hacer aquí: se cierra. Si hubo un
            // problema o no había eventos, el diálogo se queda abierto para que se lea el motivo.
            if (result is SyncResult.Done && result.failed == 0 && result.total > 0) _completed.trySend(text)
        }
    }

    private fun message(result: SyncResult): String = when (result) {
        is SyncResult.NoPermission -> tr("Falta el permiso para leer el calendario.", "The permission to read the calendar is missing.")
        is SyncResult.Failed -> tr("No he podido leer el calendario del móvil. Inténtalo de nuevo.", "I couldn't read the phone's calendar. Try again.")
        is SyncResult.Done -> when {
            result.total == 0 && result.removed == 0 -> tr(
                "No hay eventos próximos en los calendarios elegidos. Si esperabas verlos, comprueba que la sincronización de calendario está activada en los ajustes de la cuenta del móvil.",
                "There are no upcoming events in the chosen calendars. If you expected some, check that calendar sync is turned on in the account settings on your phone.",
            )
            else -> buildString {
                append(tr("Listo: ${result.total} eventos al día en tu agenda", "Done: ${result.total} events up to date in your agenda"))
                if (result.created > 0) append(tr(" (${result.created} nuevos)", " (${result.created} new)"))
                if (result.removed > 0) append(tr(" · ${result.removed} quitados porque ya no están en tu calendario", " · ${result.removed} removed because they are no longer in your calendar"))
                if (result.failed > 0) append(tr(" · ${result.failed} no se pudieron guardar", " · ${result.failed} could not be saved"))
                append('.')
            }
        }
    }
}

@Composable
fun ImportCalendarDialog(onDismiss: () -> Unit, viewModel: ImportCalendarViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refresh(afterPermissionRequest = true) }
    // Al volver de los ajustes de la app se vuelve a mirar si ya se concedió el permiso.
    val settingsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { viewModel.refresh() }
    LaunchedEffect(Unit) { viewModel.refresh() }
    LaunchedEffect(Unit) {
        viewModel.completed.collect { text ->
            android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
            onDismiss()
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(tr("Importar calendario del móvil", "Import phone calendar"), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
                if (state.hasPermission) state.resultMessage?.let { message ->
                    Text(
                        message,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.resultIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }
                when {
                    !state.hasPermission -> {
                        Text(
                            tr("Necesito leer los calendarios de tu teléfono (Google, Outlook/Hotmail… los que tengas añadidos en sus ajustes). Solo los leo; no cambio nada en ellos.", "I need to read the calendars on your phone (Google, Outlook/Hotmail… whichever you have added in its settings). I only read them; I don't change anything in them."),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (state.permissionDenied) {
                            Text(
                                tr("Android ya no me deja volver a preguntar. Abre los ajustes de la app, entra en Permisos → Calendario y elige «Permitir».", "Android won't let me ask again. Open the app settings, go to Permissions → Calendar and choose “Allow”."),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.error,
                            )
                            BigButton(
                                tr("Abrir ajustes de la app", "Open app settings"),
                                {
                                    settingsLauncher.launch(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                                    )
                                },
                                Modifier.fillMaxWidth(),
                                ButtonStyle.Blue,
                                Icons.Rounded.CalendarMonth,
                            )
                        } else {
                            BigButton(tr("Dar permiso", "Grant permission"), { permissionLauncher.launch(Manifest.permission.READ_CALENDAR) }, Modifier.fillMaxWidth(), ButtonStyle.Blue, Icons.Rounded.CalendarMonth)
                        }
                    }
                    state.loading -> CircularProgressIndicator()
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
                                        if (cal.account.isNotBlank()) Text(
                                            cal.account + accountKind(cal.accountType),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            (state.counts[cal.id] ?: 0).let { n -> tr("$n eventos próximos en el móvil", "$n upcoming events on the phone") },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (!cal.visible) Text(
                                            tr("Oculto en la app de calendario del móvil: si no trae eventos, actívalo allí (Gestionar calendarios)", "Hidden in the phone's calendar app: if it brings no events, turn it on there (Manage calendars)"),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                        if (!cal.syncEnabled) Text(
                                            tr("Sin sincronizar en el móvil: actívalo en los ajustes de la cuenta o saldrá vacío", "Not synced on the phone: turn it on in the account settings or it will come out empty"),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().clickable { viewModel.setKeepSynced(!state.keepSynced) }.heightIn(min = 56.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(tr("Mantener sincronizado", "Keep in sync"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    tr("Se actualiza al abrir la app y mientras la usas", "Updates when you open the app and while you use it"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = state.keepSynced, onCheckedChange = viewModel::setKeepSynced, colors = appSwitchColors())
                        }
                        BigButton(tr("Sincronizar", "Sync"), viewModel::import, Modifier.fillMaxWidth(), ButtonStyle.Orange, enabled = state.selected.isNotEmpty())
                    }
                }
                BigButton(tr("Cerrar", "Close"), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Soft)
            }
        }
    }
}

/** « · Google», « · Samsung»…: de qué tipo de cuenta viene el calendario (ayuda a distinguir calendarios con el mismo nombre). */
private fun accountKind(type: String): String = when {
    type.isBlank() -> ""
    type == "com.google" -> " · Google"
    type == "LOCAL" -> tr(" · solo en el móvil", " · phone only")
    type.contains("osp.app.signin") || type.contains("samsung", ignoreCase = true) -> " · Samsung"
    type.contains("exchange", ignoreCase = true) || type.contains("outlook", ignoreCase = true) -> " · Outlook/Exchange"
    else -> " · $type"
}
