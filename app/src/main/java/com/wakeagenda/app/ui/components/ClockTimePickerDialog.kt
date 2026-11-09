package com.wakeagenda.app.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wakeagenda.app.i18n.tr
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class ClockMode { HOUR, MINUTE }

/**
 * Selector de hora con un reloj grande: primero se toca la hora (anillo exterior 12, 1…11; interior 00, 13…23) y
 * pasa solo a los minutos, que se eligen tocando o arrastrando. Las cifras son grandes y están bien separadas.
 */
@Composable
fun ClockTimePickerDialog(initial: LocalTime, onDismiss: () -> Unit, onConfirm: (LocalTime) -> Unit) {
    var hour by remember { mutableIntStateOf(initial.hour) }
    var minute by remember { mutableIntStateOf(initial.minute) }
    var mode by remember { mutableStateOf(ClockMode.HOUR) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 6.dp,
            modifier = Modifier.padding(horizontal = 10.dp).fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(horizontal = 14.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    HeaderChip("%02d".format(hour), mode == ClockMode.HOUR) { mode = ClockMode.HOUR }
                    Text(
                        ":",
                        style = MaterialTheme.typography.displayMedium.copy(fontSize = 52.sp, lineHeight = 56.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    HeaderChip("%02d".format(minute), mode == ClockMode.MINUTE) { mode = ClockMode.MINUTE }
                }
                Text(
                    if (mode == ClockMode.HOUR) tr(
                        "Toca la hora",
                        "Tap the hour",
                        "Touche l’heure",
                        "Tippe auf die Stunde",
                        "Tocca l’ora",
                        "時をタップ",
                    ) else tr(
                        "Toca o arrastra para los minutos",
                        "Tap or drag for the minutes",
                        "Touche ou fais glisser pour les minutes",
                        "Tippe oder ziehe für die Minuten",
                        "Tocca o trascina per i minuti",
                        "タップまたはドラッグで分を選択",
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ClockFace(
                    hour = hour,
                    minute = minute,
                    mode = mode,
                    onHour = { hour = it },
                    onMinute = { minute = it },
                    onHourPicked = { mode = ClockMode.MINUTE },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BigButton(tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"), onDismiss, Modifier.weight(1f), ButtonStyle.Soft)
                    BigButton(tr(
                        "Aceptar",
                        "OK",
                        "OK",
                        "OK",
                        "OK",
                        "OK",
                    ), { onConfirm(LocalTime.of(hour, minute)) }, Modifier.weight(1f), ButtonStyle.Blue, Icons.Rounded.Done)
                }
            }
        }
    }
}

@Composable
private fun HeaderChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.size(width = 116.dp, height = 84.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text,
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 52.sp, lineHeight = 56.sp),
                fontWeight = FontWeight.Bold,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ClockFace(
    hour: Int,
    minute: Int,
    mode: ClockMode,
    onHour: (Int) -> Unit,
    onMinute: (Int) -> Unit,
    onHourPicked: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val primary = MaterialTheme.colorScheme.primary
    val face = MaterialTheme.colorScheme.surfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface

    // Los gestos se registran una sola vez: leen siempre los valores más recientes a través de estos estados.
    val modeNow = rememberUpdatedState(mode)
    val hourNow = rememberUpdatedState(hour)
    val minuteNow = rememberUpdatedState(minute)
    val onHourNow = rememberUpdatedState(onHour)
    val onMinuteNow = rememberUpdatedState(onMinute)
    val onHourPickedNow = rememberUpdatedState(onHourPicked)

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val diameter = if (maxWidth < 340.dp) maxWidth else 340.dp
        val radius = with(density) { diameter.toPx() } / 2f
        val outerRing = radius * 0.78f
        val innerRing = radius * 0.50f

        fun polar(distance: Float, angleDeg: Double): Offset {
            val rad = Math.toRadians(angleDeg)
            return Offset(radius + distance * sin(rad).toFloat(), radius - distance * cos(rad).toFloat())
        }

        fun pick(position: Offset, finish: Boolean) {
            val dx = position.x - radius
            val dy = position.y - radius
            val distance = hypot(dx, dy)
            if (distance < radius * 0.12f) return
            val angle = ClockMath.angleOf(dx.toDouble(), dy.toDouble())
            if (modeNow.value == ClockMode.HOUR) {
                val picked = ClockMath.hourAt(angle, (distance / radius).toDouble())
                if (picked != hourNow.value) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onHourNow.value(picked)
                }
                if (finish) onHourPickedNow.value()
            } else {
                val picked = ClockMath.minuteAt(angle)
                if (picked != minuteNow.value) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onMinuteNow.value(picked)
                }
            }
        }

        val handTarget = if (mode == ClockMode.HOUR) {
            polar(if (ClockMath.isInnerRing(hour)) innerRing else outerRing, ClockMath.angleOfHour(hour))
        } else {
            polar(outerRing, ClockMath.angleOfMinute(minute))
        }
        val hand by animateOffsetAsState(handTarget, tween(140), label = "clockHand")
        val bubble = if (mode == ClockMode.HOUR && ClockMath.isInnerRing(hour)) 21.dp else 25.dp

        Box(
            Modifier
                .size(diameter)
                .pointerInput(Unit) { detectTapGestures { position -> pick(position, true) } }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { position -> pick(position, false) },
                        onDrag = { change, _ -> pick(change.position, false) },
                        onDragEnd = { if (modeNow.value == ClockMode.HOUR) onHourPickedNow.value() },
                    )
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(radius, radius)
                drawCircle(
                    brush = Brush.radialGradient(listOf(face.copy(alpha = 0.30f), face.copy(alpha = 0.85f)), center = center, radius = radius),
                    radius = radius,
                )
                // Una marca por cada minuto; más grande cada 5.
                for (i in 0 until 60) {
                    val big = i % 5 == 0
                    drawCircle(
                        color = ink.copy(alpha = if (big) 0.40f else 0.18f),
                        radius = (if (big) 2.6.dp else 1.4.dp).toPx(),
                        center = polar(radius * 0.94f, i * 6.0),
                    )
                }
                drawLine(primary, center, hand, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(primary.copy(alpha = 0.18f), radius = bubble.toPx() + 6.dp.toPx(), center = hand)
                drawCircle(primary, radius = bubble.toPx(), center = hand)
                drawCircle(primary, radius = 6.dp.toPx(), center = center)
            }

            Crossfade(targetState = mode, label = "clockNumbers", modifier = Modifier.fillMaxSize()) { shown ->
                Box(Modifier.fillMaxSize()) {
                    if (shown == ClockMode.HOUR) {
                        for (slot in 0 until 12) {
                            val outerHour = if (slot == 0) 12 else slot
                            DialNumber("%d".format(outerHour), polar(outerRing, slot * 30.0), 50.dp, 24.sp, hour == outerHour, ink)
                            val innerHour = if (slot == 0) 0 else 12 + slot
                            DialNumber("%02d".format(innerHour), polar(innerRing, slot * 30.0), 42.dp, 18.sp, hour == innerHour, ink)
                        }
                    } else {
                        for (slot in 0 until 12) {
                            val value = slot * 5
                            DialNumber("%02d".format(value), polar(outerRing, slot * 30.0), 50.dp, 24.sp, minute == value, ink)
                        }
                        // Un minuto que no es múltiplo de 5 no tiene cifra en la esfera: se escribe sobre la bolita.
                        if (minute % 5 != 0) {
                            DialNumber("%02d".format(minute), polar(outerRing, ClockMath.angleOfMinute(minute)), 50.dp, 24.sp, true, ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DialNumber(text: String, center: Offset, size: Dp, fontSize: TextUnit, selected: Boolean, ink: Color) {
    Box(
        Modifier
            .size(size)
            .offset { IntOffset((center.x - size.toPx() / 2f).roundToInt(), (center.y - size.toPx() / 2f).roundToInt()) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = fontSize,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else ink,
        )
    }
}
