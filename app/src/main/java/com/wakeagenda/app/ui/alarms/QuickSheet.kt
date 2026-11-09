package com.wakeagenda.app.ui.alarms

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wakeagenda.app.alarm.QuickTime
import com.wakeagenda.app.alarm.RunningTimer
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft

/** Para qué se usa el selector de tiempo: una alarma que se guarda, o un temporizador que no guarda nada. */
enum class QuickMode { ALARM, TIMER }

/**
 * Hoja con botones grandes de 1, 5, 10, 15, 30 min y 1 h (un toque y listo) y, arriba, un selector para elegir
 * «dentro de N minutos u horas». [onStart] recibe los minutos elegidos.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSheet(
    mode: QuickMode,
    onDismiss: () -> Unit,
    onStart: (minutes: Int) -> Unit,
    timers: List<RunningTimer> = emptyList(),
    onPause: (Long) -> Unit = {},
    onResume: (Long) -> Unit = {},
    onRemove: (Long) -> Unit = {},
) {
    var value by remember { mutableIntStateOf(10) }
    var hours by remember { mutableStateOf(false) }
    val minutes = QuickTime.totalMinutes(if (hours) value else 0, if (hours) 0 else value)
    val isAlarm = mode == QuickMode.ALARM

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(if (isAlarm) Icons.Rounded.Alarm else Icons.Rounded.Timer, null, tint = Orange, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(6.dp))
            Text(
                if (isAlarm) tr("Alarma rápida", "Quick alarm", "Alarme rapide", "Schnellwecker", "Sveglia rapida", "クイックアラーム")
                else tr("Temporizador", "Timer", "Minuteur", "Timer", "Timer", "タイマー"),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                if (isAlarm) tr(
                    "Crea una alarma que suena dentro de…",
                    "Creates an alarm that rings in…",
                    "Crée une alarme qui sonne dans…",
                    "Erstellt einen Wecker, der klingelt in…",
                    "Crea una sveglia che suona tra…",
                    "次の時間後に鳴るアラームを作成…",
                ) else tr(
                    "Suena al acabar la cuenta atrás. No guarda ninguna alarma.",
                    "Rings when the countdown ends. No alarm is saved.",
                    "Sonne à la fin du compte à rebours. Aucune alarme n’est enregistrée.",
                    "Klingelt am Ende des Countdowns. Es wird kein Wecker gespeichert.",
                    "Suona alla fine del conto alla rovescia. Nessuna sveglia viene salvata.",
                    "カウントダウンが終わると鳴ります。アラームは保存されません。",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))

            if (mode == QuickMode.TIMER && timers.isNotEmpty()) {
                Text(
                    tr("Temporizadores activos", "Active timers", "Minuteurs actifs", "Aktive Timer", "Timer attivi", "作動中のタイマー"),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(8.dp))
                TimerList(timers, onPause, onResume, onRemove)
                Spacer(Modifier.height(16.dp))
            }

            // Selector personalizado: [–] número [+]   minutos | horas
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StepButton(Icons.Rounded.Remove) { value = (value - 1).coerceAtLeast(1) }
                BasicTextField(
                    value = if (value == 0) "" else value.toString(),
                    onValueChange = { text -> value = (text.filter(Char::isDigit).take(4).toIntOrNull() ?: 0).coerceAtMost(maxFor(hours)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.displayMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, fontSize = 52.sp,
                    ),
                    cursorBrush = SolidColor(Orange),
                    modifier = Modifier.size(width = 110.dp, height = 72.dp).clip(RoundedCornerShape(20.dp))
                        .background(OrangeSoft).padding(top = 6.dp),
                    decorationBox = { inner -> Box(contentAlignment = Alignment.Center) { inner() } },
                )
                StepButton(Icons.Rounded.Add) { value = (value + 1).coerceAtMost(maxFor(hours)) }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                UnitChip(tr("minutos", "minutes", "minutes", "Minuten", "minuti", "分"), !hours, Modifier.weight(1f)) {
                    hours = false
                }
                UnitChip(tr("horas", "hours", "heures", "Stunden", "ore", "時間"), hours, Modifier.weight(1f)) {
                    hours = true; value = value.coerceAtMost(maxFor(true))
                }
            }
            Spacer(Modifier.height(14.dp))
            BigButton(
                text = (if (isAlarm) tr("Sonar en ", "Ring in ", "Sonner dans ", "Klingeln in ", "Suona tra ", "鳴るまで ")
                else tr("Iniciar ", "Start ", "Lancer ", "Starten ", "Avvia ", "開始 ")) + QuickTime.describe(minutes),
                onClick = { onStart(minutes) },
                icon = if (isAlarm) Icons.Rounded.Alarm else Icons.Rounded.Timer,
                style = ButtonStyle.Orange,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(18.dp))
            Text(
                tr("O elige un tiempo con un toque", "Or pick a time with one tap", "Ou choisis une durée d’un toucher", "Oder wähle eine Zeit mit einem Tippen", "Oppure scegli un tempo con un tocco", "またはワンタップで時間を選ぶ"),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            QuickTime.PRESET_MINUTES.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { preset ->
                        BigButton(
                            text = QuickTime.describe(preset),
                            onClick = { onStart(preset) },
                            style = ButtonStyle.Soft,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

private fun maxFor(hours: Boolean) = if (hours) 23 else QuickTime.MAX_MINUTES

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(
        Modifier.size(56.dp).clip(CircleShape).background(Orange).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(30.dp)) }
}

@Composable
private fun UnitChip(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(20.dp))
            .background(if (selected) Orange else OrangeSoft)
            .clickable(onClick = onClick).padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, style = MaterialTheme.typography.titleMedium,
            color = if (selected) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface,
        )
    }
}
