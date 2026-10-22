package com.wakeagenda.app.ui.tv

import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.wakeagenda.app.tv.TvChannel
import com.wakeagenda.app.tv.TvChannelsResult
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.SearchField
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.matchesSearch

/**
 * Lista de canales de TV por ámbitos; al tocar uno se abre el reproductor a pantalla completa.
 * [onWatching] avisa de que se va a ver un canal (para callar la radio).
 */
@Composable
fun TvDialog(
    result: TvChannelsResult?,
    isPremium: Boolean,
    onGoPremium: () -> Unit,
    onWatching: () -> Unit,
    onDismiss: () -> Unit,
) {
    var playingName by rememberSaveable { mutableStateOf<String?>(null) }
    val playing = (result as? TvChannelsResult.Ready)?.ambits?.flatMap { it.channels }?.firstOrNull { it.name == playingName }
    if (playing != null) {
        TvPlayerDialog(playing, isPremium, onGoPremium, onClose = { playingName = null })
        return
    }
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Televisión", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                when (result) {
                    null -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    is TvChannelsResult.Error -> Text(
                        "No he podido cargar los canales. Comprueba tu conexión e inténtalo de nuevo." +
                            if (result.detail.isBlank()) "" else "\n(${result.detail})",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    is TvChannelsResult.Ready -> {
                        var open by rememberSaveable { mutableStateOf(result.ambits.firstOrNull()?.name) }
                        var query by rememberSaveable { mutableStateOf("") }
                        SearchField(query, { query = it }, "Buscar una cadena")
                        val startWatching = { channel: TvChannel ->
                            onWatching()
                            playingName = channel.name
                        }
                        Column(
                            Modifier.heightIn(max = 400.dp).scrollWithBar(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (query.isNotBlank()) {
                                val found = result.ambits.flatMap { it.channels }.distinctBy { it.name }.filter { matchesSearch(it.name, query) }
                                if (found.isEmpty()) {
                                    Text(
                                        "Ninguna cadena coincide con «${query.trim()}».",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 10.dp),
                                    )
                                }
                                found.forEach { channel -> ChannelRow(channel) { startWatching(channel) } }
                            } else {
                                result.ambits.forEach { ambit ->
                                    val expanded = open == ambit.name
                                    Row(
                                        Modifier.fillMaxWidth().clickable { open = if (expanded) null else ambit.name }.padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            "${ambit.name} (${ambit.channels.size})",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                    if (expanded) {
                                        ambit.channels.forEach { channel -> ChannelRow(channel) { startWatching(channel) } }
                                    }
                                }
                            }
                        }
                    }
                }
                BigButton("Cerrar", onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}

/** Reproductor de un canal a pantalla completa; si una emisión falla prueba la siguiente del canal. */
@Composable
private fun TvPlayerDialog(channel: TvChannel, isPremium: Boolean, onGoPremium: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val player = remember(channel.name) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
    }
    var message by remember(channel.name) { mutableStateOf<String?>("Conectando…") }
    var failed by remember(channel.name) { mutableStateOf(false) }
    DisposableEffect(player) {
        val queue = ArrayDeque(channel.urls)
        fun next(): Boolean {
            val url = queue.removeFirstOrNull() ?: return false
            player.setMediaItem(MediaItem.fromUri(url))
            player.playWhenReady = true
            player.prepare()
            return true
        }
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> if (!failed) message = "Conectando…"
                    Player.STATE_READY -> message = null
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (next()) return
                failed = true
                message = "No he podido reproducir este canal ahora mismo. (${error.errorCodeName})"
            }
        }
        player.addListener(listener)
        if (!next()) {
            failed = true
            message = "Este canal no tiene emisión disponible."
        }
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    val exo = player
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = exo
                        useController = true
                        keepScreenOn = true
                    }
                },
            )
            message?.let {
                Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!failed) CircularProgressIndicator(color = Color.White)
                    Text(it, color = Color.White, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
                }
            }
            // En horizontal (pantalla completa) la TV es Premium: el canal sigue sonando detrás del aviso.
            if (landscape && !isPremium) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            "Ver la tele en horizontal es Premium",
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            "Gira el móvil a vertical para seguir viéndola gratis.",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        BigButton("Pásate a Premium", onGoPremium, Modifier.widthIn(max = 360.dp).fillMaxWidth(), ButtonStyle.Orange, compact = true)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(channel.name, color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, "Cerrar el canal", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}

@Composable
private fun ChannelRow(channel: TvChannel, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.LiveTv, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(26.dp))
        Text(
            channel.name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}
