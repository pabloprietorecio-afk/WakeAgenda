package com.wakeagenda.app.ui.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.domain.model.ReminderOptions
import com.wakeagenda.app.domain.model.ReminderUnit
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft

/** Unidades que se pueden elegir al suspender un aviso: minutos u horas. */
private val SNOOZE_UNITS = listOf(ReminderUnit.MINUTES, ReminderUnit.HOURS)

/** Contenido del selector «Suspender el aviso»: cantidad (Menos / Más) y unidad (minutos u horas). */
@Composable
fun SnoozePickerContent(initialMinutes: Int, onConfirm: (Int) -> Unit, onCancel: () -> Unit) {
    var count by rememberSaveable { mutableIntStateOf(initialMinutes.coerceIn(1, 99)) }
    var unitIndex by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val unit = SNOOZE_UNITS[unitIndex]
    val minutes = ReminderOptions.minutesOf(count, unit)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(
            tr("Suspender el aviso", "Snooze the alert", "Reporter le rappel", "Erinnerung verschieben", "Posticipa l’avviso", "通知をスヌーズ"),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            tr("¿Cuánto tiempo quieres suspenderlo?", "How long do you want to snooze it?", "Combien de temps veux-tu le reporter ?", "Wie lange möchtest du es verschieben?", "Per quanto tempo vuoi posticiparlo?", "どのくらいスヌーズしますか？"),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(28.dp))
                    .background(BlueSoft)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                IconButton(onClick = { count = (count - 1).coerceAtLeast(1) }, enabled = count > 1) {
                    Icon(Icons.Rounded.Remove, contentDescription = tr("Menos", "Less", "Moins", "Weniger", "Meno", "減らす"), tint = Blue)
                }
                Text(count.toString(), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                IconButton(onClick = { count = (count + 1).coerceAtMost(99) }, enabled = count < 99) {
                    Icon(Icons.Rounded.Add, contentDescription = tr("Más", "More", "Plus", "Mehr", "Più", "増やす"), tint = Blue)
                }
            }
            Box(Modifier.weight(1f)) {
                BigButton(
                    text = unit.label,
                    onClick = { menu = true },
                    style = ButtonStyle.Soft,
                    compact = true,
                    dropdown = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    SNOOZE_UNITS.forEachIndexed { i, u ->
                        DropdownMenuItem(text = { Text(u.label) }, onClick = { unitIndex = i; menu = false })
                    }
                }
            }
        }
        BigButton(
            text = tr("Suspender ", "Snooze ", "Reporter de ", "Verschieben um ", "Posticipa di ", "スヌーズ ") + "$count ${unit.label.lowercase()}",
            onClick = { onConfirm(minutes) },
            icon = Icons.Rounded.Snooze,
            style = ButtonStyle.Blue,
            modifier = Modifier.fillMaxWidth(),
        )
        BigButton(
            text = tr("Cancelar", "Cancel", "Annuler", "Abbrechen", "Annulla", "キャンセル"),
            onClick = onCancel,
            style = ButtonStyle.Soft,
            compact = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** El selector dentro de una ventana flotante. */
@Composable
fun SnoozePickerDialog(initialMinutes: Int, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        SoftCard { SnoozePickerContent(initialMinutes, onConfirm, onDismiss) }
    }
}
