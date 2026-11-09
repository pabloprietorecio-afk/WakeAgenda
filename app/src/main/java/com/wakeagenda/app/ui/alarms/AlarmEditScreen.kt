package com.wakeagenda.app.ui.alarms

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollIndicator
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
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.wakeagenda.app.ui.components.DictationButton
import com.wakeagenda.app.ui.components.selectAllOnDoubleTap
import com.wakeagenda.app.ui.components.appendDictated
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.wakeagenda.app.ads.AdsViewModel
import com.wakeagenda.app.ui.premium.findActivity
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.alarm.AlarmSoundPlayer
import com.wakeagenda.app.alarm.NextAlarmCalculator
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.model.DaysMask
import com.wakeagenda.app.domain.model.RepeatMode
import com.wakeagenda.app.domain.model.EventRepeat
import com.wakeagenda.app.domain.model.Recurrence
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import com.wakeagenda.app.ui.util.DragSteps
import com.wakeagenda.app.ui.util.relativeLabel
import kotlin.math.abs
import android.os.VibrationEffect
import android.os.VibratorManager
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
    val gradualVolume: Boolean = true,
    val repeatUnit: EventRepeat = EventRepeat.NONE,
    val repeatEvery: Int = 1,
    val repeatUntil: LocalDate? = null,
) {
    val isNew: Boolean get() = id == 0L

    /** Alarma «cada N días/semanas/meses/años» en vez de por días de la semana. */
    val periodic: Boolean get() = repeatMode == RepeatMode.EVERY

    /** Elige la frecuencia: [EventRepeat.NONE] vuelve a los días de la semana; el resto, repetición cada N. */
    fun withUnit(unit: EventRepeat): AlarmEditState =
        if (unit == EventRepeat.NONE) copy(repeatUnit = EventRepeat.NONE, repeatMode = if (periodic) RepeatMode.ONCE else repeatMode, customDays = 0)
        else copy(repeatUnit = unit, repeatMode = RepeatMode.EVERY, customDays = 0)

    /** Días activos según el modo de repetición actual. */
    val mask: Int
        get() = when (repeatMode) {
            RepeatMode.ONCE -> 0
            RepeatMode.DAILY -> DaysMask.ALL
            RepeatMode.WEEKDAYS -> DaysMask.WEEKDAYS
            RepeatMode.WEEKENDS -> DaysMask.WEEKENDS
            RepeatMode.CUSTOM -> customDays
            RepeatMode.EVERY -> 0
        }

    /** Al elegir días repetidos se descarta la fecha concreta; tr("Una vez", "Once", "Une fois", "Einmalig", "Una volta") la conserva. */
    fun withMask(m: Int): AlarmEditState = when (m) {
        0 -> copy(repeatMode = RepeatMode.ONCE, customDays = 0, repeatUnit = EventRepeat.NONE)
        DaysMask.ALL -> copy(repeatMode = RepeatMode.DAILY, customDays = m, date = null, repeatUnit = EventRepeat.NONE)
        DaysMask.WEEKDAYS -> copy(repeatMode = RepeatMode.WEEKDAYS, customDays = m, date = null, repeatUnit = EventRepeat.NONE)
        DaysMask.WEEKENDS -> copy(repeatMode = RepeatMode.WEEKENDS, customDays = m, date = null, repeatUnit = EventRepeat.NONE)
        else -> copy(repeatMode = RepeatMode.CUSTOM, customDays = m, date = null, repeatUnit = EventRepeat.NONE)
    }

    fun withDate(d: LocalDate?): AlarmEditState =
        if (periodic) copy(date = d)
        else copy(date = d, repeatMode = if (d != null) RepeatMode.ONCE else repeatMode, customDays = if (d != null) 0 else customDays)

    fun toAlarm(enabled: Boolean = true) = Alarm(
        id = id, hour = hour, minute = minute, label = label.trim(), soundUri = soundUri,
        volume = volume, vibrate = vibrate, repeatMode = repeatMode, customDaysMask = customDays,
        enabled = enabled,
        dateEpochDay = when (repeatMode) {
            RepeatMode.ONCE -> date?.toEpochDay()
            RepeatMode.EVERY -> (date ?: LocalDate.now()).toEpochDay()
            else -> null
        },
        gradualVolume = gradualVolume,
        repeatUnit = if (periodic) repeatUnit else EventRepeat.NONE,
        repeatEvery = repeatEvery.coerceIn(1, Recurrence.MAX_EVERY),
        repeatUntilEpochDay = if (periodic) repeatUntil?.toEpochDay() else null,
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
                    gradualVolume = alarm.gradualVolume,
                    repeatUnit = alarm.repeatUnit, repeatEvery = alarm.repeatEvery,
                    repeatUntil = alarm.repeatUntilEpochDay?.let(LocalDate::ofEpochDay),
                )
            } else AlarmEditState(loaded = true)
        }
    }

    fun update(transform: (AlarmEditState) -> AlarmEditState) = _state.update(transform)

    fun stepHour(delta: Int) = update { it.copy(hour = (it.hour + delta + 24) % 24) }
    fun stepMinute(delta: Int) = update { it.copy(minute = (it.minute + delta + 60) % 60) }
    fun setTime(hour: Int, minute: Int) = update { it.copy(hour = hour, minute = minute) }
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
    val adsViewModel: AdsViewModel = hiltViewModel()
    val activity = context.findActivity()
    var showLabel by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }
    var showUntil by remember { mutableStateOf(false) }
    var showRepeatMenu by remember { mutableStateOf(false) }
    var showTimeInput by remember { mutableStateOf(false) }

    // «Prueba ahora»: suena unos segundos con los ajustes actuales y se para sola.
    val scope = rememberCoroutineScope()
    val previewPlayer = remember { AlarmSoundPlayer(context.applicationContext, scope) }
    var previewing by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { previewPlayer.stop() } }
    LaunchedEffect(previewing) {
        if (previewing) {
            delay(PREVIEW_MILLIS)
            previewPlayer.stop()
            previewing = false
        }
    }

    val ringtonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.let {
                IntentCompat.getParcelableExtra(it, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            }
            viewModel.update { it.copy(soundUri = uri?.toString()) }
            previewPlayer.stop()
            previewing = false
        }
    }

    if (!state.loaded) return

    // Mientras el dedo está sobre el selector de hora la pantalla no se desplaza: deslizar para cambiar la hora (o
    // empezar el gesto en una flecha o en el hueco entre las cifras) no debe arrastrar la pantalla hacia abajo.
    val pageScroll = rememberScrollState()
    var adjustingTime by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .scrollIndicator(pageScroll)
            .verticalScroll(pageScroll, enabled = !adjustingTime)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose, modifier = Modifier.size(52.dp)) {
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
                    "Crear alarma",
                    "Create alarm",
                    "Créer une alarme",
                    "Wecker erstellen",
                    "Crea sveglia",
                    "アラームを作成",
                ) else tr(
                    "Editar alarma",
                    "Edit alarm",
                    "Modifier l’alarme",
                    "Wecker bearbeiten",
                    "Modifica sveglia",
                    "アラームを編集",
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            IconButton(onClick = onClose, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = tr(
                    "Cerrar",
                    "Close",
                    "Fermer",
                    "Schließen",
                    "Chiudi",
                    "閉じる",
                ), modifier = Modifier.size(30.dp))
            }
        }

        // Selector de hora: dos columnas grandes con flechas (mantener pulsado para avanzar rápido)
        SoftCard(
            Modifier.pointerInput(Unit) {
                // Solo observa (no consume): marca si hay algún dedo sobre el selector.
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        adjustingTime = event.changes.any { it.pressed }
                    }
                }
            },
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                // El reloj de alarma, muy tenue, de fondo detrás de las cifras.
                Icon(
                    Icons.Rounded.Alarm,
                    contentDescription = null,
                    tint = Orange.copy(alpha = 0.10f),
                    modifier = Modifier.size(230.dp),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimeSpinner(value = state.hour, onStep = viewModel::stepHour, unit = tr(
                        "horas",
                        "hours",
                        "heures",
                        "Stunden",
                        "ore",
                        "時間",
                    ), onTap = { showTimeInput = true }, swipeStepDp = 28.dp)
                    Text(
                        ":",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                    TimeSpinner(value = state.minute, onStep = viewModel::stepMinute, unit = tr(
                        "minutos",
                        "minutes",
                        "minutes",
                        "Minuten",
                        "minuti",
                        "分",
                    ), onTap = { showTimeInput = true }, swipeStepDp = 12.dp)
                }
            }
        }

        Text(
            tr(
                "Desliza sobre los números para cambiar la hora, o tócalos para escribirla",
                "Swipe over the numbers to change the time, or tap them to type it",
                "Fais glisser le doigt sur les chiffres pour changer l’heure, ou touche-les pour la saisir",
                "Wische über die Zahlen, um die Zeit zu ändern, oder tippe darauf, um sie einzugeben",
                "Scorri sui numeri per cambiare l’ora, oppure toccali per scriverla",
                "数字をスワイプして時刻を変更するか、タップして入力してください",
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            state.toAlarm().nextRingText(),
            style = MaterialTheme.typography.titleMedium,
            color = Orange,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        SectionTitle(tr("Repetir", "Repeat", "Répéter", "Wiederholen", "Ripeti", "繰り返し"))
        Box(Modifier.fillMaxWidth()) {
            BigButton(
                text = if (state.periodic) Recurrence.everyLabel(state.repeatUnit, state.repeatEvery) else tr(
                    "Días de la semana",
                    "Days of the week",
                    "Jours de la semaine",
                    "Wochentage",
                    "Giorni della settimana",
                    "曜日",
                ),
                onClick = { showRepeatMenu = true },
                icon = Icons.Rounded.Repeat,
                style = ButtonStyle.Soft,
                modifier = Modifier.fillMaxWidth(),
                dropdown = true,
            )
            DropdownMenu(expanded = showRepeatMenu, onDismissRequest = { showRepeatMenu = false }) {
                DropdownMenuItem(
                    text = { Text(tr(
                        "Días de la semana",
                        "Days of the week",
                        "Jours de la semaine",
                        "Wochentage",
                        "Giorni della settimana",
                        "曜日",
                    ), style = MaterialTheme.typography.titleMedium) },
                    onClick = { showRepeatMenu = false; viewModel.update { it.withUnit(EventRepeat.NONE) } },
                    modifier = Modifier.heightIn(min = 52.dp),
                )
                EventRepeat.entries.filter { it != EventRepeat.NONE }.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.label, style = MaterialTheme.typography.titleMedium) },
                        onClick = { showRepeatMenu = false; viewModel.update { it.withUnit(option) } },
                        modifier = Modifier.heightIn(min = 52.dp),
                    )
                }
            }
        }
        if (state.periodic) {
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
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                BigButton(
                    text = "+",
                    onClick = { viewModel.update { it.copy(repeatEvery = (it.repeatEvery + 1).coerceAtMost(Recurrence.MAX_EVERY)) } },
                    style = ButtonStyle.Soft,
                    enabled = state.repeatEvery < Recurrence.MAX_EVERY,
                    modifier = Modifier.weight(1f),
                )
            }
            Recurrence.describe(state.repeatUnit, state.repeatEvery, state.date ?: LocalDate.now(), state.repeatUntil?.toEpochDay())?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BigButton(
                text = state.repeatUntil?.let { tr(
                    "Hasta el ",
                    "Until ",
                    "Jusqu’au ",
                    "Bis ",
                    "Fino al ",
                    "終了日：",
                ) + it.relativeLabel() } ?: tr(
                    "Sin fecha de fin",
                    "No end date",
                    "Sans date de fin",
                    "Kein Enddatum",
                    "Senza data di fine",
                    "終了日なし",
                ),
                onClick = { showUntil = true },
                icon = Icons.Rounded.Event,
                style = ButtonStyle.Soft,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.repeatUntil != null) {
                TextButton(onClick = { viewModel.update { it.copy(repeatUntil = null) } }) {
                    Text(tr("Quitar fecha de fin", "Remove end date", "Supprimer la date de fin", "Enddatum entfernen", "Rimuovi la data di fine", "終了日を削除"))
                }
            }
        } else {
            Text(
                tr("Selecciona los días", "Select the days", "Sélectionne les jours", "Wähle die Tage", "Seleziona i giorni", "曜日を選択"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DayCircles(mask = state.mask, onToggle = viewModel::toggleDay, textSize = 16)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PresetChip(tr("Una vez", "Once", "Une fois", "Einmalig", "Una volta", "1 回のみ"), state.mask == 0, Modifier.weight(1f)) { viewModel.setMask(0) }
                PresetChip(tr(
                    "Diaria",
                    "Daily",
                    "Quotidienne",
                    "Täglich",
                    "Giornaliera",
                    "毎日",
                ), state.mask == DaysMask.ALL, Modifier.weight(1f)) { viewModel.setMask(DaysMask.ALL) }
                PresetChip(tr(
                    "Lun-Vie",
                    "Mon-Fri",
                    "Lun-Ven",
                    "Mo–Fr",
                    "Lun-Ven",
                    "月〜金",
                ), state.mask == DaysMask.WEEKDAYS, Modifier.weight(1f)) { viewModel.setMask(DaysMask.WEEKDAYS) }
                PresetChip(tr(
                    "Fin de sem.",
                    "Weekends",
                    "Week-ends",
                    "Wochenende",
                    "Weekend",
                    "週末",
                ), state.mask == DaysMask.WEEKENDS, Modifier.weight(1f)) { viewModel.setMask(DaysMask.WEEKENDS) }
            }
        }

        SoftCard(contentPadding = 6.dp) {
            SettingRow(
                icon = Icons.Rounded.Event,
                title = if (state.periodic) tr("Empieza el", "Starts on", "Commence le", "Beginnt am", "Inizia il", "開始日") else tr("Fecha", "Date", "Date", "Datum", "Data", "日付"),
                value = state.date?.relativeLabel() ?: if (state.periodic) tr(
                    "Hoy",
                    "Today",
                    "Aujourd’hui",
                    "Heute",
                    "Oggi",
                    "今日",
                ) else tr(
                    "Próxima vez",
                    "Next time",
                    "Prochaine fois",
                    "Nächstes Mal",
                    "Prossima volta",
                    "次回",
                ),
                onClick = { showDate = true },
            )
        }

        SoftCard(contentPadding = 6.dp) {
            Column {
                SettingRow(
                    icon = Icons.Rounded.Label,
                    title = tr("Etiqueta", "Label", "Étiquette", "Bezeichnung", "Etichetta", "ラベル"),
                    value = state.label.ifBlank { tr("Sin nombre", "No name", "Sans nom", "Kein Name", "Senza nome", "名前なし") },
                    onClick = { showLabel = true },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(horizontal = 14.dp))
                SettingRow(
                    icon = Icons.Rounded.MusicNote,
                    title = tr("Sonido", "Sound", "Son", "Ton", "Suono", "サウンド"),
                    value = ringtoneTitle(context, state.soundUri),
                    onClick = { ringtonePicker.launch(ringtonePickerIntent(state.soundUri)) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(horizontal = 14.dp))
                SettingRow(
                    icon = Icons.Rounded.Vibration,
                    title = tr("Vibración", "Vibration", "Vibration", "Vibration", "Vibrazione", "バイブレーション"),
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
                Text(tr(
                    "Volumen",
                    "Volume",
                    "Volume",
                    "Lautstärke",
                    "Volume",
                    "音量",
                ), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Slider(
                    value = state.volume,
                    onValueChange = { v ->
                        viewModel.update { it.copy(volume = v) }
                        previewPlayer.setTargetVolume(v)
                    },
                    valueRange = 0.1f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Orange,
                        activeTrackColor = Orange,
                        inactiveTrackColor = OrangeSoft,
                    ),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(vertical = 4.dp))
                SettingRow(
                    icon = Icons.Rounded.VolumeUp,
                    title = tr(
                        "Subir volumen poco a poco",
                        "Raise volume gradually",
                        "Augmenter le volume progressivement",
                        "Lautstärke allmählich erhöhen",
                        "Aumenta il volume gradualmente",
                        "だんだん音量を上げる",
                    ),
                    value = null,
                    onClick = { viewModel.update { it.copy(gradualVolume = !it.gradualVolume) } },
                    trailing = {
                        Switch(
                            checked = state.gradualVolume,
                            onCheckedChange = { v -> viewModel.update { it.copy(gradualVolume = v) } },
                            colors = appSwitchColors(Orange),
                        )
                    },
                )
                Spacer(Modifier.height(8.dp))
                BigButton(
                    text = if (previewing) tr(
                        "Parar prueba",
                        "Stop test",
                        "Arrêter le test",
                        "Test beenden",
                        "Interrompi la prova",
                        "テストを停止",
                    ) else tr(
                        "Prueba ahora",
                        "Test now",
                        "Tester maintenant",
                        "Jetzt testen",
                        "Prova ora",
                        "今すぐテスト",
                    ),
                    onClick = {
                        if (previewing) {
                            previewPlayer.stop()
                            previewing = false
                        } else {
                            val sound = state.soundUri?.let(Uri::parse)
                            val ramp = if (state.gradualVolume) AlarmSoundPlayer.PREVIEW_RAMP_MILLIS else 0L
                            previewPlayer.start(sound, state.volume, ramp)
                            if (state.vibrate) vibrateOnce(context)
                            previewing = true
                        }
                    },
                    icon = if (previewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    style = if (previewing) ButtonStyle.Danger else ButtonStyle.Blue,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    tr(
                        "Suena unos segundos. Si no oyes nada, sube el volumen de alarmas del móvil. En la alarma real el volumen sube en 30 s.",
                        "Plays for a few seconds. If you hear nothing, turn up your phone's alarm volume. In the real alarm, the volume rises over 30 s.",
                        "Le son joue quelques secondes. Si tu n’entends rien, monte le volume des alarmes du téléphone. Pour la vraie alarme, le volume augmente en 30 s.",
                        "Spielt einige Sekunden. Wenn du nichts hörst, stelle die Wecker-Lautstärke deines Handys höher. Beim echten Wecker steigt die Lautstärke über 30 s an.",
                        "Suona per qualche secondo. Se non senti nulla, alza il volume delle sveglie del telefono. Nella sveglia vera il volume sale in 30 s.",
                        "数秒間鳴ります。何も聞こえない場合は、スマホのアラーム音量を上げてください。実際のアラームでは 30 秒かけて音量が上がります。",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        Spacer(Modifier.height(2.dp))
        BigButton(
            text = tr("Guardar alarma", "Save alarm", "Enregistrer l’alarme", "Wecker speichern", "Salva sveglia", "アラームを保存"),
            onClick = { viewModel.save { onClose(); activity?.let(adsViewModel::onItemSaved) } },
            icon = Icons.Rounded.Done,
            style = ButtonStyle.Orange,
            enabled = NextAlarmCalculator.next(state.toAlarm(), java.time.ZonedDateTime.now()) != null,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!state.isNew) {
            BigButton(
                text = tr("Eliminar alarma", "Delete alarm", "Supprimer l’alarme", "Wecker löschen", "Elimina sveglia", "アラームを削除"),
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
                }) { Text(tr("Aceptar", "OK", "OK", "OK", "OK", "OK"), style = MaterialTheme.typography.titleMedium) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { viewModel.setDate(null); showDate = false }) {
                        Text(tr("Sin fecha", "No date", "Sans date", "Kein Datum", "Senza data", "日付なし"), style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(onClick = { showDate = false }) {
                        Text(tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"), style = MaterialTheme.typography.titleMedium)
                    }
                }
            },
        ) { DatePicker(state = pickerState) }
    }

    if (showUntil) {
        val start = state.date ?: LocalDate.now()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = (state.repeatUntil ?: start.plusMonths(1)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                    !Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate().isBefore(start)
            },
        )
        DatePickerDialog(
            onDismissRequest = { showUntil = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        viewModel.update { it.copy(repeatUntil = picked) }
                    }
                    showUntil = false
                }) { Text(tr("Aceptar", "OK", "OK", "OK", "OK", "OK"), style = MaterialTheme.typography.titleMedium) }
            },
            dismissButton = {
                TextButton(onClick = { showUntil = false }) { Text(tr(
                    "Cancelar",
                    "Cancel",
                    "Annuler",
                    "Abbrechen",
                    "Annulla",
                    "キャンセル",
                ), style = MaterialTheme.typography.titleMedium) }
            },
        ) { DatePicker(state = pickerState) }
    }

    if (showTimeInput) {
        // Al pasar de la hora a los minutos el teclado reajusta la pantalla y la desplazaba hacia abajo: mientras el
        // diálogo está abierto se mantiene la posición que tenía al abrirlo (detrás no se puede desplazar a mano).
        LaunchedEffect(Unit) {
            val locked = pageScroll.value
            snapshotFlow { pageScroll.value }.collect { if (it != locked) pageScroll.scrollTo(locked) }
        }
        TimeInputDialog(
            hour = state.hour,
            minute = state.minute,
            onDismiss = { showTimeInput = false },
            onConfirm = { h, m ->
                viewModel.setTime(h, m)
                showTimeInput = false
            },
        )
    }

    if (showLabel) {
        var text by remember { mutableStateOf(state.label) }
        val labelField = com.wakeagenda.app.ui.components.rememberFieldValue(text)
        // Lo que había antes de pulsar el micro, para devolverlo si el dictado se cancela.
        var beforeDictation by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showLabel = false },
            title = { Text(tr("Nombre de la alarma", "Alarm name", "Nom de l’alarme", "Name des Weckers", "Nome della sveglia", "アラームの名前")) },
            text = {
                OutlinedTextField(
                    value = labelField.value,
                    onValueChange = { v ->
                        val cut = if (v.text.length > 40) v.copy(text = v.text.take(40), selection = androidx.compose.ui.text.TextRange(40)) else v
                        labelField.value = cut
                        text = cut.text
                    },
                    // Al pulsar el micro se borra lo escrito: lo dictado lo sustituye.
                    trailingIcon = {
                        DictationButton(
                            onStart = { beforeDictation = text; text = "" },
                            onResult = { spoken -> beforeDictation = null; text = com.wakeagenda.app.ui.components.dictatedText(spoken).take(40) },
                            onCancel = { beforeDictation?.let { text = it }; beforeDictation = null },
                        )
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.selectAllOnDoubleTap(labelField),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.update { it.copy(label = text.trim()) }
                    showLabel = false
                }) { Text(tr("Aceptar", "OK", "OK", "OK", "OK", "OK"), style = MaterialTheme.typography.titleMedium) }
            },
            dismissButton = {
                TextButton(onClick = { showLabel = false }) { Text(tr(
                    "Cancelar",
                    "Cancel",
                    "Annuler",
                    "Abbrechen",
                    "Annulla",
                    "キャンセル",
                ), style = MaterialTheme.typography.titleMedium) }
            },
        )
    }
}

private const val PREVIEW_MILLIS = 10_000L

private fun vibrateOnce(context: Context) {
    runCatching {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
            .vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}

/** Ventana para escribir la hora con el teclado numérico: dos campos grandes, hora y minutos. */
@Composable
private fun TimeInputDialog(
    hour: Int,
    minute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
) {
    var h by remember { mutableStateOf(TextFieldValue("%02d".format(hour), TextRange(0, 2))) }
    var m by remember { mutableStateOf(TextFieldValue("%02d".format(minute))) }
    val parsed = parseTimeInput(h.text, m.text)
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val fieldStyle = MaterialTheme.typography.displayMedium.copy(fontSize = 40.sp, textAlign = TextAlign.Center)
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Escribe la hora", "Type the time", "Saisis l’heure", "Gib die Uhrzeit ein", "Scrivi l’ora", "時刻を入力")) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    OutlinedTextField(
                        value = h,
                        onValueChange = { v ->
                            val next = keepAllSelected(h, v)
                            val typed = next.text != h.text
                            h = next
                            // Solo salta a los minutos al escribir la segunda cifra, no al tocar el campo.
                            if (typed && next.text.length == 2) focusManager.moveFocus(FocusDirection.Next)
                        },
                        singleLine = true,
                        textStyle = fieldStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.width(104.dp).focusRequester(focusRequester),
                    )
                    Text(
                        ":",
                        style = MaterialTheme.typography.displayMedium,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    OutlinedTextField(
                        value = m,
                        onValueChange = { v -> m = keepAllSelected(m, v) },
                        singleLine = true,
                        textStyle = fieldStyle,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { parsed?.let { onConfirm(it.first, it.second) } }),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .width(104.dp)
                            .onFocusChanged { if (it.isFocused) m = m.copy(selection = TextRange(0, m.text.length)) },
                    )
                }
                if (parsed == null) {
                    Text(
                        tr(
                            "La hora va de 00:00 a 23:59",
                            "Time goes from 00:00 to 23:59",
                            "L’heure va de 00:00 à 23:59",
                            "Die Uhrzeit reicht von 00:00 bis 23:59",
                            "L’ora va da 00:00 a 23:59",
                            "時刻は 00:00 から 23:59 まで",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { parsed?.let { onConfirm(it.first, it.second) } }, enabled = parsed != null) {
                Text(tr("Aceptar", "OK", "OK", "OK", "OK", "OK"), style = MaterialTheme.typography.titleMedium)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr(
                "Cancelar",
                "Cancel",
                "Annuler",
                "Abbrechen",
                "Annulla",
                "キャンセル",
            ), style = MaterialTheme.typography.titleMedium) }
        },
    )
}

/**
 * Valor nuevo de un campo de 2 cifras. Si el texto no cambia (el usuario solo tocó el campo y el cursor se colocó
 * donde tocó), se vuelve a seleccionar todo para que lo siguiente que escriba lo sustituya, igual que en las horas.
 */
private fun keepAllSelected(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    val digits = new.text.filter(Char::isDigit).take(2)
    return if (digits == old.text && new.selection.collapsed) {
        new.copy(text = digits, selection = TextRange(0, digits.length))
    } else {
        new.copy(text = digits)
    }
}

/**
 * Selector de una cifra de la hora. Además de las flechas y de tocar para escribir, se puede deslizar el dedo
 * sobre el número como en una rueda: hacia arriba sube y hacia abajo baja; cada [swipeStepDp] de recorrido es un paso.
 */
@Composable
private fun TimeSpinner(value: Int, onStep: (Int) -> Unit, unit: String, onTap: () -> Unit, swipeStepDp: Dp) {
    val currentStep by rememberUpdatedState(onStep)
    val haptics = LocalHapticFeedback.current
    val stepPx = with(LocalDensity.current) { swipeStepDp.toPx() }
    val dragSteps = remember(stepPx) { DragSteps(stepPx) }
    val dragState = rememberDraggableState { deltaY ->
        val steps = dragSteps.consume(deltaY)
        if (steps != 0) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            // Un paso cada vez: así la hora y los minutos dan la vuelta correctamente (23 → 00, 59 → 00).
            repeat(abs(steps)) { currentStep(if (steps > 0) 1 else -1) }
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RepeatChevron(Icons.Rounded.KeyboardArrowUp, tr("Más $unit", "More $unit", "Plus de $unit", "Mehr $unit", "Più $unit", "${unit}を増やす")) { onStep(1) }
        Box(
            Modifier
                .size(width = 112.dp, height = 96.dp)
                .shadow(4.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClickLabel = tr("Escribir $unit", "Type $unit", "Saisir $unit", "$unit eingeben", "Scrivi $unit", "${unit}を入力"), onClick = onTap)
                .draggable(
                    state = dragState,
                    orientation = Orientation.Vertical,
                    onDragStarted = { dragSteps.reset() },
                    onDragStopped = { dragSteps.reset() },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "%02d".format(value),
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 56.sp),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        RepeatChevron(Icons.Rounded.KeyboardArrowDown, tr(
            "Menos $unit",
            "Fewer $unit",
            "Moins de $unit",
            "Weniger $unit",
            "Meno $unit",
            "${unit}を減らす",
        )) { onStep(-1) }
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
        .getOrNull() ?: tr("Tono por defecto", "Default tone", "Sonnerie par défaut", "Standardton", "Suoneria predefinita", "標準の着信音")
}
