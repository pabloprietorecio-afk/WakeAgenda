package com.wakeagenda.app.ui.alarms

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.alarm.NextAlarmCalculator
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.DaysMask
import com.wakeagenda.app.domain.model.RepeatMode
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.domain.usecase.DeleteAlarmUseCase
import com.wakeagenda.app.domain.usecase.SaveAlarmUseCase
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.DayCircles
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.SectionTitle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.appSwitchColors
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import com.wakeagenda.app.ui.util.relativeLabel
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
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
    val date: LocalDate? = null,
) {
    val isNew: Boolean get() = id == 0L

    /** Días activos según el modo de repetición actual. */
    val mask: Int
        get() = when (repeatMode) {
            RepeatMode.ONCE -> 0
            RepeatMode.DAILY -> DaysMask.ALL
            RepeatMode.WEEKDAYS -> DaysMask.WEEKDAYS
            RepeatMode.WEEKENDS -> DaysMask.WEEKENDS
            RepeatMode.CUSTOM -> customDays
        }

    /** Al elegir días repetidos se descarta la fecha concreta; "Una vez" la conserva. */
    fun withMask(m: Int): AlarmEditState = when (m) {
        0 -> copy(repeatMode = RepeatMode.ONCE, customDays = 0)
        DaysMask.ALL -> copy(repeatMode = RepeatMode.DAILY, customDays = m, date = null)
        DaysMask.WEEKDAYS -> copy(repeatMode = RepeatMode.WEEKDAYS, customDays = m, date = null)
        DaysMask.WEEKENDS -> copy(repeatMode = RepeatMode.WEEKENDS, customDays = m, date = null)
        else -> copy(repeatMode = RepeatMode.CUSTOM, customDays = m, date = null)
    }

    fun withDate(d: LocalDate?): AlarmEditState = copy(date = d, repeatMode = if (d != null) RepeatMode.ONCE else repeatMode, customDays = if (d != null) 0 else customDays)

    fun toAlarm(enabled: Boolean = true) = Alarm(
        id = id, hour = hour, minute = minute, label = label.trim(), soundUri = soundUri,
        volume = volume, vibrate = vibrate, repeatMode = repeatMode, customDaysMask = customDays,
        enabled = enabled,
        dateEpochDay = if (repeatMode == RepeatMode.ONCE) date?.toEpochDay() else null,
    )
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
                    date = alarm.dateEpochDay?.let(LocalDate::ofEpochDay),
                )
            } else AlarmEditState(loaded = true)
        }
    }

    fun update(transform: (AlarmEditState) -> AlarmEditState) = _state.update(transform)

    fun stepHour(delta: Int) = update { it.copy(hour = (it.hour + delta + 24) % 24) }
    fun stepMinute(delta: Int) = update { it.copy(minute = (it.minute + delta + 60) % 60) }
    fun setMask(mask: Int) = update { it.withMask(mask) }
    fun setDate(date: LocalDate?) = update { it.withDate(date) }
    fun toggleDay(day: DayOfWeek) = update { it.withMask(it.mask xor DaysMask.bitFor(day)) }

    fun save(onSaved: () -> Unit) {
        val s = _state.value
        viewModelScope.launch {
            saveAlarm(s.toAlarm())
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
    var showLabel by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }

    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.let {
                IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            viewModel.update { it.copy(soundUri = uri?.toString()) }
        }
    }

    if (!state.loaded) return

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Volver", modifier = Modifier.size(30.dp))
            }
            Text(
                if (state.isNew) "Crear alarma" else "Editar alarma",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            IconButton(onClick = onClose, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Cerrar", modifier = Modifier.size(30.dp))
            }
        }

        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            IconBadge(Icons.Rounded.Alarm, tint = Orange, background = OrangeSoft, size = 96.dp)
            Text(
                "Empieza el día con energía",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        // Selector de hora: dos columnas grandes con flechas (mantener pulsado para avanzar rápido)
        SoftCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TimeSpinner(value = state.hour, onStep = viewModel::stepHour, unit = "horas")
                Text(
                    ":",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp),
                )
                TimeSpinner(value = state.minute, onStep = viewModel::stepMinute, unit = "minutos")
            }
        }

        Text(
            state.toAlarm().nextRingText(),
            style = MaterialTheme.typography.titleMedium,
            color = Orange,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        SectionTitle("Repetir")
        Text(
            "Selecciona los días",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        DayCircles(mask = state.mask, onToggle = viewModel::toggleDay, textSize = 16)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            PresetChip("Una vez", state.mask == 0, Modifier.weight(1f)) { viewModel.setMask(0) }
            PresetChip("Diaria", state.mask == DaysMask.ALL, Modifier.weight(1f)) { viewModel.setMask(DaysMask.ALL) }
            PresetChip("Lun-Vie", state.mask == DaysMask.WEEKDAYS, Modifier.weight(1f)) { viewModel.setMask(DaysMask.WEEKDAYS) }
            PresetChip("Fin de sem.", state.mask == DaysMask.WEEKENDS, Modifier.weight(1f)) { viewModel.setMask(DaysMask.WEEKENDS) }
        }

        SoftCard(contentPadding = 6.dp) {
            SettingRow(
                icon = Icons.Rounded.Event,
                title = "Fecha",
                value = state.date?.relativeLabel() ?: "Próxima vez",
                onClick = { showDate = true },
            )
        }

        SoftCard(contentPadding = 6.dp) {
            Column {
                SettingRow(
                    icon = Icons.Rounded.Label,
                    title = "Etiqueta",
                    value = state.label.ifBlank { "Sin nombre" },
                    onClick = { showLabel = true },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(horizontal = 14.dp))
                SettingRow(
                    icon = Icons.Rounded.MusicNote,
                    title = "Sonido",
                    value = ringtoneTitle(context, state.soundUri),
                    onClick = { ringtonePicker.launch(ringtonePickerIntent(state.soundUri)) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(horizontal = 14.dp))
                SettingRow(
                    icon = Icons.Rounded.Vibration,
                    title = "Vibración",
                    value = null,
                    onClick = { viewModel.update { it.copy(vibrate = !it.vibrate) } },
                    trailing = {
                        Switch(
                            checked = state.vibrate,
                            onCheckedChange = { v -> viewModel.update { it.copy(vibrate = v) } },
                            colors = appSwitchColors(Orange),
                        )
                    },
                )
            }
        }

        SoftCard {
            Column {
                Text("Volumen", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Slider(
                    value = state.volume,
                    onValueChange = { v -> viewModel.update { it.copy(volume = v) } },
                    valueRange = 0.1f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Orange,
                        activeTrackColor = Orange,
                        inactiveTrackColor = OrangeSoft,
                    ),
                )
            }
        }

        Spacer(Modifier.height(2.dp))
        BigButton(
            text = "Guardar alarma",
            onClick = { viewModel.save(onClose) },
            icon = Icons.Rounded.Done,
            style = ButtonStyle.Orange,
            enabled = NextAlarmCalculator.next(state.toAlarm(), java.time.ZonedDateTime.now()) != null,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!state.isNew) {
            BigButton(
                text = "Eliminar alarma",
                onClick = { viewModel.delete(onClose) },
                icon = Icons.Rounded.Delete,
                style = ButtonStyle.Danger,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showDate) {
        val today = LocalDate.now()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (state.date ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isBefore(today)
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        viewModel.setDate(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    showDate = false
                }) { Text("Aceptar", style = MaterialTheme.typography.titleMedium) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { viewModel.setDate(null); showDate = false }) {
                        Text("Sin fecha", style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(onClick = { showDate = false }) {
                        Text("Cancelar", style = MaterialTheme.typography.titleMedium)
                    }
                }
            },
        ) { DatePicker(state = pickerState) }
    }

    if (showLabel) {
        var text by remember { mutableStateOf(state.label) }
        AlertDialog(
            onDismissRequest = { showLabel = false },
            title = { Text("Nombre de la alarma") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(40) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    textStyle = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.update { it.copy(label = text.trim()) }
                    showLabel = false
                }) { Text("Aceptar", style = MaterialTheme.typography.titleMedium) }
            },
            dismissButton = {
                TextButton(onClick = { showLabel = false }) { Text("Cancelar", style = MaterialTheme.typography.titleMedium) }
            },
        )
    }
}

@Composable
private fun TimeSpinner(value: Int, onStep: (Int) -> Unit, unit: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RepeatChevron(Icons.Rounded.KeyboardArrowUp, "Más $unit") { onStep(1) }
        Box(
            Modifier
                .size(width = 112.dp, height = 96.dp)
                .shadow(4.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "%02d".format(value),
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 56.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        RepeatChevron(Icons.Rounded.KeyboardArrowDown, "Menos $unit") { onStep(-1) }
    }
}

/** Flecha grande: un toque avanza un paso; mantenida, repite cada pocos milisegundos. */
@Composable
private fun RepeatChevron(icon: ImageVector, description: String, onStep: () -> Unit) {
    val scope = rememberCoroutineScope()
    val currentStep by rememberUpdatedState(onStep)
    Box(
        Modifier
            .size(60.dp)
            .clip(CircleShape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        currentStep()
                        val job = scope.launch {
                            delay(450)
                            while (true) {
                                currentStep()
                                delay(90)
                            }
                        }
                        tryAwaitRelease()
                        job.cancel()
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = Orange, modifier = Modifier.size(36.dp))
    }
}

@Composable
private fun PresetChip(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) OrangeSoft else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) Orange else MaterialTheme.colorScheme.outline),
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = if (selected) Orange else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    value: String?,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .heightIn(min = 68.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon, tint = Blue, background = BlueSoft, size = 44.dp)
        Spacer(Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(
                value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
            )
        }
        if (trailing != null) trailing()
        else Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
