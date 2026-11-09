package com.wakeagenda.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.i18n.tr

/** Aviso de una función Premium: qué es y un botón grande para verla (o «Ahora no»). */
@Composable
fun PremiumHintDialog(title: String, text: String, onGoPremium: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BigButton(
                    text = tr("Ver Premium", "See Premium", "Voir Premium", "Premium ansehen", "Vedi Premium", "Premium を見る"),
                    onClick = onGoPremium,
                    icon = Icons.Rounded.WorkspacePremium,
                    style = ButtonStyle.Blue,
                    modifier = Modifier.fillMaxWidth(),
                )
                BigButton(
                    text = tr("Ahora no", "Not now", "Pas maintenant", "Nicht jetzt", "Non ora", "今はしない"),
                    onClick = onDismiss,
                    style = ButtonStyle.Soft,
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
