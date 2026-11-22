package com.wakeagenda.app.ui.home

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.Surface
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.wakeagenda.app.morning.NewsResult
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.NewsItemRow
import com.wakeagenda.app.ui.components.SoftCard

/** Titulares de portada de tu zona; [result] null mientras se descargan. */
@Composable
fun NewsDialog(
    result: NewsResult?,
    readingIndex: Int,
    radioStations: List<com.wakeagenda.app.morning.RadioStation>?,
    tvChannels: com.wakeagenda.app.tv.TvChannelsResult?,
    onLoadTv: () -> Unit,
    favoriteTv: Set<String>,
    onToggleFavoriteTv: (String) -> Unit,
    favoriteRadio: Set<String>,
    onToggleFavoriteRadio: (String) -> Unit,
    onWatchTv: () -> Unit,
    isPremium: Boolean,
    onGoPremium: () -> Unit,
    radioState: com.wakeagenda.app.morning.RadioState,
    onPlayRadio: (com.wakeagenda.app.morning.RadioStation) -> Unit,
    onStopRadio: () -> Unit,
    onToggleRead: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showRadio by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var showTv by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var showPodcast by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (showPodcast) {
        com.wakeagenda.app.ui.podcast.PodcastDialog(onDismiss = { showPodcast = false })
    }
    // Mientras se ve la TV no se dibuja Noticias: tras girar el móvil quedaría por encima del vídeo.
    if (showTv) {
        com.wakeagenda.app.ui.tv.TvDialog(
            tvChannels, isPremium, favoriteTv, onToggleFavoriteTv, onGoPremium,
            onWatching = onWatchTv, onDismiss = { showTv = false },
        )
        return
    }
    if (showRadio) {
        RadioDialog(
            radioStations, radioState, favoriteRadio, onToggleFavoriteRadio, onPlayRadio, onStopRadio,
            onDismiss = { showRadio = false },
            isPremium = isPremium,
            onGoPremium = onGoPremium,
        )
    }
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr(
                        "Noticias",
                        "News",
                        "Actualités",
                        "Nachrichten",
                        "Notizie",
                        "ニュース",
                    ), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    if (result is NewsResult.Headlines) {
                        val reading = readingIndex >= 0
                        Surface(
                            onClick = onToggleRead,
                            shape = CircleShape,
                            color = Color.Transparent,
                            shadowElevation = 3.dp,
                            modifier = Modifier.size(46.dp),
                        ) {
                            Box(
                                Modifier.background(Brush.linearGradient(if (reading) listOf(Color(0xFFEF6B5B), Color(0xFFD6402F)) else listOf(Color(0xFF5B8DEF), Color(0xFF3A57D6)))),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    if (reading) Icons.Rounded.Stop else Icons.Rounded.RecordVoiceOver,
                                    contentDescription = if (reading) tr(
                                        "Parar la lectura",
                                        "Stop reading",
                                        "Arrêter la lecture",
                                        "Vorlesen beenden",
                                        "Interrompi la lettura",
                                        "読み上げを停止",
                                    ) else tr(
                                        "Leer las noticias en voz alta",
                                        "Read the news aloud",
                                        "Lire les actualités à voix haute",
                                        "Nachrichten vorlesen",
                                        "Leggi le notizie ad alta voce",
                                        "ニュースを読み上げる",
                                    ),
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                    }
                }
                when (result) {
                    null -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    is NewsResult.Unavailable -> Text(result.message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    is NewsResult.Headlines -> Column(
                        Modifier.heightIn(max = 420.dp).scrollWithBar(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        result.items.forEachIndexed { index, item -> NewsItemRow(item, highlighted = index == readingIndex) }
                        Text(
                            tr(
                                "Toca una noticia para abrirla en el navegador.",
                                "Tap a story to open it in your browser.",
                                "Touche un article pour l’ouvrir dans ton navigateur.",
                                "Tippe auf eine Meldung, um sie im Browser zu öffnen.",
                                "Tocca una notizia per aprirla nel browser.",
                                "記事をタップするとブラウザで開きます。",
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton("Radio", { showRadio = true }, Modifier.weight(1f), ButtonStyle.Blue, Icons.Rounded.Podcasts, compact = true)
                    BigButton("TV", {
                        onLoadTv()
                        showTv = true
                    }, Modifier.weight(1f), ButtonStyle.Green, Icons.Rounded.Tv, compact = true)
                }
                BigButton(
                    tr("Pódcasts", "Podcasts", "Podcasts", "Podcasts", "Podcast", "ポッドキャスト"),
                    { showPodcast = true },
                    Modifier.fillMaxWidth(),
                    ButtonStyle.Soft,
                    Icons.Rounded.Headphones,
                    compact = true,
                )
                BigButton(tr(
                    "Cerrar",
                    "Close",
                    "Fermer",
                    "Schließen",
                    "Chiudi",
                    "閉じる",
                ), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, Icons.Rounded.Close, compact = true)
            }
        }
    }
}
