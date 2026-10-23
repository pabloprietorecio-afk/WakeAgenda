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
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Star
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
import android.content.Intent
import android.net.Uri
import android.view.View
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.wakeagenda.app.tv.TvChannel
import com.wakeagenda.app.tv.TvChannelsResult
import com.wakeagenda.app.data.prefs.Favorites
import com.wakeagenda.app.ui.components.BigButton
import com.wakeagenda.app.ui.components.ButtonStyle
import com.wakeagenda.app.ui.components.FavoriteStar
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.components.SearchField
import com.wakeagenda.app.ui.components.SoftCard
import com.wakeagenda.app.ui.components.matchesSearch

/** Clave de la sección «Favoritos» del menú (no puede coincidir con el nombre de un ámbito real). */
private const val FAVORITES_KEY = "★favoritos"

/**
 * Lista de canales de TV por ámbitos; al tocar uno se abre el reproductor a pantalla completa.
 * [onWatching] avisa de que se va a ver un canal (para callar la radio).
 * [favorites] son los nombres de los canales marcados con la estrella; salen también en una sección propia arriba.
 */
@Composable
fun TvDialog(
    result: TvChannelsResult?,
    isPremium: Boolean,
    favorites: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onGoPremium: () -> Unit,
    onWatching: () -> Unit,
    onDismiss: () -> Unit,
) {
    var playingName by rememberSaveable { mutableStateOf<String?>(null) }
    // Lo que dice «dónde estaba» en el menú vive aquí, fuera del diálogo de la lista: al abrir el
    // reproductor esa lista deja de dibujarse y, si el estado viviera dentro, se perdería.
    val listScroll = rememberScrollState()
    var openChosen by rememberSaveable { mutableStateOf(false) }
    var openName by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val playing = (result as? TvChannelsResult.Ready)?.ambits?.flatMap { it.channels }?.firstOrNull { it.name == playingName }
    if (playing != null) {
        if (playing.webOnly) TvWebDialog(playing, onClose = { playingName = null })
        else TvPlayerDialog(playing, isPremium, onGoPremium, onClose = { playingName = null })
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
                        val allChannels = result.ambits.flatMap { it.channels }.distinctBy { it.name }
                        val favoriteChannels = Favorites.pick(allChannels, favorites) { it.name }
                        // Sin haber elegido nada: los favoritos abiertos si los hay; si no, el primer ámbito.
                        val open = when {
                            openChosen -> openName
                            favoriteChannels.isNotEmpty() -> FAVORITES_KEY
                            else -> result.ambits.firstOrNull()?.name
                        }
                        val toggleSection = { key: String ->
                            openChosen = true
                            openName = if (open == key) null else key
                        }
                        SearchField(query, { query = it }, "Buscar una cadena")
                        val startWatching = { channel: TvChannel ->
                            onWatching()
                            playingName = channel.name
                        }
                        Column(
                            Modifier.heightIn(max = 400.dp).scrollWithBar(listScroll),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (query.isNotBlank()) {
                                val found = allChannels.filter { matchesSearch(it.name, query) }
                                if (found.isEmpty()) {
                                    Text(
                                        "Ninguna cadena coincide con «${query.trim()}».",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 10.dp),
                                    )
                                }
                                found.forEach { channel ->
                                    ChannelRow(channel, channel.name in favorites, { onToggleFavorite(channel.name) }) { startWatching(channel) }
                                }
                            } else {
                                if (favoriteChannels.isNotEmpty()) {
                                    val expanded = open == FAVORITES_KEY
                                    SectionHeader("Favoritos (${favoriteChannels.size})", expanded, favorite = true) { toggleSection(FAVORITES_KEY) }
                                    if (expanded) {
                                        favoriteChannels.forEach { channel ->
                                            ChannelRow(channel, true, { onToggleFavorite(channel.name) }) { startWatching(channel) }
                                        }
                                    }
                                }
                                result.ambits.forEach { ambit ->
                                    val expanded = open == ambit.name
                                    SectionHeader("${ambit.name} (${ambit.channels.size})", expanded, favorite = false) { toggleSection(ambit.name) }
                                    if (expanded) {
                                        ambit.channels.forEach { channel ->
                                            ChannelRow(channel, channel.name in favorites, { onToggleFavorite(channel.name) }) { startWatching(channel) }
                                        }
                                    }
                                }
                            }
                        }
                        Text(
                            "Toca la estrella para guardar un canal en Favoritos.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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

/**
 * Canal sin emisión directa (p. ej. Mediaset): se muestra su web oficial de directo dentro de la app.
 * Si la web no cargara o no dejara ver, el botón de la esquina la abre en el navegador.
 */
@Composable
private fun TvWebDialog(channel: TvChannel, onClose: () -> Unit) {
    val context = LocalContext.current
    val url = channel.web ?: return
    var loading by remember(channel.name) { mutableStateOf(true) }
    // Vídeo a pantalla completa que pide la propia web (botón de pantalla completa del reproductor).
    var fullscreenView by remember(channel.name) { mutableStateOf<View?>(null) }
    var fullscreenDone by remember(channel.name) { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    val leaveFullscreen = {
        fullscreenView = null
        fullscreenDone?.onCustomViewHidden()
        fullscreenDone = null
    }
    Dialog(
        onDismissRequest = { if (fullscreenView != null) leaveFullscreen() else onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                modifier = Modifier.fillMaxSize().statusBarsPadding().padding(top = 56.dp),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        keepScreenOn = true
                        // Capa por hardware: sin ella, en algunos móviles el vídeo se queda en negro y solo se oye.
                        setLayerType(View.LAYER_TYPE_HARDWARE, null)
                        webChromeClient = object : WebChromeClient() {
                            // Los directos de Mediaset llevan contenido protegido (DRM): hay que permitirlo para que se vea.
                            override fun onPermissionRequest(request: PermissionRequest) {
                                val allowed = request.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }.toTypedArray()
                                if (allowed.isNotEmpty()) request.grant(allowed) else request.deny()
                            }

                            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                                fullscreenView = view
                                fullscreenDone = callback
                            }

                            override fun onHideCustomView() {
                                fullscreenView = null
                                fullscreenDone = null
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                loading = false
                            }
                        }
                        loadUrl(url)
                    }
                },
                onRelease = { web ->
                    web.stopLoading()
                    web.destroy()
                },
            )
            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
            fullscreenView?.let { video ->
                AndroidView(factory = { video }, modifier = Modifier.fillMaxSize().background(Color.Black))
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(channel.name, color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                IconButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) {
                    Icon(Icons.Rounded.Public, "Abrir ${channel.name} en el navegador", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = { if (fullscreenView != null) leaveFullscreen() else onClose() }) {
                    Icon(Icons.Rounded.Close, "Cerrar el canal", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}

/** Cabecera desplegable de un grupo de canales; la de Favoritos lleva una estrella. */
@Composable
private fun SectionHeader(title: String, expanded: Boolean, favorite: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (favorite) {
            Icon(Icons.Rounded.Star, null, tint = Amber, modifier = Modifier.padding(end = 8.dp).size(26.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = MaterialTheme.colorScheme.primary)
    }
}

/** Un canal: tocar el nombre lo abre; la estrella de la derecha lo marca o desmarca como favorito. */
@Composable
private fun ChannelRow(channel: TvChannel, isFavorite: Boolean, onToggleFavorite: () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clickable(onClick = onClick).padding(vertical = 15.dp, horizontal = 4.dp),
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
        FavoriteStar(isFavorite, channel.name, onToggleFavorite)
    }
}
