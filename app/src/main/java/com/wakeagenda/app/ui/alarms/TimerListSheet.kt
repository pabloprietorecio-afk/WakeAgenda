package com.wakeagenda.app.ui.alarms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.alarm.QuickTime
import com.wakeagenda.app.alarm.RunningTimer
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.IconBadge
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft

/**
 * Listado de temporizadores activos (en marcha o pausados). Cada fila tiene un botón de
 * pausar/continuar (el mismo icono cambiante) y otro para eliminarlo para que ya no suene.
 */
@Composable
fun TimerList(
    timers: List<RunningTimer>,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (timers.isEmpty()) {
        SoftCard(modifier = modifier) {
            Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    tr("No hay temporizadores activos", "No active timers", "Aucun minuteur actif", "Keine aktiven Timer", "Nessun timer attivo", "作動中のタイマーはありません"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        timers.forEach { t ->
            TimerRow(t, onPause, onResume, onRemove)
        }
    }
}

/**
 * Una fila del listado: icono, estado (en marcha o «En pausa»), cuenta atrás y los botones de
 * pausar/continuar (mismo icono cambiante) y eliminar.
 */
@Composable
fun TimerRow(
    timer: RunningTimer,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer.id, timer.endAt) {
        while (true) {
            now = System.currentTimeMillis()
            kotlinx.coroutines.delay(250)
        }
    }
    val remaining = if (timer.paused) (timer.remainingMs ?: 0L) else (timer.endAt!! - now).coerceAtLeast(0L)
    SoftCard(modifier = modifier, container = OrangeSoft) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconBadge(Icons.Rounded.Timer, tint = Color.White, background = Orange)
            Column(Modifier.weight(1f)) {
                Text(
                    if (timer.paused) tr("En pausa", "Paused", "En pause", "Pausiert", "In pausa", "一時停止中")
                    else timer.label.ifBlank { tr("Temporizador", "Timer", "Minuteur", "Timer", "Timer", "タイマー") },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Text(QuickTime.clock(remaining), style = MaterialTheme.typography.headlineMedium)
            }
            IconButton(onClick = { if (timer.paused) onResume(timer.id) else onPause(timer.id) }) {
                Icon(
                    if (timer.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    contentDescription = if (timer.paused) tr("Continuar", "Resume", "Reprendre", "Fortsetzen", "Riprendi", "再開")
                    else tr("Pausar", "Pause", "Mettre en pause", "Pausieren", "Pausa", "一時停止"),
                    modifier = Modifier.size(32.dp),
                )
            }
            IconButton(onClick = { onRemove(timer.id) }) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = tr("Eliminar", "Delete", "Supprimer", "Löschen", "Elimina", "削除"),
                    modifier = Modifier.size(32.dp),
                )
            }
        }
    }
}

/**
 * Hoja (bottom sheet) con el listado completo de temporizadores activos y sus acciones.
 * Se abre al pulsar un chip de la pantalla principal o el icono del temporizador.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerListSheet(
    timers: List<RunningTimer>,
    onDismiss: () -> Unit,
    onPause: (Long) -> Unit,
    onResume: (Long) -> Unit,
    onRemove: (Long) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                tr("Temporizadores activos", "Active timers", "Minuteurs actifs", "Aktive Timer", "Timer attivi", "作動中のタイマー"),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.height(12.dp))
            TimerList(timers, onPause, onResume, onRemove, Modifier.fillMaxWidth())
        }
    }
}
