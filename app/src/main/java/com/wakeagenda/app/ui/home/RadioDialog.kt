package com.wakeagenda.app.ui.home

import com.wakeagenda.app.i18n.tr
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
import androidx.compose.material.icons.rounded.Star
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import com.wakeagenda.app.data.prefs.Favorites
import com.wakeagenda.app.ui.components.FavoriteStar
import com.wakeagenda.app.ui.theme.Amber

/**
 * Emisoras principales del país; [stations] null si aún no hay lista para esa zona.
 * [favorites] son los nombres de las emisoras marcadas con la estrella; salen también en una sección propia arriba.
 */
@Composable
fun RadioDialog(
    stations: List<RadioStation>?,
    state: RadioState,
    favorites: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onPlay: (RadioStation) -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Radio", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                RadioContent(stations, state, favorites, onToggleFavorite, onPlay, onStop)
                BigButton(tr(
                    "Cerrar",
                    "Close",
                    "Fermer",
                    "Schließen",
                    "Chiudi",
                ), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}

/**
 * Vista de radio (búsqueda, favoritas y lista de emisoras), reutilizable dentro del diálogo
 * [RadioDialog] o embebida en una pantalla (pestaña «Ocio»).
 */
@Composable
fun RadioContent(
    stations: List<RadioStation>?,
    state: RadioState,
    favorites: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onPlay: (RadioStation) -> Unit,
    onStop: () -> Unit,
) {
    val listScroll = rememberScrollState()
    if (stations == null) {
                    Text(
                        tr(
                            "Por ahora solo tengo emisoras de España, Francia, Alemania e Italia.",
                            "For now I only have stations from Spain, France, Germany and Italy.",
                            "Pour l’instant, je n’ai que des stations d’Espagne, de France, d’Allemagne et d’Italie.",
                            "Im Moment habe ich nur Sender aus Spanien, Frankreich, Deutschland und Italien.",
                            "Per ora ho solo emittenti da Spagna, Francia, Germania e Italia.",
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    var query by rememberSaveable { mutableStateOf("") }
                    com.wakeagenda.app.ui.components.SearchField(query, { query = it }, tr(
                        "Buscar una emisora",
                        "Search for a station",
                        "Rechercher une station",
                        "Sender suchen",
                        "Cerca un’emittente",
                    ))
                    val shown = stations.filter { com.wakeagenda.app.ui.components.matchesSearch(it.name + " " + it.tagline, query) }
                    val favoriteStations = if (query.isBlank()) Favorites.pick(stations, favorites) { it.name } else emptyList()
                    if (shown.isEmpty()) {
                        Text(
                            tr(
                                "Ninguna emisora coincide con «${query.trim()}».",
                                "No station matches “${query.trim()}”.",
                                "Aucune station ne correspond à «\u00A0${query.trim()}\u00A0».",
                                "Kein Sender passt zu „${query.trim()}“.",
                                "Nessuna emittente corrisponde a «${query.trim()}».",
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(
                        Modifier.heightIn(max = 380.dp).scrollWithBar(listScroll),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (favoriteStations.isNotEmpty()) {
                            RadioSectionTitle(tr("Favoritas", "Favorites", "Favorites", "Favoriten", "Preferite"), favorite = true)
                            favoriteStations.forEach { station ->
                                StationRow(station, state, true, { onToggleFavorite(station.name) }, onPlay, onStop)
                            }
                            RadioSectionTitle(tr(
                                "Todas las emisoras",
                                "All stations",
                                "Toutes les stations",
                                "Alle Sender",
                                "Tutte le emittenti",
                            ), favorite = false)
                        }
                        shown.forEach { station ->
                            StationRow(station, state, station.name in favorites, { onToggleFavorite(station.name) }, onPlay, onStop)
                        }
                    }
                    Text(
                        tr(
                            "Toca una emisora para escucharla sin salir de la app. Toca la estrella para guardarla en Favoritas.",
                            "Tap a station to listen without leaving the app. Tap the star to save it to Favorites.",
                            "Touche une station pour l’écouter sans quitter l’appli. Touche l’étoile pour l’ajouter aux favoris.",
                            "Tippe auf einen Sender, um ihn zu hören, ohne die App zu verlassen. Tippe auf den Stern, um ihn zu den Favoriten hinzuzufügen.",
                            "Tocca un’emittente per ascoltarla senza uscire dall’app. Tocca la stella per salvarla tra i preferiti.",
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
    }
}

@Composable
private fun RadioSectionTitle(title: String, favorite: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (favorite) {
            Icon(Icons.Rounded.Star, null, tint = Amber, modifier = Modifier.padding(end = 8.dp).size(26.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

/** Una emisora: tocar la fila la sintoniza o la para; la estrella de la derecha la marca como favorita. */
@Composable
private fun StationRow(
    station: RadioStation,
    state: RadioState,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onPlay: (RadioStation) -> Unit,
    onStop: () -> Unit,
) {
    val current = state.station == station.name && state.status != RadioStatus.Idle && state.status != RadioStatus.Stopped
    val status = if (current) state.status else RadioStatus.Idle
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .clickable { if (current && status != RadioStatus.Error) onStop() else onPlay(station) }
                .padding(vertical = 8.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                when (status) {
                    RadioStatus.Loading -> CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
                    RadioStatus.Playing -> Icon(Icons.Rounded.Stop, tr(
                        "Parar ${station.name}",
                        "Stop ${station.name}",
                        "Arrêter ${station.name}",
                        "${station.name} stoppen",
                        "Ferma ${station.name}",
                    ), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                    else -> Icon(Icons.Rounded.PlayArrow, tr(
                        "Escuchar ${station.name}",
                        "Listen to ${station.name}",
                        "Écouter ${station.name}",
                        "${station.name} hören",
                        "Ascolta ${station.name}",
                    ), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(station.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                val sub = when (status) {
                    RadioStatus.Playing -> tr("Sonando ahora", "Playing now", "En lecture maintenant", "Läuft gerade", "In riproduzione ora")
                    RadioStatus.Loading -> tr("Conectando…", "Connecting…", "Connexion…", "Verbinde …", "Connessione…")
                    RadioStatus.Error -> state.message ?: tr(
                        "No se puede reproducir",
                        "Cannot play",
                        "Lecture impossible",
                        "Kann nicht abgespielt werden",
                        "Impossibile riprodurre",
                    )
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
        FavoriteStar(isFavorite, station.name, onToggleFavorite)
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
