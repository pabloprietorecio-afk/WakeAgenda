package com.wakeagenda.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.i18n.tr

/**
 * Altavoz de la pantalla de la alarma: calla solo la alarma que está sonando (sonido y vibración) para poder
 * contestar a las preguntas en silencio. No tiene marcha atrás: una vez callada, el altavoz queda tachado.
 */
@Composable
fun SilenceAlarmButton(muted: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Mientras suena la alarma, el altavoz «vibra» suavemente para que el usuario
    // localice dónde puede quitar el sonido. Silenciada, deja de moverse.
    val transition = rememberInfiniteTransition(label = "speakerVibration")
    val sway by transition.animateFloat(
        initialValue = -2.5f,
        targetValue = 2.5f,
        animationSpec = infiniteRepeatable(tween(300), RepeatMode.Reverse),
        label = "speakerSway",
    )
    val amp = if (muted) 0f else 1f
    Surface(
        onClick = onClick,
        enabled = !muted,
        shape = CircleShape,
        color = if (muted) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary,
        shadowElevation = 3.dp,
        modifier = modifier.size(46.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                contentDescription = if (muted) tr(
                    "Alarma silenciada",
                    "Alarm muted",
                    "Alarme coupée",
                    "Wecker stummgeschaltet",
                    "Sveglia silenziata",
                    "アラームを消音しました",
                ) else tr(
                    "Silenciar la alarma",
                    "Mute the alarm",
                    "Couper l’alarme",
                    "Wecker stummschalten",
                    "Silenzia la sveglia",
                    "アラームを消音",
                ),
                tint = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else Color.White,
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer { translationX = (sway * amp).dp.toPx() },
            )
        }
    }
}

/** Labios hablando: solo se muestra mientras la voz lee el resumen o las noticias; al pulsarlos se calla. */
@Composable
fun TalkingLipsButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "lips")
    // 0 = labios cerrados, 1 = boca abierta; se mueve sin parar mientras el botón está en pantalla.
    val open by transition.animateFloat(
        initialValue = 0.1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(260, easing = LinearEasing), RepeatMode.Reverse),
        label = "lipsOpen",
    )
    val description = tr(
        "La voz está leyendo: pulsa para callarla",
        "The voice is reading: tap to stop it",
        "La voix lit\u00A0: touche pour l’arrêter",
        "Die Stimme liest vor: Tippe, um sie zu stoppen",
        "La voce sta leggendo: tocca per fermarla",
        "音声で読み上げ中：タップで停止",
    )
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 3.dp,
        modifier = modifier.size(46.dp).semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(28.dp)) { drawLips(size, open) }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLips(box: Size, open: Float) {
    val w = box.width
    val h = box.height
    val midY = 0.5f * h
    val gap = open * 0.2f * h
    val upper = Path().apply {
        moveTo(0.04f * w, midY)
        quadraticBezierTo(0.26f * w, 0.14f * h, 0.42f * w, 0.28f * h)
        quadraticBezierTo(0.50f * w, 0.34f * h, 0.58f * w, 0.28f * h)
        quadraticBezierTo(0.74f * w, 0.14f * h, 0.96f * w, midY)
        quadraticBezierTo(0.50f * w, midY - gap * 2f, 0.04f * w, midY)
        close()
    }
    val lower = Path().apply {
        moveTo(0.04f * w, midY)
        quadraticBezierTo(0.50f * w, midY + gap * 2f, 0.96f * w, midY)
        quadraticBezierTo(0.72f * w, 0.90f * h, 0.50f * w, 0.90f * h)
        quadraticBezierTo(0.28f * w, 0.90f * h, 0.04f * w, midY)
        close()
    }
    drawPath(upper, Color.White)
    drawPath(lower, Color.White)
}
