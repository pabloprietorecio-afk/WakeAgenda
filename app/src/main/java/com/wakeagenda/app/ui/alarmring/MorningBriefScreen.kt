package com.wakeagenda.app.ui.alarmring

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.foundation.layout.Box
import com.wakeagenda.app.ui.components.TalkingLipsButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wakeagenda.app.morning.MorningUiState
import com.wakeagenda.app.morning.NewsPhase
import com.wakeagenda.app.ui.components.AppBackground
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.WeatherBadge
import com.wakeagenda.app.ui.theme.Amber

/** Resumen del día que aparece al apagar la alarma: tiempo, primer evento, frase y noticias (L-V). */
@Composable
fun MorningBriefScreen(
    state: MorningUiState,
    onNews: (Boolean) -> Unit,
    onClose: () -> Unit,
    voiceOn: Boolean = true,
    onStopVoice: () -> Unit = {},
    radioStations: List<com.wakeagenda.app.morning.RadioStation>? = null,
    radioState: com.wakeagenda.app.morning.RadioState = com.wakeagenda.app.morning.RadioState(),
    onPlayRadio: (com.wakeagenda.app.morning.RadioStation) -> Unit = {},
    onStopRadio: () -> Unit = {},
    onRestartRadio: () -> Unit = {},
    tvChannels: com.wakeagenda.app.tv.TvChannelsResult? = null,
    onLoadTv: () -> Unit = {},
    onWatchTv: () -> Unit = {},
    favoriteTv: Set<String> = emptySet(),
    onToggleFavoriteTv: (String) -> Unit = {},
    favoriteRadio: Set<String> = emptySet(),
    onToggleFavoriteRadio: (String) -> Unit = {},
    isPremium: Boolean = false,
    onGoPremium: () -> Unit = {},
) {
    var showTv by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (showTv) {
        com.wakeagenda.app.ui.tv.TvDialog(
            tvChannels, isPremium, favoriteTv, onToggleFavoriteTv, onGoPremium,
            onWatching = onWatchTv, onDismiss = { showTv = false },
        )
    }
    var showRadio by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (showRadio) {
        com.wakeagenda.app.ui.home.RadioDialog(
            radioStations, radioState, favoriteRadio, onToggleFavoriteRadio, onPlayRadio, onStopRadio,
            onDismiss = { showRadio = false },
            isPremium = isPremium,
            onGoPremium = onGoPremium,
        )
    }
    AppBackground(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .scrollWithBar(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            val code = state.weatherCode
            if (code != null) {
                WeatherBadge(code = code, tempC = state.tempC, iconSize = 96.dp, big = true)
            } else {
                Icon(
                    Icons.Rounded.WbSunny,
                    contentDescription = null,
                    tint = Amber,
                    modifier = Modifier.size(96.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                state.greeting,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))

            if (state.loading) {
                CircularProgressIndicator()
            } else {
                SoftCard {
                    Text(
                        state.summary,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                state.phrase?.let { phrase ->
                    Spacer(Modifier.height(12.dp))
                    AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically { it / 2 }) {
                        SoftCard {
                            Text(
                                phrase,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                NewsSection(state, onNews)
            }

            Spacer(Modifier.height(16.dp))
            com.wakeagenda.app.ui.home.RadioStrip(radioState, onStop = onStopRadio, onRestart = onRestartRadio)
            Spacer(Modifier.height(8.dp))
            BigButton(
                text = tr("RADIO", "RADIO", "RADIO", "RADIO", "RADIO", "ラジオ"),
                onClick = { showRadio = true },
                icon = Icons.Rounded.Radio,
                style = ButtonStyle.Blue,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            BigButton(
                text = "TV",
                onClick = {
                    onLoadTv()
                    showTv = true
                },
                icon = Icons.Rounded.LiveTv,
                style = ButtonStyle.Green,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            BigButton(
                text = tr("EMPEZAR EL DÍA", "START THE DAY", "COMMENCER LA JOURNÉE", "TAG STARTEN", "INIZIA LA GIORNATA", "一日を始める"),
                onClick = onClose,
                icon = Icons.Rounded.Check,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // Los labios solo aparecen mientras la voz lee el resumen o las noticias; al pulsarlos se calla.
        if (voiceOn && (state.speaking || state.newsPhase == NewsPhase.READING)) {
            TalkingLipsButton(
                onStopVoice,
                Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 8.dp, end = 20.dp),
            )
        }
        }
    }
}

@Composable
private fun NewsSection(state: MorningUiState, onNews: (Boolean) -> Unit) {
    when (state.newsPhase) {
        NewsPhase.HIDDEN -> Unit
        NewsPhase.ASKING -> {
            Spacer(Modifier.height(16.dp))
            Text(
                tr(
                    "¿Quieres oír las noticias?",
                    "Want to hear the news?",
                    "Veux-tu écouter les actualités\u00A0?",
                    "Möchtest du die Nachrichten hören?",
                    "Vuoi ascoltare le notizie?",
                    "ニュースを聞きますか？",
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton(tr("SÍ", "YES", "OUI", "JA", "SÌ", "はい"), { onNews(true) }, Modifier.weight(1f), ButtonStyle.Green, Icons.Rounded.Check)
                BigButton(tr("NO", "NO", "NON", "NEIN", "NO", "いいえ"), { onNews(false) }, Modifier.weight(1f), ButtonStyle.Soft, Icons.Rounded.Close)
            }
        }
        NewsPhase.LOADING -> {
            Spacer(Modifier.height(16.dp))
            CircularProgressIndicator()
        }
        NewsPhase.UNAVAILABLE -> {
            Spacer(Modifier.height(16.dp))
            SoftCard {
                Text(state.newsMessage.orEmpty(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        NewsPhase.READING, NewsPhase.DONE -> {
            Spacer(Modifier.height(16.dp))
            SoftCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr(
                        "Titulares",
                        "Headlines",
                        "À la une",
                        "Schlagzeilen",
                        "Titoli",
                        "主なニュース",
                    ), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    state.headlines.forEach { item -> com.wakeagenda.app.ui.components.NewsItemRow(item) }
                    Text(tr(
                        "Toca una noticia para abrirla en el navegador.",
                        "Tap a story to open it in your browser.",
                        "Touche un article pour l’ouvrir dans ton navigateur.",
                        "Tippe auf eine Meldung, um sie im Browser zu öffnen.",
                        "Tocca una notizia per aprirla nel browser.",
                        "記事をタップするとブラウザで開きます。",
                    ), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
