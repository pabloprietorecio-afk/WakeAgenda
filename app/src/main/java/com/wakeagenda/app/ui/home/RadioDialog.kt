package com.wakeagenda.app.ui.home

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.morning.RadioState
import com.wakeagenda.app.morning.RadioStation
import com.wakeagenda.app.morning.RadioStatus
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard

/** Emisoras principales del país; [stations] null si aún no hay lista para esa zona. */
@Composable
fun RadioDialog(
    stations: List<RadioStation>?,
    state: RadioState,
    onPlay: (RadioStation) -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Radio", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                if (stations == null) {
                    Text(
                        "Por ahora solo tengo emisoras de España.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(
                        Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        stations.forEach { station ->
                            val current = state.station == station.name && state.status != RadioStatus.Idle && state.status != RadioStatus.Stopped
                            val status = if (current) state.status else RadioStatus.Idle
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { if (current && status != RadioStatus.Error) onStop() else onPlay(station) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                                    when (status) {
                                        RadioStatus.Loading -> CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                                        RadioStatus.Playing -> Icon(Icons.Rounded.Stop, "Parar ${station.name}", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                                        else -> Icon(Icons.Rounded.PlayArrow, "Escuchar ${station.name}", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                                    }
                                }
                                Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                                    Text(station.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                    val sub = when (status) {
                                        RadioStatus.Playing -> "Sonando ahora"
                                        RadioStatus.Loading -> "Conectando…"
                                        RadioStatus.Error -> state.message ?: "No se puede reproducir"
                                        else -> station.tagline
                                    }
                                    Text(
                                        sub,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (status == RadioStatus.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(station.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }) {
                                    Icon(Icons.Rounded.Language, "Abrir la web de ${station.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    }
                    Text(
                        "Toca una emisora para escucharla aquí. El icono del globo abre su web.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BigButton("Cerrar", onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}
