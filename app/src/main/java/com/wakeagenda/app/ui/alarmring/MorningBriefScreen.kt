package com.wakeagenda.app.ui.alarmring

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.foundation.layout.Box
import com.wakeagenda.app.ui.components.VoiceToggle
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
    onToggleVoice: () -> Unit = {},
) {
    AppBackground(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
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

            Spacer(Modifier.height(24.dp))
            BigButton(
                text = "EMPEZAR EL DÍA",
                onClick = onClose,
                icon = Icons.Rounded.Check,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        VoiceToggle(
            voiceOn, onToggleVoice,
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 8.dp, end = 20.dp),
        )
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
                "¿Quieres oír las noticias?",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton("SÍ", { onNews(true) }, Modifier.weight(1f), ButtonStyle.Green, Icons.Rounded.Check)
                BigButton("NO", { onNews(false) }, Modifier.weight(1f), ButtonStyle.Soft, Icons.Rounded.Close)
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
                    Text("Titulares", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    val context = androidx.compose.ui.platform.LocalContext.current
                    state.headlines.forEach { item ->
                        val url = item.url
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .then(
                                    if (url != null) Modifier.clickable {
                                        runCatching {
                                            context.startActivity(
                                                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                            )
                                        }
                                    } else Modifier,
                                )
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(item.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            if (url != null) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Abrir la noticia",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 10.dp).size(22.dp),
                                )
                            }
                        }
                    }
                    Text("Toca una noticia para abrirla en el navegador.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
