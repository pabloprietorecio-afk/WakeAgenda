package com.wakeagenda.app.ui.home

import com.wakeagenda.app.ui.components.scrollWithBar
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.ui.graphics.vector.ImageVector
import com.wakeagenda.app.morning.RadioKind
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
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
                    var query by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
                    com.wakeagenda.app.ui.components.SearchField(query, { query = it }, "Buscar una emisora")
                    val shown = stations.filter { com.wakeagenda.app.ui.components.matchesSearch(it.name + " " + it.tagline, query) }
                    if (shown.isEmpty()) {
                        Text(
                            "Ninguna emisora coincide con «${query.trim()}».",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(
                        Modifier.heightIn(max = 380.dp).scrollWithBar(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        shown.forEach { station ->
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
                                Icon(
                                    kindIcon(station.kind), null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 6.dp).size(26.dp),
                                )
                            }
                        }
                    }
                    Text(
                        "Toca una emisora para escucharla sin salir de la app.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BigButton("Cerrar", onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}

/** Icono según el tipo de cadena: música, información, tertulia, deporte, radio pública o clásica. */
private fun kindIcon(kind: RadioKind): ImageVector = when (kind) {
    RadioKind.Music -> Icons.Rounded.MusicNote
    RadioKind.News -> Icons.Rounded.Newspaper
    RadioKind.Talk -> Icons.Rounded.Mic
    RadioKind.Sports -> Icons.Rounded.SportsSoccer
    RadioKind.Public -> Icons.Rounded.AccountBalance
    RadioKind.Classical -> Icons.Rounded.Piano
}
