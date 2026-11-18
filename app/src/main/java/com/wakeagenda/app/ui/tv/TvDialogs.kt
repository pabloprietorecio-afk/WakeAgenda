package com.wakeagenda.app.ui.tv

import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.components.scrollWithBar
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.ComponentDialog
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.ui.AspectRatioFrameLayout
import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import com.wakeagenda.app.ui.premium.findActivity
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.flow.first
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
import android.content.Intent
import android.net.Uri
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
    initialChannel: String? = null,
) {
    Dialog(onDismissRequest = onDismiss) {
        SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr(
                    "Televisión",
                    "Television",
                    "Télévision",
                    "Fernsehen",
                    "Televisione",
                    "テレビ",
                ), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                TvContent(result, isPremium, favorites, onToggleFavorite, onGoPremium, onWatching, initialChannel)
                BigButton(tr(
                    "Cerrar",
                    "Close",
                    "Fermer",
                    "Schließen",
                    "Chiudi",
                    "閉じる",
                ), onDismiss, Modifier.fillMaxWidth(), ButtonStyle.Orange, compact = true)
            }
        }
    }
}

/**
 * Vista de TV (búsqueda, favoritos y canales por ámbito) con el reproductor a pantalla completa
 * al elegir un canal. Reutilizable dentro del diálogo [TvDialog] o embebida en una pantalla
 * (pestaña «Ocio»).
 */
@Composable
fun TvContent(
    result: TvChannelsResult?,
    isPremium: Boolean,
    favorites: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onGoPremium: () -> Unit,
    onWatching: () -> Unit,
    /** Canal pedido por voz («pon La 1»): se pone en cuanto llega la lista; si no está, se busca por su nombre. */
    initialChannel: String? = null,
) {
    var playingName by rememberSaveable { mutableStateOf<String?>(null) }
    var initialDone by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val listScroll = rememberScrollState()
    var openChosen by rememberSaveable { mutableStateOf(false) }
    var openName by rememberSaveable { mutableStateOf<String?>(null) }
    // Grupos Nacional e Internacional: plegados al abrir la TV.
    var nationalOpen by rememberSaveable { mutableStateOf(false) }
    var intlOpen by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var intlHint by remember { mutableStateOf(false) }
    if (intlHint) {
        com.wakeagenda.app.ui.components.PremiumHintDialog(
            title = tr("TV internacional", "International TV", "TV internationale", "Internationales Fernsehen", "TV internazionale", "海外のテレビ"),
            text = tr(
                "Los canales internacionales (Euronews, CNN, NHK World, Al Jazeera, TVE Internacional…) son una función Premium.",
                "International channels (Euronews, CNN, NHK World, Al Jazeera, TVE Internacional…) are a Premium feature.",
                "Les chaînes internationales (Euronews, CNN, NHK World, Al Jazeera, TVE Internacional…) sont une fonction Premium.",
                "Internationale Sender (Euronews, CNN, NHK World, Al Jazeera, TVE Internacional …) sind eine Premium-Funktion.",
                "I canali internazionali (Euronews, CNN, NHK World, Al Jazeera, TVE Internacional…) sono una funzione Premium.",
                "海外のチャンネル（Euronews、CNN、NHK World、Al Jazeera、TVE Internacional など）は Premium の機能です。",
            ),
            onGoPremium = { intlHint = false; onGoPremium() },
            onDismiss = { intlHint = false },
        )
    }
    val playing = (result as? TvChannelsResult.Ready)?.ambits?.flatMap { it.channels }?.firstOrNull { it.name == playingName }
    if (playing != null) {
        TvPlayerDialog(playing, isPremium, onGoPremium, onClose = { playingName = null })
        return
    }
    when (result) {
                    null -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    is TvChannelsResult.Error -> Text(
                        tr(
                            "No he podido cargar los canales. Comprueba tu conexión e inténtalo de nuevo.",
                            "Could not load the channels. Check your connection and try again.",
                            "Impossible de charger les chaînes. Vérifie ta connexion et réessaie.",
                            "Die Sender konnten nicht geladen werden. Prüfe deine Verbindung und versuche es erneut.",
                            "Impossibile caricare i canali. Controlla la connessione e riprova.",
                            "チャンネルを読み込めませんでした。接続を確認してもう一度お試しください。",
                        ) +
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
                        SearchField(query, { query = it }, tr(
                            "Buscar una cadena",
                            "Search for a channel",
                            "Rechercher une chaîne",
                            "Sender suchen",
                            "Cerca un canale",
                            "チャンネルを検索",
                        ))
                        // Canales internacionales: Premium (los que también están en la lista de España siguen libres).
                        val lockedNames = if (isPremium) emptySet() else {
                            result.ambits.filter { it.international }.flatMap { it.channels }.map { it.name }.toSet() -
                                result.ambits.filter { !it.international }.flatMap { it.channels }.map { it.name }.toSet()
                        }
                        val startWatching = { channel: TvChannel ->
                            if (channel.name in lockedNames) {
                                intlHint = true
                            } else {
                                onWatching()
                                // Sin emisión directa (Mediaset): se abre su web fuera de la app; el visor integrado no pinta el vídeo.
                                if (channel.webOnly) openInBrowser(context, channel.web) else playingName = channel.name
                            }
                        }
                        if (initialChannel != null && !initialDone) {
                            androidx.compose.runtime.LaunchedEffect(initialChannel) {
                                initialDone = true
                                val wanted = channelKey(initialChannel)
                                val target = allChannels.firstOrNull { channelKey(it.name) == wanted }
                                    ?: allChannels.firstOrNull { channelKey(it.name).startsWith(wanted) }
                                if (target != null) startWatching(target) else query = initialChannel
                            }
                        }
                        Column(
                            Modifier.heightIn(max = 400.dp).scrollWithBar(listScroll),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (query.isNotBlank()) {
                                val found = allChannels.filter { matchesSearch(it.name, query) }
                                if (found.isEmpty()) {
                                    Text(
                                        tr(
                                            "Ninguna cadena coincide con «${query.trim()}».",
                                            "No channel matches “${query.trim()}”.",
                                            "Aucune chaîne ne correspond à «\u00A0${query.trim()}\u00A0».",
                                            "Kein Sender passt zu „${query.trim()}“.",
                                            "Nessun canale corrisponde a «${query.trim()}».",
                                            "「${query.trim()}」に一致するチャンネルはありません。",
                                        ),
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
                                    SectionHeader(tr(
                                        "Favoritos (${favoriteChannels.size})",
                                        "Favorites (${favoriteChannels.size})",
                                        "Favoris (${favoriteChannels.size})",
                                        "Favoriten (${favoriteChannels.size})",
                                        "Preferiti (${favoriteChannels.size})",
                                        "お気に入り（${favoriteChannels.size}）",
                                    ), expanded, favorite = true) { toggleSection(FAVORITES_KEY) }
                                    if (expanded) {
                                        favoriteChannels.forEach { channel ->
                                            ChannelRow(channel, true, { onToggleFavorite(channel.name) }) { startWatching(channel) }
                                        }
                                    }
                                }
                                // Dos grupos plegables (plegados al abrir): Nacional e Internacional; dentro, sus secciones.
                                val groups = listOf(
                                    Triple(false, result.ambits.filter { !it.international }, Icons.Rounded.Flag),
                                    Triple(true, result.ambits.filter { it.international }, Icons.Rounded.Public),
                                )
                                groups.forEach { (international, ambits, icon) ->
                                    if (ambits.isEmpty()) return@forEach
                                    val groupOpen = if (international) intlOpen else nationalOpen
                                    val count = ambits.flatMap { it.channels }.distinctBy { it.name }.size
                                    com.wakeagenda.app.ui.components.CollapsibleGroupHeader(
                                        title = if (international) tr("Internacional", "International", "International", "International", "Internazionale", "海外")
                                        else tr("Nacional", "Spain", "Espagne", "Spanien", "Spagna", "スペイン"),
                                        subtitle = tr("$count canales", "$count channels", "$count chaînes", "$count Sender", "$count canali", "${count} チャンネル") +
                                            if (international && !isPremium) " · Premium" else "",
                                        expanded = groupOpen,
                                        icon = icon,
                                        onClick = { if (international) intlOpen = !intlOpen else nationalOpen = !nationalOpen },
                                    )
                                    if (groupOpen) {
                                        Column(Modifier.padding(start = 10.dp)) {
                                            ambits.forEach { ambit ->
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
                                }
                            }
                        }
                        Text(
                            tr(
                                "Toca la estrella para guardar un canal en Favoritos.",
                                "Tap the star to save a channel to Favorites.",
                                "Touche l’étoile pour ajouter une chaîne aux favoris.",
                                "Tippe auf den Stern, um einen Sender zu den Favoriten hinzuzufügen.",
                                "Tocca la stella per salvare un canale tra i preferiti.",
                                "星をタップするとチャンネルをお気に入りに保存できます。",
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
    }

/** Nombre de canal comparable: sin mayúsculas, tildes, espacios ni signos («La 1» = «la1», «laSexta» = «lasexta»). */
private fun channelKey(name: String): String =
    java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "")
        .lowercase(java.util.Locale.ROOT)
        .filter { it.isLetterOrDigit() }

/**
 * Mantiene vivo el reproductor mientras se gira el móvil: al girar, Android recrea la pantalla y, sin esto,
 * el canal se cortaba y volvía a «Conectando…». Se crea con el contexto de la aplicación (no retiene ninguna
 * pantalla) y se libera al cerrar el canal; si tras un giro nadie lo recoge en unos segundos, se libera solo.
 */
private object TvPlayerHolder {
    private var channelName: String? = null
    private var player: ExoPlayer? = null

    /** Emisiones del canal que quedan por probar si la actual falla. */
    val pending = ArrayDeque<String>()

    /** Aviso cuando ya no queda ninguna emisión que probar (sobrevive al giro). */
    var failure: String? = null

    private val handler = Handler(Looper.getMainLooper())
    private val releaseIfOrphan = Runnable { release() }

    /** Sube cada vez que se para la tele desde el aviso del sistema: la ventana del canal se cierra sola. */
    val closeRequests = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Datos del canal para el aviso multimedia (título, línea de debajo y carátula). */
    private var metadata: androidx.media3.common.MediaMetadata? = null

    /** Emisión [url] del canal actual, con sus datos para el aviso. */
    fun item(url: String): MediaItem =
        MediaItem.Builder().setUri(url).apply { metadata?.let { setMediaMetadata(it) } }.build()

    /** «Parar» desde el aviso, los auriculares o la pantalla de bloqueo. */
    private fun stopFromNotification() {
        player?.stop()
        com.wakeagenda.app.morning.PlaybackHub.setTv(null)
        closeRequests.value = closeRequests.value + 1
    }

    /** El reproductor del canal y si es nuevo (hay que empezar a reproducir) o sigue del giro anterior. */
    fun acquire(context: Context, channel: TvChannel): Pair<ExoPlayer, Boolean> {
        handler.removeCallbacks(releaseIfOrphan)
        val current = player
        if (current != null && channelName == channel.name) return current to false
        release()
        val created = ExoPlayer.Builder(context.applicationContext)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            // Con la app minimizada o la pantalla apagada sigue sonando sin que se corte la red.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player = created
        channelName = channel.name
        pending.addAll(channel.urls)
        val art = runCatching { com.wakeagenda.app.morning.MediaArtwork.from(context).png(tv = true) }.getOrNull()
        metadata = androidx.media3.common.MediaMetadata.Builder()
            .setTitle(channel.name)
            .setArtist("TV · WakeAgenda")
            .apply { art?.let { setArtworkData(it, androidx.media3.common.MediaMetadata.PICTURE_TYPE_FRONT_COVER) } }
            .build()
        // Aviso del sistema con reproducir/pausar y parar mientras la tele está puesta (también con la app minimizada).
        com.wakeagenda.app.morning.PlaybackHub.setTv(com.wakeagenda.app.morning.LivePlayer(created, onStop = { stopFromNotification() }), channel.name)
        com.wakeagenda.app.morning.PlaybackService.start(context)
        return created to true
    }

    /** La pantalla se está recreando por un giro: se conserva el canal para la nueva. */
    fun keepForRotation() {
        handler.removeCallbacks(releaseIfOrphan)
        handler.postDelayed(releaseIfOrphan, 5_000)
    }

    fun release() {
        handler.removeCallbacks(releaseIfOrphan)
        com.wakeagenda.app.morning.PlaybackHub.setTv(null)
        player?.release()
        player = null
        metadata = null
        channelName = null
        pending.clear()
        failure = null
    }
}

/**
 * Reproductor de un canal en una ventana propia que ocupa TODA la pantalla del móvil (también la zona de la
 * cámara y las barras del sistema). En horizontal es inmersivo: se ocultan las barras y el vídeo llega a los
 * bordes; deslizando desde el borde vuelven a aparecer. Si una emisión falla prueba la siguiente del canal.
 *
 * No usa el Dialog de Compose: su ventana se dimensiona como un diálogo flotante y, en horizontal con Android 15
 * o posterior, quedaba más alta que la zona visible, de modo que se perdía la parte de abajo del vídeo.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun TvPlayerDialog(channel: TvChannel, isPremium: Boolean, onGoPremium: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val (player, isNew) = remember(channel.name) { TvPlayerHolder.acquire(context, channel) }
    val connecting = tr("Conectando…", "Connecting…", "Connexion…", "Verbinde …", "Connessione…", "接続中…")
    var failed by remember(channel.name) { mutableStateOf(TvPlayerHolder.failure != null) }
    var message by remember(channel.name) {
        mutableStateOf(TvPlayerHolder.failure ?: if (!isNew && player.playbackState == Player.STATE_READY) null else connecting)
    }
    // Los controles propios (nombre, llenar pantalla, cerrar) aparecen y se ocultan a la vez que los del vídeo.
    var controlsVisible by remember { mutableStateOf(true) }
    // En horizontal: ver la imagen entera (con franjas negras si hace falta) o llenar toda la pantalla recortando bordes.
    var fillScreen by rememberSaveable { mutableStateOf(false) }

    // La app va en vertical; la TV a pantalla completa deja girar el móvil para verla en horizontal mientras está abierta.
    // Además, con un canal abierto la pantalla no se apaga sola (también en la ventana de la app, por si el reproductor
    // se oculta un instante al girar).
    DisposableEffect(Unit) {
        com.wakeagenda.app.ScreenRotation.allow(true)
        val hostWindow = context.findActivity()?.window
        hostWindow?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            hostWindow?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (context.findActivity()?.isChangingConfigurations != true) com.wakeagenda.app.ScreenRotation.allow(false)
        }
    }

    // Si se para desde el aviso del sistema, se cierra el canal (al volver a la app ya no está abierto).
    LaunchedEffect(channel.name) {
        val start = TvPlayerHolder.closeRequests.value
        TvPlayerHolder.closeRequests.first { it != start }
        onClose()
    }

    DisposableEffect(player) {
        fun next(): Boolean {
            val url = TvPlayerHolder.pending.removeFirstOrNull() ?: return false
            player.setMediaItem(TvPlayerHolder.item(url))
            player.playWhenReady = true
            player.prepare()
            return true
        }
        fun fail(text: String) {
            failed = true
            message = text
            TvPlayerHolder.failure = text
        }
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> if (!failed) message = tr("Conectando…", "Connecting…", "Connexion…", "Verbinde …", "Connessione…", "接続中…")
                    Player.STATE_READY -> message = null
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (next()) return
                fail(tr(
                    "No he podido reproducir este canal ahora mismo. (${error.errorCodeName})",
                    "Could not play this channel right now. (${error.errorCodeName})",
                    "Impossible de lire cette chaîne pour le moment. (${error.errorCodeName})",
                    "Dieser Sender kann gerade nicht abgespielt werden. (${error.errorCodeName})",
                    "Impossibile riprodurre questo canale al momento. (${error.errorCodeName})",
                    "今はこのチャンネルを再生できません。（${error.errorCodeName}）",
                ))
            }
        }
        player.addListener(listener)
        if (isNew && !next()) {
            fail(tr(
                "Este canal no tiene emisión disponible.",
                "This channel has no stream available.",
                "Aucun flux n’est disponible pour cette chaîne.",
                "Für diesen Sender ist kein Stream verfügbar.",
                "Questo canale non ha uno stream disponibile.",
                "このチャンネルには利用できる配信がありません。",
            ))
        }
        onDispose {
            player.removeListener(listener)
            // Al girar el móvil la pantalla se recrea: el canal sigue sonando y la nueva ventana lo retoma.
            if (context.findActivity()?.isChangingConfigurations == true) TvPlayerHolder.keepForRotation() else TvPlayerHolder.release()
        }
    }

    FullScreenWindow(immersive = landscape, onClose = onClose) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                // En vertical el vídeo y su barra de control no se meten bajo las barras del sistema;
                // en horizontal (inmersivo) el vídeo llega hasta los bordes.
                modifier = if (landscape) Modifier.fillMaxSize() else Modifier.fillMaxSize().safeDrawingPadding(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = true
                        keepScreenOn = true
                        setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
                            controlsVisible = visibility == View.VISIBLE
                        })
                    }
                },
                update = { view ->
                    view.resizeMode = if (landscape && fillScreen) {
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    } else {
                        AspectRatioFrameLayout.RESIZE_MODE_FIT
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
            val premiumGate = landscape && !isPremium
            if (premiumGate) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.safeDrawingPadding().padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            tr(
                                "Ver la tele en horizontal es Premium",
                                "Watching TV in landscape is Premium",
                                "Regarder la télé en mode paysage est réservé à Premium",
                                "Fernsehen im Querformat ist Premium",
                                "Guardare la TV in orizzontale è Premium",
                                "横向きでのテレビ視聴は Premium の機能です",
                            ),
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            tr(
                                "Gira el móvil a vertical para seguir viéndola gratis.",
                                "Turn your phone upright to keep watching for free.",
                                "Remets ton téléphone à la verticale pour continuer à regarder gratuitement.",
                                "Halte dein Handy aufrecht, um weiterhin kostenlos zu schauen.",
                                "Metti il telefono in verticale per continuare a guardare gratis.",
                                "スマホを縦向きにすると無料で見続けられます。",
                            ),
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        BigButton(tr(
                            "Pásate a Premium",
                            "Go Premium",
                            "Passe à Premium",
                            "Hol dir Premium",
                            "Passa a Premium",
                            "Premium にする",
                        ), onGoPremium, Modifier.widthIn(max = 360.dp).fillMaxWidth(), ButtonStyle.Orange, compact = true)
                    }
                }
            }
            AnimatedVisibility(
                visible = controlsVisible || message != null || premiumGate,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        channel.name,
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (landscape && isPremium) {
                        OverlayPill(
                            icon = if (fillScreen) Icons.Rounded.AspectRatio else Icons.Rounded.ZoomOutMap,
                            label = if (fillScreen) {
                                tr("Ver entera", "Show all", "Voir en entier", "Ganz zeigen", "Vedi intera", "すべて表示")
                            } else {
                                tr("Llenar pantalla", "Fill screen", "Remplir l’écran", "Bild füllen", "Riempi schermo", "画面いっぱいに表示")
                            },
                            onClick = { fillScreen = !fillScreen },
                        )
                    }
                    Surface(
                        onClick = onClose,
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.5f),
                        contentColor = Color.White,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier.size(56.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Close, tr(
                                "Cerrar el canal",
                                "Close the channel",
                                "Fermer la chaîne",
                                "Sender schließen",
                                "Chiudi il canale",
                                "チャンネルを閉じる",
                            ), modifier = Modifier.size(32.dp))
                        }
                    }
                }
            }
        }
    }
}

/** Botón grande en forma de píldora para los controles sobre el vídeo. */
@Composable
private fun OverlayPill(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.5f),
        contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
        modifier = Modifier.heightIn(min = 56.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, null, modifier = Modifier.size(26.dp))
            Text(label, style = MaterialTheme.typography.titleSmall)
        }
    }
}

/**
 * Ventana a pantalla completa de verdad, encima de la app: ocupa todo el móvil, dibuja también bajo las barras y la
 * cámara, y con [immersive] oculta las barras del sistema (vuelven deslizando desde el borde). Atrás llama a [onClose].
 * Hereda tema, idioma y demás del árbol de Compose que la abre.
 */
@Composable
private fun FullScreenWindow(immersive: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val parentComposition = rememberCompositionContext()
    val currentContent by rememberUpdatedState(content)
    val currentOnClose by rememberUpdatedState(onClose)
    val dialog = remember(context) {
        ComponentDialog(context, android.R.style.Theme_Black_NoTitleBar).apply {
            val window = window!!
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            window.isNavigationBarContrastEnforced = false
            // Mientras se ve un canal, la pantalla no se apaga ni el móvil se bloquea solo.
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            setContentView(
                ComposeView(context).apply {
                    setParentCompositionContext(parentComposition)
                    setContent { currentContent() }
                },
            )
        }
    }
    DisposableEffect(dialog) {
        dialog.setOnDismissListener { currentOnClose() }
        dialog.show()
        onDispose {
            // Se cierra por código (giro del móvil o canal cerrado): no es el usuario quien lo cierra.
            dialog.setOnDismissListener(null)
            dialog.dismiss()
        }
    }
    LaunchedEffect(dialog, immersive) {
        val window = dialog.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, window.decorView).apply {
            // Iconos claros sobre el fondo negro del vídeo.
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            if (immersive) {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            } else {
                show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

/** Abre la web oficial del canal en el navegador (o en su app si Android la asocia a ese enlace). */
private fun openInBrowser(context: android.content.Context, url: String?) {
    if (url == null) return
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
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
            Icon(if (channel.webOnly) Icons.Rounded.Public else Icons.Rounded.LiveTv, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(26.dp))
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
