package com.wakeagenda.app.ui.alarms

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.DaysMask
import com.wakeagenda.app.domain.model.RepeatMode
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.usecase.DeleteAlarmUseCase
import com.wakeagenda.app.domain.usecase.SaveAlarmUseCase
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.BigChoiceRow
import com.wakeagenda.app.ui.components.GlassCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import javax.inject.Inject

data class AlarmEditState(
    val loaded: Boolean = false,
    val id: Long = 0,
    val hour: Int = 7,
    val minute: Int = 0,
    val label: String = "",
    val soundUri: String? = null,
    val volume: Float = 0.8f,
    val vibrate: Boolean = true,
    val repeatMode: RepeatMode = RepeatMode.ONCE,
    val customDays: Int = 0,
) {
    val isNew: Boolean get() = id == 0L
}

@HiltViewModel
class AlarmEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: AlarmRepository,
    private val saveAlarm: SaveAlarmUseCase,
    private val deleteAlarm: DeleteAlarmUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(AlarmEditState())
    val state: StateFlow<AlarmEditState> = _state.asStateFlow()

    init {
        val id = savedStateHandle.get<Long>("id") ?: -1L
        viewModelScope.launch {
            val alarm = if (id > 0) repository.getAlarm(id) else null
            _state.value = if (alarm != null) {
                AlarmEditState(
                    loaded = true, id = alarm.id, hour = alarm.hour, minute = alarm.minute,
                    label = alarm.label, soundUri = alarm.soundUri, volume = alarm.volume,
                    vibrate = alarm.vibrate, repeatMode = alarm.repeatMode, customDays = alarm.customDaysMask,
                )
            } else AlarmEditState(loaded = true)
        }
    }

    fun update(transform: (AlarmEditState) -> AlarmEditState) = _state.update(transform)

    fun save(hour: Int, minute: Int, onSaved: () -> Unit) {
        val s = _state.value
        // Repetición personalizada sin ningún día equivale a una sola vez.
        val mode = if (s.repeatMode == RepeatMode.CUSTOM && s.customDays == 0) RepeatMode.ONCE else s.repeatMode
        viewModelScope.launch {
            saveAlarm(
                Alarm(
                    id = s.id, hour = hour, minute = minute, label = s.label.trim(),
                    soundUri = s.soundUri, volume = s.volume, vibrate = s.vibrate,
                    repeatMode = mode, customDaysMask = s.customDays, enabled = true,
                ),
            )
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val id = _state.value.id
        viewModelScope.launch {
            if (id > 0) deleteAlarm(id)
            onDeleted()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditScreen(
    onClose: () -> Unit,
    viewModel: AlarmEditViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.let {
                IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            viewModel.update { it.copy(soundUri = uri?.toString()) }
        }
    }

    if (!state.loaded) return

    val timeState = rememberTimePickerState(initialHour = state.hour, initialMinute = state.minute, is24Hour = true)

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Cerrar", modifier = Modifier.size(32.dp))
            }
            Text(
                if (state.isNew) "Nueva alarma" else "Editar alarma",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TimePicker(state = timeState)
        }

        OutlinedTextField(
            value = state.label,
            onValueChange = { v -> viewModel.update { it.copy(label = v) } },
            label = { Text("Nombre de la alarma") },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            textStyle = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth(),
        )

        SectionTitle("Repetición")
        BigChoiceRow(
            options = RepeatMode.entries.map { it to it.label },
            selected = state.repeatMode,
            onSelect = { m -> viewModel.update { it.copy(repeatMode = m) } },
        )
        if (state.repeatMode == RepeatMode.CUSTOM) {
            DayPicker(
                mask = state.customDays,
                onToggle = { day -> viewModel.update { it.copy(customDays = it.customDays xor DaysMask.bitFor(day)) } },
            )
        }

        SectionTitle("Sonido")
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(32.dp))
                Text(
                    ringtoneTitle(context, state.soundUri),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                BigButton(
                    text = "Cambiar",
                    onClick = { ringtonePicker.launch(ringtonePickerIntent(state.soundUri)) },
                    container = MaterialTheme.colorScheme.secondary,
                    content = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.heightIn(min = 56.dp),
                )
            }
        }

        SectionTitle("Volumen")
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(32.dp))
                Slider(
                    value = state.volume,
                    onValueChange = { v -> viewModel.update { it.copy(volume = v) } },
                    valueRange = 0.1f..1f,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
            }
        }

        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Vibración", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Switch(
                    checked = state.vibrate,
                    onCheckedChange = { v -> viewModel.update { it.copy(vibrate = v) } },
                    modifier = Modifier.scale(1.4f).padding(end = 12.dp),
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        BigButton(
            text = "Guardar",
            onClick = { viewModel.save(timeState.hour, timeState.minute, onClose) },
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
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun DayPicker(mask: Int, onToggle: (DayOfWeek) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        DayOfWeek.entries.forEach { day ->
            val selected = DaysMask.has(mask, day)
            Surface(
                onClick = { onToggle(day) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 12.dp)) {
                    Text(shortDayNames[day.value - 1], style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

private fun ringtonePickerIntent(current: String?): Intent =
    Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        putExtra(
            RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
            current?.let(Uri::parse) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
        )
    }

private fun ringtoneTitle(context: Context, uri: String?): String {
    val target = uri?.let(Uri::parse) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
    return runCatching { RingtoneManager.getRingtone(context, target)?.getTitle(context) }
        .getOrNull() ?: "Tono por defecto"
}
