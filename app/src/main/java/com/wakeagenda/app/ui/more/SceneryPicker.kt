package com.wakeagenda.app.ui.more

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.scenery.SceneSpec
import com.wakeagenda.app.scenery.Scenery
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SceneryPreview
import com.wakeagenda.app.ui.components.SoftCard

/**
 * Elegir el paisaje de fondo con vistas previas. «Automático» (el de serie) usa el más adecuado para «Mi ciudad»;
 * los demás lo fijan a mano.
 */
@Composable
fun SceneryPickerDialog(
    detected: SceneSpec?,
    manual: Scenery?,
    onPick: (Scenery?) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        SoftCard(Modifier.fillMaxWidth(0.94f)) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Landscape, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    Text(
                        tr("Paisaje de fondo", "Background scenery", "Paysage de fond", "Hintergrundlandschaft", "Paesaggio di sfondo", "背景の風景"),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
                Text(
                    tr(
                        "De serie se elige solo, según «Mi ciudad».",
                        "By default it's chosen for you, from «My city».",
                        "Par défaut, il est choisi selon « Ma ville ».",
                        "Standardmäßig passend zu „Meine Stadt“.",
                        "Di serie si sceglie da solo, in base a «La mia città».",
                        "標準では「私の都市」をもとに自動で選ばれます。",
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val auto = detected ?: SceneSpec.DEFAULT
                SceneryOption(
                    scene = auto,
                    title = tr("Automático", "Automatic", "Automatique", "Automatisch", "Automatico", "自動"),
                    subtitle = if (detected != null) {
                        tr("Recomendado · ahora: ", "Recommended · now: ", "Recommandé · actuel : ", "Empfohlen · jetzt: ", "Consigliato · ora: ", "おすすめ · 現在：") + detected.scenery.label
                    } else {
                        tr(
                            "Elige «Mi ciudad» para ajustarlo",
                            "Choose «My city» to tailor it",
                            "Choisis « Ma ville » pour l’adapter",
                            "Wähle „Meine Stadt“, um es anzupassen",
                            "Scegli «La mia città» per adattarlo",
                            "「私の都市」を選ぶと最適化されます",
                        )
                    },
                    selected = manual == null,
                    previewHeight = 96.dp,
                    icon = true,
                    onClick = { onPick(null) },
                )
                Scenery.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { s ->
                            SceneryOption(
                                scene = SceneSpec.manual(s, detected?.terrain),
                                title = s.label,
                                subtitle = null,
                                selected = manual == s,
                                previewHeight = 78.dp,
                                onClick = { onPick(s) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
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

@Composable
private fun SceneryOption(
    scene: SceneSpec,
    title: String,
    subtitle: String?,
    selected: Boolean,
    previewHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Boolean = false,
) {
    val primary = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .border(if (selected) 3.dp else 1.dp, if (selected) primary else MaterialTheme.colorScheme.outline, shape)
            .clickable(role = Role.RadioButton, onClick = onClick),
    ) {
        Box {
            SceneryPreview(scene, Modifier.fillMaxWidth().height(previewHeight))
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = tr("Elegido", "Selected", "Choisi", "Ausgewählt", "Scelto", "選択中"), tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = primary, modifier = Modifier.size(22.dp).padding(end = 6.dp))
            }
            Column {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
