package com.wakeagenda.app.ui.home

import com.wakeagenda.app.i18n.tr
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.morning.RadioState
import com.wakeagenda.app.morning.RadioStatus
import kotlin.math.PI
import kotlin.math.sin

/**
 * Franja discreta de la radio en Inicio: una onda fina que ondula mientras suena una emisora (plana si está parada)
 * y un icono pequeño para parar o reiniciar. No se ve hasta que se ha sintonizado alguna.
 */
@Composable
fun RadioStrip(state: RadioState, onStop: () -> Unit, onRestart: () -> Unit) {
    val visible = state.station != null && state.status != RadioStatus.Idle
    AnimatedVisibility(visible) {
        val live = state.status == RadioStatus.Playing || state.status == RadioStatus.Loading
        val phase by rememberInfiniteTransition(label = "radio").animateFloat(
            initialValue = 0f,
            targetValue = (2 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
            label = "phase",
        )
        val color = MaterialTheme.colorScheme.primary
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                state.station.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Canvas(Modifier.weight(1f).height(18.dp).padding(horizontal = 10.dp)) {
                val mid = size.height / 2f
                val amp = if (live) size.height * 0.32f else 0f
                val path = Path()
                val steps = 60
                for (i in 0..steps) {
                    val x = size.width * i / steps
                    // La amplitud se apaga hacia los bordes para que la onda sea discreta.
                    val edge = sin(PI * i / steps).toFloat()
                    val y = mid + amp * edge * sin(i * 0.45f - phase).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color.copy(alpha = if (live) 0.8f else 0.35f), style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round))
            }
            // Mientras suena: apagado automático (para dormirse con la radio).
            if (live) SleepTimerButton(compact = true)
            IconButton(onClick = if (live) onStop else onRestart, modifier = Modifier.size(32.dp)) {
                Icon(
                    if (live) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = if (live) tr(
                        "Parar la radio",
                        "Stop the radio",
                        "Arrêter la radio",
                        "Radio stoppen",
                        "Ferma la radio",
                        "ラジオを止める",
                    ) else tr(
                        "Reiniciar la radio",
                        "Restart the radio",
                        "Redémarrer la radio",
                        "Radio neu starten",
                        "Riavvia la radio",
                        "ラジオを再開",
                    ),
                    tint = color,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
