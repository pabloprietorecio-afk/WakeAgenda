package com.wakeagenda.app.ui.alarms

import com.wakeagenda.app.i18n.tr
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import com.wakeagenda.app.ui.components.scrollIndicator
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.automirrored.rounded.Undo
import com.wakeagenda.app.ui.components.QuickActionIcon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.domain.model.Alarm
import com.wakeagenda.app.domain.repository.AlarmRepository
import com.wakeagenda.app.alarm.QuickTime
import com.wakeagenda.app.alarm.TimerManager
import com.wakeagenda.app.domain.usecase.DeleteAlarmUseCase
import com.wakeagenda.app.domain.usecase.SaveAlarmUseCase
import com.wakeagenda.app.domain.usecase.SetAlarmEnabledUseCase
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.DayCircles
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.ScreenHeader
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.appSwitchColors
import com.wakeagenda.app.ui.theme.ErrorRed
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AlarmListViewModel @Inject constructor(
    repository: AlarmRepository,
    private val setEnabled: SetAlarmEnabledUseCase,
    private val deleteAlarm: DeleteAlarmUseCase,
    private val saveAlarm: SaveAlarmUseCase,
    private val timer: TimerManager,
) : ViewModel() {

    /** Todos los temporizadores (en marcha y pausados) para la lista. */
    val timers: StateFlow<List<com.wakeagenda.app.alarm.RunningTimer>> = timer.countdowns

    fun startTimer(minutes: Int) = timer.start(minutes)
    fun pauseTimer(id: Long) = timer.pause(id)
    fun resumeTimer(id: Long) = timer.resume(id)
    fun removeTimer(id: Long) = timer.remove(id)

    /** Alarma rápida: guarda una alarma de una sola vez que suena dentro de [minutes] y devuelve el aviso «Sonará en…». */
    fun quickAlarm(minutes: Int, label: String, onSaved: (Alarm) -> Unit) {
        val at = QuickTime.alarmTime(java.time.ZonedDateTime.now(), minutes)
        val alarm = Alarm(
            hour = at.hour, minute = at.minute, label = label,
            repeatMode = com.wakeagenda.app.domain.model.RepeatMode.ONCE,
            dateEpochDay = at.toLocalDate().toEpochDay(),
        )
        viewModelScope.launch {
            val id = saveAlarm(alarm)
            onSaved(alarm.copy(id = id))
        }
    }

    val alarms: StateFlow<List<Alarm>> = repository.observeAlarms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _selected = MutableStateFlow<Set<Long>>(emptySet())

    /** Alarmas marcadas con la pulsación larga; vacío = modo normal. Solo cuenta las que siguen existiendo. */
    val selected: StateFlow<Set<Long>> = combine(alarms, _selected) { list, sel ->
        val existing = list.map { it.id }.toSet()
        sel.filter { it in existing }.toSet()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun toggle(alarm: Alarm, enabled: Boolean) {
        viewModelScope.launch { setEnabled(alarm, enabled) }
    }

    fun toggleSelection(id: Long) = _selected.update { if (id in it) it - id else it + id }
    fun selectAll() = _selected.update { alarms.value.map { a -> a.id }.toSet() }
    fun clearSelection() = _selected.update { emptySet() }

    fun deleteSelected() {
        val ids = selected.value
        viewModelScope.launch {
            ids.forEach { deleteAlarm(it) }
            _selected.update { emptySet() }
        }
    }
}

@Composable
fun AlarmListScreen(
    onEdit: (Long) -> Unit,
    viewModel: AlarmListViewModel = hiltViewModel(),
) {
    val alarms by viewModel.alarms.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val selecting = selected.isNotEmpty()
    val haptic = LocalHapticFeedback.current
    var confirmDelete by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<QuickMode?>(null) }
    val timers by viewModel.timers.collectAsStateWithLifecycle()
    // Aviso temporal «Sonará en…» al activar una alarma desde el interruptor.
    var ringToast by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var lastToastText by remember { mutableStateOf("") }
    LaunchedEffect(ringToast?.first) {
        if (ringToast != null) {
            kotlinx.coroutines.delay(5_000)
            ringToast = null
        }
    }

    // Con alarmas marcadas, «atrás» sale de la selección en vez de cerrar la pantalla.
    BackHandler(enabled = selecting) { viewModel.clearSelection() }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        if (selecting) {
            SelectionHeader(
                count = selected.size,
                allSelected = selected.size == alarms.size,
                onSelectAll = viewModel::selectAll,
                onCancel = viewModel::clearSelection,
            )
        } else {
            ScreenHeader(
                tr("Alarmas", "Alarms", "Alarmes", "Wecker", "Sveglie", "アラーム"),
                if (alarms.size >= 2) tr(
                    "Mantén pulsada una alarma para seleccionar varias",
                    "Press and hold an alarm to select several",
                    "Appuie longuement sur une alarme pour en sélectionner plusieurs",
                    "Halte einen Wecker gedrückt, um mehrere auszuwählen",
                    "Tieni premuta una sveglia per selezionarne diverse",
                    "アラームを長押しすると複数選択できます",
                ) else tr(
                    "Tus despertadores, siempre a tiempo",
                    "Your alarms, always on time",
                    "Tes alarmes, toujours à l’heure",
                    "Deine Wecker, immer pünktlich",
                    "Le tue sveglie, sempre puntuali",
                    "あなたのアラーム、いつも時間どおり",
                ),
            )
            FullScreenIntentBanner()
            OverlayBanner()
        }

        if (alarms.isEmpty()) {
            EmptyAlarms(Modifier.weight(1f))
        } else {
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).scrollIndicator(listState),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(alarms, key = { it.id }) { alarm ->
                    val isSelected = alarm.id in selected
                    AlarmCard(
                        alarm = alarm,
                        selecting = selecting,
                        selected = isSelected,
                        onClick = { if (selecting) viewModel.toggleSelection(alarm.id) else onEdit(alarm.id) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.toggleSelection(alarm.id)
                        },
                        onToggle = { on ->
                            viewModel.toggle(alarm, on)
                            if (on) {
                                lastToastText = alarm.copy(enabled = true).nextRingText()
                                ringToast = ((ringToast?.first ?: 0) + 1) to lastToastText
                            } else {
                                ringToast = null
                            }
                        },
                    )
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }

        if (selecting) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
            ) {
                BigButton(
                    text = tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"),
                    onClick = viewModel::clearSelection,
                    icon = Icons.Rounded.Close,
                    style = ButtonStyle.Soft,
                    modifier = Modifier.weight(1f),
                )
                BigButton(
                    text = tr(
                        "Eliminar (${selected.size})",
                        "Delete (${selected.size})",
                        "Supprimer (${selected.size})",
                        "Löschen (${selected.size})",
                        "Elimina (${selected.size})",
                        "削除（${selected.size}）",
                    ),
                    onClick = { confirmDelete = true },
                    icon = Icons.Rounded.Delete,
                    style = ButtonStyle.Danger,
                    modifier = Modifier.weight(1.3f),
                )
            }
        } else {
            TimerListCard(timers, onPause = viewModel::pauseTimer, onResume = viewModel::resumeTimer, onRemove = viewModel::removeTimer)
            // Nueva alarma, alarma rápida y temporizador: los mismos iconos que en Inicio.
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp),
            ) {
                QuickActionIcon(
                    Icons.Rounded.Alarm, Icons.Rounded.Add,
                    tr("Nueva alarma", "New alarm", "Nouvelle alarme", "Neuer Wecker", "Nuova sveglia", "新しいアラーム"),
                    Modifier.weight(1f).height(68.dp),
                    onClick = { onEdit(-1L) },
                )
                QuickActionIcon(
                    Icons.Rounded.Alarm, Icons.Rounded.Bolt,
                    tr("Alarma rápida", "Quick alarm", "Alarme rapide", "Schnellwecker", "Sveglia rapida", "クイックアラーム"),
                    Modifier.weight(1f).height(68.dp),
                    onClick = { sheet = QuickMode.ALARM },
                )
                QuickActionIcon(
                    Icons.Rounded.Timer, Icons.AutoMirrored.Rounded.Undo,
                    tr("Temporizador", "Timer", "Minuteur", "Timer", "Timer", "タイマー"),
                    Modifier.weight(1f).height(68.dp),
                    onClick = { sheet = QuickMode.TIMER },
                )
            }
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = ringToast != null,
        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 2 },
        exit = androidx.compose.animation.fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 120.dp, start = 24.dp, end = 24.dp),
    ) {
        Text(
            ringToast?.second ?: lastToastText,
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xCC1B2440))
                .padding(horizontal = 22.dp, vertical = 14.dp),
        )
    }
    }

    sheet?.let { mode ->
        QuickSheet(
            mode = mode,
            onDismiss = { sheet = null },
            onStart = { minutes ->
                sheet = null
                if (mode == QuickMode.ALARM) {
                    viewModel.quickAlarm(minutes, tr("Alarma rápida", "Quick alarm", "Alarme rapide", "Schnellwecker", "Sveglia rapida", "クイックアラーム")) { saved ->
                        lastToastText = saved.nextRingText()
                        ringToast = ((ringToast?.first ?: 0) + 1) to lastToastText
                    }
                } else {
                    viewModel.startTimer(minutes)
                    lastToastText = tr("Temporizador en marcha: ${QuickTime.describe(minutes)}", "Timer started: ${QuickTime.describe(minutes)}", "Minuteur lancé : ${QuickTime.describe(minutes)}", "Timer läuft: ${QuickTime.describe(minutes)}", "Timer avviato: ${QuickTime.describe(minutes)}", "タイマー開始：${QuickTime.describe(minutes)}")
                    ringToast = ((ringToast?.first ?: 0) + 1) to lastToastText
                }
            },
        )
    }

    if (confirmDelete) {
        val n = selected.size
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(if (n == 1) tr(
                "¿Eliminar 1 alarma?",
                "Delete 1 alarm?",
                "Supprimer 1 alarme\u00A0?",
                "1 Wecker löschen?",
                "Eliminare 1 sveglia?",
                "1 件のアラームを削除しますか？",
            ) else tr(
                "¿Eliminar $n alarmas?",
                "Delete $n alarms?",
                "Supprimer $n alarmes\u00A0?",
                "$n Wecker löschen?",
                "Eliminare $n sveglie?",
                "${n} 件のアラームを削除しますか？",
            )) },
            text = { Text(tr(
                "Esta acción no se puede deshacer.",
                "This action cannot be undone.",
                "Cette action est irréversible.",
                "Diese Aktion kann nicht rückgängig gemacht werden.",
                "Questa azione non può essere annullata.",
                "この操作は元に戻せません。",
            )) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSelected()
                    confirmDelete = false
                }) { Text(tr(
                    "Eliminar",
                    "Delete",
                    "Supprimer",
                    "Löschen",
                    "Elimina",
                    "削除",
                ), style = MaterialTheme.typography.titleMedium, color = ErrorRed) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"), style = MaterialTheme.typography.titleMedium)
                }
            },
        )
    }
}

@Composable
private fun SelectionHeader(
    count: Int,
    allSelected: Boolean,
    onSelectAll: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onCancel, modifier = Modifier.size(52.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = tr(
                "Salir de la selección",
                "Exit selection",
                "Quitter la sélection",
                "Auswahl beenden",
                "Esci dalla selezione",
                "選択を終了",
            ), modifier = Modifier.size(30.dp))
        }
        Text(
            if (count == 1) tr(
                "1 seleccionada",
                "1 selected",
                "1 sélectionnée",
                "1 ausgewählt",
                "1 selezionata",
                "1 件選択",
            ) else tr(
                "$count seleccionadas",
                "$count selected",
                "$count sélectionnées",
                "$count ausgewählt",
                "$count selezionate",
                "${count} 件選択",
            ),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
        )
        if (!allSelected) {
            TextButton(onClick = onSelectAll) {
                Text(tr("Todas", "All", "Toutes", "Alle", "Tutte", "すべて"), style = MaterialTheme.typography.titleMedium, color = Orange)
            }
        }
    }
}

@Composable
private fun AlarmCard(
    alarm: Alarm,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val alpha = if (alarm.enabled) 1f else 0.45f
    SoftCard(
        Modifier.animateContentSize(),
        onClick = onClick,
        onLongClick = onLongClick,
        container = if (selected) OrangeSoft else MaterialTheme.colorScheme.surface,
        borderColor = if (selected) Orange else null,
        contentPadding = 12.dp,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selecting) {
                SelectionMark(selected)
            } else {
                IconBadge(Icons.Rounded.Alarm, tint = Orange, background = OrangeSoft, size = 44.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    alarm.timeText(),
                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 32.sp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                )
                Text(
                    "${alarm.label.ifBlank { tr("Alarma", "Alarm", "Alarme", "Wecker", "Sveglia", "アラーム") }} · ${alarm.repeatSummary()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
                    maxLines = 1,
                )
            }
            if (!selecting) {
                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggle,
                    colors = appSwitchColors(Orange),
                )
            }
        }
    }
}

/** Círculo grande de marcado: vacío o relleno con una marca, fácil de ver y de pulsar. */
@Composable
internal fun SelectionMark(selected: Boolean) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (selected) Orange else MaterialTheme.colorScheme.surface)
            .border(2.dp, if (selected) Orange else MaterialTheme.colorScheme.outline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(Icons.Rounded.Check, contentDescription = tr(
                "Seleccionada",
                "Selected",
                "Sélectionnée",
                "Ausgewählt",
                "Selezionata",
                "選択中",
            ), tint = Color.White, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun EmptyAlarms(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        IconBadge(Icons.Rounded.Alarm, tint = Orange, background = OrangeSoft, size = 120.dp)
        Spacer(Modifier.height(16.dp))
        Text(
            tr(
                "Aún no tienes alarmas",
                "You have no alarms yet",
                "Tu n’as pas encore d’alarme",
                "Du hast noch keine Wecker",
                "Non hai ancora nessuna sveglia",
                "まだアラームがありません",
            ),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            tr(
                "Crea la primera en un toque",
                "Create the first one in one tap",
                "Crée la première d’un seul geste",
                "Erstelle deinen ersten Wecker mit einem Tipp",
                "Crea la prima con un tocco",
                "ワンタップで最初のアラームを作成",
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * En Android 14+ el permiso de notificaciones a pantalla completa puede estar denegado,
 * y entonces la alarma no podría abrir el reto sobre la pantalla bloqueada.
 */
@Composable
private fun FullScreenIntentBanner() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }

    // Leer `tick` hace que se reevalúe al volver de los ajustes.
    val blocked = tick >= 0 &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        !context.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()
    if (!blocked) return

    SoftCard(Modifier.padding(bottom = 14.dp), container = OrangeSoft) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                tr(
                    "Activa las notificaciones a pantalla completa para que la alarma pueda abrirse con el móvil bloqueado.",
                    "Turn on full-screen notifications so the alarm can open while your phone is locked.",
                    "Active les notifications en plein écran pour que l’alarme puisse s’ouvrir quand ton téléphone est verrouillé.",
                    "Aktiviere Vollbild-Benachrichtigungen, damit der Wecker auch bei gesperrtem Handy aufgehen kann.",
                    "Attiva le notifiche a schermo intero così la sveglia può aprirsi anche con il telefono bloccato.",
                    "スマホがロックされていてもアラームが開くように、全画面通知をオンにしてください。",
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            BigButton(
                text = tr("Abrir ajustes", "Open settings", "Ouvrir les réglages", "Einstellungen öffnen", "Apri le impostazioni", "設定を開く"),
                onClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                            Uri.parse("package:${context.packageName}"),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * Con «Mostrar sobre otras apps» la ventana de alarma y de eventos se abre directamente,
 * aunque estés usando el móvil o la app esté cerrada. Es opcional.
 */
@Composable
private fun OverlayBanner() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    // «No, gracias» lo oculta para siempre (se puede activar más tarde en Ajustes → Ventana emergente).
    val prefs = remember { context.getSharedPreferences("wakeagenda_prefs", android.content.Context.MODE_PRIVATE) }
    var declined by remember { mutableStateOf(prefs.getBoolean("overlay_prompt_declined", false)) }
    if (tick < 0 || declined || Settings.canDrawOverlays(context)) return

    SoftCard(Modifier.padding(bottom = 14.dp), container = OrangeSoft) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                tr(
                    "Para que la alarma y los avisos aparezcan como ventana aunque uses otra app, activa «Mostrar sobre otras apps».",
                    "So the alarm and alerts appear as a window even when you are using another app, turn on “Display over other apps”.",
                    "Pour que l’alarme et les alertes s’affichent en fenêtre même quand tu utilises une autre appli, active «\u00A0Affichage par-dessus les autres applis\u00A0».",
                    "Damit Wecker und Hinweise auch als Fenster erscheinen, wenn du eine andere App nutzt, aktiviere „Über anderen Apps einblenden“.",
                    "Perché la sveglia e gli avvisi compaiano come finestra anche mentre usi un’altra app, attiva «Mostra sopra altre app».",
                    "他のアプリを使っているときもアラームや通知をウィンドウで表示するには、「他のアプリの上に重ねて表示」をオンにしてください。",
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                BigButton(
                    text = tr(
                        "Activar ventana emergente (recomendado)",
                        "Turn on pop-up window (recommended)",
                        "Activer la fenêtre flottante (recommandé)",
                        "Pop-up-Fenster aktivieren (empfohlen)",
                        "Attiva la finestra popup (consigliato)",
                        "ポップアップ表示をオンにする（推奨）",
                    ),
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    },
                    compact = true,
                    modifier = Modifier.weight(1.7f),
                )
                BigButton(
                    text = tr("No, gracias", "No, thanks", "Non, merci", "Nein, danke", "No, grazie", "いいえ、結構です"),
                    onClick = {
                        prefs.edit().putBoolean("overlay_prompt_declined", true).apply()
                        declined = true
                        android.widget.Toast.makeText(
                            context,
                            tr(
                                "Podrás configurarlo más tarde en Ajustes",
                                "You can set it up later in Settings",
                                "Tu pourras le configurer plus tard dans les Réglages",
                                "Du kannst es später in den Optionen einrichten",
                                "Potrai configurarlo più tardi in Impostazioni",
                                "あとで設定から変更できます",
                            ),
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                    },
                    style = ButtonStyle.Soft,
                    compact = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Cuenta atrás del temporizador en marcha, con botón para cancelarlo. */
@Composable
private fun TimerListCard(
    timers: List<com.wakeagenda.app.alarm.RunningTimer>,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onRemove: (Long) -> Unit,
) {
    if (timers.isEmpty()) return
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        timers.forEach { t ->
            TimerRow(t, onPause, onResume, onRemove)
        }
    }
}
