package com.wakeagenda.app.ui.alarmring

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.AppBackground
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.util.rememberClockText

/**
 * Pantalla del temporizador que ha terminado: fondo animado, la hora actual, «Tu temporizador ha terminado» y un
 * único botón STOP que lo apaga con un solo toque (sin preguntas).
 */
@Composable
fun TimerRingScreen(onStop: () -> Unit) {
    val time by rememberClockText()
    val pulse = rememberInfiniteTransition(label = "timerRingPulse")
    val beat by pulse.animateFloat(
        initialValue = 1f, targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "timerRingBeat",
    )
    AppBackground(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                time,
                style = MaterialTheme.typography.displayLarge,
                fontSize = 64.sp,
                lineHeight = 68.sp,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Rounded.Timer, null, tint = Orange,
                    modifier = Modifier.height(96.dp).graphicsLayer { scaleX = beat; scaleY = beat },
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    tr(
                        "Tu temporizador ha terminado",
                        "Your timer has finished",
                        "Ton minuteur est terminé",
                        "Dein Timer ist abgelaufen",
                        "Il tuo timer è terminato",
                    ),
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            BigButton(
                text = tr("STOP", "STOP", "STOP", "STOPP", "STOP"),
                onClick = onStop,
                icon = Icons.Rounded.Stop,
                style = ButtonStyle.Danger,
                modifier = Modifier.fillMaxWidth().height(96.dp),
            )
        }
    }
}
