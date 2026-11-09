package com.wakeagenda.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.morning.RadioPlayer
import com.wakeagenda.app.morning.SleepTimer
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.graphicsLayer

/** Acceso al temporizador de la radio desde cualquier pantalla (Inicio, Ocio, resumen de la mañana). */
@HiltViewModel
class RadioSleepViewModel @Inject constructor(private val radioPlayer: RadioPlayer) : ViewModel() {
    val sleepAt = radioPlayer.sleepAt
    fun set(minutes: Int) = radioPlayer.setSleepTimer(minutes)
}

/** Minutos que faltan, actualizados cada pocos segundos mientras se ve. */
@Composable
private fun rememberMinutesLeft(sleepAt: Long): Int {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sleepAt) {
        while (sleepAt > 0L) {
            now = System.currentTimeMillis()
            delay(5_000)
        }
    }
    return SleepTimer.minutesLeft(sleepAt, now)
}

/**
 * Botón «🌙 Apagar en…» (o «🌙 Se apaga en 25 min») para poner la radio a dormir. Abre la ventana del temporizador.
 * [compact]: solo el icono y lo que falta, para la franja discreta de Inicio.
 */
@Composable
fun SleepTimerButton(compact: Boolean = false, viewModel: RadioSleepViewModel = hiltViewModel()) {
    val sleepAt by viewModel.sleepAt.collectAsStateWithLifecycle()
    val left = rememberMinutesLeft(sleepAt)
    var open by remember { mutableStateOf(false) }
    // En la lista de radio (no en la franja discreta) tiembla suavemente cada pocos segundos para que se vea, como
    // el botón «Sugerir» de Ocio. Se calma en cuanto se toca o hay un temporizador puesto.
    var used by rememberSaveable { mutableStateOf(false) }
    val wiggle = remember { Animatable(0f) }
    LaunchedEffect(compact, used, sleepAt > 0L) {
        if (compact || used || sleepAt > 0L) {
            wiggle.animateTo(0f, tween(80))
            return@LaunchedEffect
        }
        delay(1_500)
        while (true) {
            for (target in listOf(-3f, 3f, -2.5f, 2.5f, -1.5f, 1.5f, 0f)) wiggle.animateTo(target, tween(60, easing = LinearEasing))
            delay(4_500)
        }
    }
    if (open) SleepTimerDialog(active = sleepAt > 0L, minutesLeft = left, onPick = { viewModel.set(it); open = false }, onDismiss = { open = false })
    val label = if (sleepAt > 0L) {
        if (compact) SleepTimer.label(left) else tr("Se apaga en ", "Turns off in ", "S’éteint dans ", "Aus in ", "Si spegne tra ", "停止まで ") + SleepTimer.label(left)
    } else if (compact) null else tr("Apagar en…", "Turn off in…", "Éteindre dans…", "Ausschalten in …", "Spegni tra…", "停止までの時間…")
    Row(
        Modifier
            .graphicsLayer { rotationZ = wiggle.value }
            .clip(RoundedCornerShape(16.dp))
            .background(if (sleepAt > 0L) BlueSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            .clickable(role = Role.Button) { used = true; open = true }
            .heightIn(min = if (compact) 32.dp else 44.dp)
            .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.Bedtime,
            contentDescription = tr("Apagado automático", "Sleep timer", "Minuterie d’arrêt", "Sleep-Timer", "Spegnimento automatico", "スリープタイマー"),
            tint = Blue,
            modifier = Modifier.size(if (compact) 18.dp else 22.dp),
        )
        if (label != null) {
            Text(
                label,
                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 6.dp),
                maxLines = 1,
            )
        }
    }
}

/**
 * Ventana del temporizador: duraciones rápidas en botones grandes (15 min … 2 h) y, debajo, una duración a medida con
 * − y + (de 5 en 5 minutos, hasta 8 horas). Si ya hay uno, se puede quitar.
 */
@Composable
fun SleepTimerDialog(active: Boolean, minutesLeft: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    var custom by remember { mutableIntStateOf(if (active && minutesLeft > 0) ((minutesLeft + 4) / 5 * 5).coerceIn(SleepTimer.RANGE) else 60) }
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = Blue, modifier = Modifier.size(28.dp))
                    Text(
                        tr("Apagar la radio en…", "Turn the radio off in…", "Éteindre la radio dans…", "Radio ausschalten in …", "Spegni la radio tra…", "ラジオを止めるまでの時間…"),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
                if (active) {
                    Text(
                        tr("Ahora se apaga en ", "It now turns off in ", "Elle s’éteint dans ", "Sie schaltet sich aus in ", "Ora si spegne tra ", "停止まで ") + SleepTimer.label(minutesLeft) + ".",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                // Rápidas: dos filas de tres botones grandes.
                SleepTimer.PRESETS.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { m ->
                            Text(
                                SleepTimer.label(m),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(BlueSoft)
                                    .clickable(role = Role.Button) { onPick(m) }
                                    .heightIn(min = 56.dp)
                                    .padding(vertical = 16.dp),
                            )
                        }
                    }
                }
                // A medida: − 1 h 15 min +
                Text(
                    tr("Otra duración", "Another duration", "Autre durée", "Andere Dauer", "Altra durata", "別の時間"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    FilledTonalIconButton(
                        onClick = { custom = (custom - 5).coerceIn(SleepTimer.RANGE) },
                        enabled = custom > SleepTimer.RANGE.first,
                        modifier = Modifier.size(56.dp),
                        shape = CircleShape,
                    ) { Icon(Icons.Rounded.Remove, contentDescription = tr("5 minutos menos", "5 minutes less", "5 minutes de moins", "5 Minuten weniger", "5 minuti in meno", "5 分減らす")) }
                    Text(
                        SleepTimer.label(custom),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalIconButton(
                        onClick = { custom = (custom + 5).coerceIn(SleepTimer.RANGE) },
                        enabled = custom < SleepTimer.RANGE.last,
                        modifier = Modifier.size(56.dp),
                        shape = CircleShape,
                    ) { Icon(Icons.Rounded.Add, contentDescription = tr("5 minutos más", "5 minutes more", "5 minutes de plus", "5 Minuten mehr", "5 minuti in più", "5 分増やす")) }
                }
                BigButton(
                    text = tr("Apagar en ", "Turn off in ", "Éteindre dans ", "Aus in ", "Spegni tra ", "停止まで ") + SleepTimer.label(custom),
                    onClick = { onPick(custom) },
                    icon = Icons.Rounded.Bedtime,
                    style = ButtonStyle.Blue,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (active) {
                    BigButton(
                        text = tr("Quitar el temporizador", "Remove the timer", "Supprimer la minuterie", "Timer entfernen", "Togli il timer", "タイマーを解除"),
                        onClick = { onPick(0) },
                        style = ButtonStyle.Soft,
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                BigButton(
                    text = tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"),
                    onClick = onDismiss,
                    style = ButtonStyle.Orange,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
