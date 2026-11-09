package com.wakeagenda.app.ui.alarmring

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.SilenceAlarmButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.wakeagenda.app.alarm.AlarmConstants
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.alarm.Question
import com.wakeagenda.app.alarm.RingUiState
import com.wakeagenda.app.ui.components.AppBackground
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.BigControlHeight
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.SuccessGreen
import kotlinx.coroutines.delay
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun AlarmRingScreen(
    state: RingUiState,
    muted: Boolean = false,
    onSilence: () -> Unit = {},
    onAnswer: (Int) -> Unit,
    snoozeMinutes: Int = AlarmConstants.SNOOZE_MINUTES,
    onSnoozeMinutesChange: (Int) -> Unit = {},
    onSnooze: () -> Unit,
    onBlastStart: () -> Unit = {},
    onStop: () -> Unit = {},
    onDone: () -> Unit,
) {
    val time by rememberCurrentTime()
    // Apagado definitivo: hay que pulsar STOP tres veces (3, 2, 1) para que no ocurra sin querer.
    var stopLeft by remember { mutableIntStateOf(AlarmConstants.STOP_TAPS) }

    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<ImageBitmap?>(null) }
    // El final de la tercera pulsación se sortea al sonar la alarma, y el botón sigue igual de reconocible.
    val effect = remember { ScreenEffect.entries.random() }
    var stopCenter by remember { mutableStateOf(Offset.Zero) }

    Box(Modifier.fillMaxSize()) {
    Box(
        Modifier.fillMaxSize().drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        },
    ) {
    AppBackground(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    time,
                    style = MaterialTheme.typography.displayLarge,
                    fontSize = 52.sp,
                    lineHeight = 56.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                // Calla solo la alarma que suena, para poder contestar las preguntas en silencio.
                SilenceAlarmButton(muted, onSilence, Modifier.align(Alignment.CenterEnd))
            }
            Text(
                state.label.ifBlank { tr("Despierta", "Wake up", "Réveille-toi", "Wach auf", "Svegliati", "起きる") },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressDots(done = if (state.finished) state.total else state.index, total = state.total)
                Text(
                    "${minOf(state.index + 1, state.total)}/${state.total}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Spacer(Modifier.height(10.dp))

            AnimatedContent(
                targetState = state.index,
                transitionSpec = {
                    (slideInHorizontally { it } + fadeIn()) togetherWith (slideOutHorizontally { -it } + fadeOut())
                },
                label = "questionTransition",
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { index ->
                val question = state.questions.getOrNull(index)
                if (question != null) {
                    QuestionBlock(
                        question = question,
                        selected = if (index == state.index) state.selected else null,
                        onAnswer = onAnswer,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            if (!state.finished) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    BigButton(
                        text = tr(
                            "SUSPENDER\n$snoozeMinutes MIN",
                            "SNOOZE\n$snoozeMinutes MIN",
                            "REPORTER\n$snoozeMinutes MIN",
                            "SCHLUMMERN\n$snoozeMinutes MIN",
                            "POSTICIPA\n$snoozeMinutes MIN",
                            "スヌーズ\n${snoozeMinutes} 分",
                        ),
                        onClick = onSnooze,
                        icon = Icons.Rounded.Snooze,
                        style = ButtonStyle.Blue,
                        compact = true,
                        modifier = Modifier.weight(1f).height(88.dp),
                        trailing = {
                            // Flechas para subir o bajar los minutos de suspensión (se recuerdan para la próxima vez).
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                MinuteArrow(Icons.Rounded.KeyboardArrowUp, tr(
                                    "Más minutos",
                                    "More minutes",
                                    "Plus de minutes",
                                    "Mehr Minuten",
                                    "Più minuti",
                                    "分を増やす",
                                )) {
                                    onSnoozeMinutesChange(snoozeMinutes + 1)
                                }
                                MinuteArrow(Icons.Rounded.KeyboardArrowDown, tr(
                                    "Menos minutos",
                                    "Fewer minutes",
                                    "Moins de minutes",
                                    "Weniger Minuten",
                                    "Meno minuti",
                                    "分を減らす",
                                )) {
                                    onSnoozeMinutesChange(snoozeMinutes - 1)
                                }
                            }
                        },
                    )
                    StopOrbButton(
                        count = stopLeft,
                        onClick = {
                            stopLeft -= 1
                            if (stopLeft <= 0 && snapshot == null) {
                                // Tercera pulsación: se fotografía la pantalla y se lanza la explosión que la deshace.
                                onBlastStart()
                                scope.launch { snapshot = layer.toImageBitmap() }
                            }
                        },
                        modifier = Modifier.onGloballyPositioned {
                            stopCenter = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
                        },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = state.finished,
            enter = fadeIn() + scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            SuccessOverlay(correct = state.correctCount, total = state.total, onDone = onDone)
        }
    }
    }
    snapshot?.let { ScreenEffectOverlay(effect, it, stopCenter, onFinished = onStop, modifier = Modifier.fillMaxSize()) }
    }
}

@Composable
private fun MinuteArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 40.dp, height = 28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.25f))
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun QuestionBlock(question: Question, selected: Int?, onAnswer: (Int) -> Unit) {
    // Ocupa todo el alto disponible: la tarjeta de la pregunta se reparte el sobrante y las 4 respuestas
    // quedan siempre a la vista, sin scroll. El texto se reduce si la pregunta es larga.
    val questionSize = when {
        question.displayText.length <= 55 -> 26.sp
        question.displayText.length <= 95 -> 22.sp
        else -> 19.sp
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        SoftCard(modifier = Modifier.weight(1f), contentPadding = 14.dp) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        question.category.label.uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    question.displayText,
                    style = MaterialTheme.typography.headlineMedium,
                    fontSize = questionSize,
                    lineHeight = questionSize * 1.2f,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        question.options.forEachIndexed { i, option ->
            AnswerButton(
                text = option,
                state = when {
                    selected == null -> AnswerState.Idle
                    i == selected -> AnswerState.Chosen
                    i == question.correctIndex -> AnswerState.Correct
                    else -> AnswerState.Dimmed
                },
                onClick = { onAnswer(i) },
            )
        }
    }
}

private enum class AnswerState { Idle, Chosen, Correct, Dimmed }

@Composable
private fun AnswerButton(text: String, state: AnswerState, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val container = when (state) {
        AnswerState.Idle -> colors.surface
        AnswerState.Chosen -> colors.primary
        AnswerState.Correct -> SuccessGreen
        AnswerState.Dimmed -> colors.surfaceVariant.copy(alpha = 0.5f)
    }
    val content = when (state) {
        AnswerState.Chosen -> colors.onPrimary
        AnswerState.Correct -> Color.White
        else -> colors.onSurface
    }
    val scale by animateFloatAsState(
        targetValue = if (state == AnswerState.Chosen) 1.03f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "answerScale",
    )
    Surface(
        onClick = onClick,
        enabled = state == AnswerState.Idle,
        shape = RoundedCornerShape(28.dp),
        color = container,
        contentColor = content,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .scale(scale),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(
                text,
                style = MaterialTheme.typography.titleLarge,
                fontSize = 18.sp,
                lineHeight = 21.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ProgressDots(done: Int, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(total) { i ->
            val filled = i < done
            val width by animateFloatAsState(if (i == done) 56f else 36f, label = "dotWidth")
            Box(
                Modifier
                    .size(width = width.dp, height = 10.dp)
                    .background(
                        if (filled) SuccessGreen else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f),
                        RoundedCornerShape(50),
                    ),
            )
        }
    }
}

@Composable
private fun SuccessOverlay(correct: Int, total: Int, onDone: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(1800)
        onDone()
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.96f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = SuccessGreen,
                modifier = Modifier.size(160.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(com.wakeagenda.app.morning.MorningText.greeting(""), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(
                tr("Alarma desactivada", "Alarm turned off", "Alarme désactivée", "Wecker ausgeschaltet", "Sveglia spenta", "アラームを止めました"),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            )
            if (correct > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    tr(
                        "+${correct * com.wakeagenda.app.quiz.Scoring.ALARM_CORRECT} XP · $correct de $total aciertos",
                        "+${correct * com.wakeagenda.app.quiz.Scoring.ALARM_CORRECT} XP · $correct of $total correct",
                        "+${correct * com.wakeagenda.app.quiz.Scoring.ALARM_CORRECT} XP · $correct bonnes réponses sur $total",
                        "+${correct * com.wakeagenda.app.quiz.Scoring.ALARM_CORRECT} XP · $correct von $total richtig",
                        "+${correct * com.wakeagenda.app.quiz.Scoring.ALARM_CORRECT} XP · $correct corrette su $total",
                        "+${correct * com.wakeagenda.app.quiz.Scoring.ALARM_CORRECT} XP · ${total} 問中 ${correct} 問正解",
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = com.wakeagenda.app.ui.theme.Amber,
                )
            }
        }
    }
}

@Composable
private fun rememberCurrentTime(): State<String> = produceState(initialValue = formatNow()) {
    while (true) {
        value = formatNow()
        delay(1000)
    }
}

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private fun formatNow(): String = LocalTime.now().format(timeFormatter)
