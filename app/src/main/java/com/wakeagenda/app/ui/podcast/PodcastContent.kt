package com.wakeagenda.app.ui.podcast

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wakeagenda.app.i18n.LanguageManager
import com.wakeagenda.app.i18n.appLocale
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.podcast.DownloadStatus
import com.wakeagenda.app.podcast.EpisodeDownload
import com.wakeagenda.app.podcast.Podcast
import com.wakeagenda.app.podcast.PodcastCountries
import com.wakeagenda.app.podcast.PodcastDownloads
import com.wakeagenda.app.podcast.PodcastEpisode
import com.wakeagenda.app.podcast.PodcastFiles
import com.wakeagenda.app.podcast.PodcastSettings
import com.wakeagenda.app.podcast.PodcastFavorites
import com.wakeagenda.app.podcast.PodcastLoad
import com.wakeagenda.app.podcast.PodcastPlayer
import com.wakeagenda.app.podcast.PodcastService
import com.wakeagenda.app.podcast.PodcastState
import com.wakeagenda.app.podcast.PodcastStatus
import com.wakeagenda.app.ui.components.FavoriteStar
import com.wakeagenda.app.ui.components.RemoteImage
import com.wakeagenda.app.ui.components.SearchField
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Morado de los pódcasts (el mismo tono en claro y oscuro, con texto blanco encima). */
internal val PodcastPurple = Color(0xFF8E5CF7)
internal val PodcastPurpleDeep = Color(0xFF6A3FD6)

@HiltViewModel
class PodcastViewModel @Inject constructor(
    private val service: PodcastService,
    private val player: PodcastPlayer,
    private val favoritesStore: PodcastFavorites,
    private val downloadsStore: PodcastDownloads,
    private val settings: PodcastSettings,
    userPrefs: com.wakeagenda.app.data.prefs.UserPrefs,
) : ViewModel() {
    /** País de la app: el del idioma, o el de tu casa si allí se habla ese idioma. Sale el primero en las banderas. */
    val homeStorefront: String = PodcastService.storefront(LanguageManager.currentOrDefault(), userPrefs.homePlace.value?.countryCode)

    /** País de los destacados y del buscador, elegido con las banderas (sea cual sea el idioma de la app). */
    private val _country = MutableStateFlow(settings.country ?: homeStorefront)
    val country: StateFlow<String> = _country
    private val storefront: String get() = _country.value
    private var featuredJob: Job? = null

    val downloads: StateFlow<Map<String, EpisodeDownload>> = downloadsStore.items
    val wifiOnly: StateFlow<Boolean> = settings.wifiOnly

    private val _featured = MutableStateFlow<PodcastLoad<List<Podcast>>>(PodcastLoad.Loading)
    val featured: StateFlow<PodcastLoad<List<Podcast>>> = _featured

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query
    private val _results = MutableStateFlow<PodcastLoad<List<Podcast>>?>(null)
    val results: StateFlow<PodcastLoad<List<Podcast>>?> = _results
    private var searchJob: Job? = null

    private val _selected = MutableStateFlow<Podcast?>(null)
    val selected: StateFlow<Podcast?> = _selected
    private val _episodes = MutableStateFlow<PodcastLoad<List<PodcastEpisode>>>(PodcastLoad.Loading)
    val episodes: StateFlow<PodcastLoad<List<PodcastEpisode>>> = _episodes

    val playing: StateFlow<PodcastState> = player.state
    val favorites: StateFlow<List<Podcast>> = favoritesStore.list

    init {
        loadFeatured()
    }

    fun loadFeatured() {
        if (_featured.value is PodcastLoad.Ready) return
        _featured.value = PodcastLoad.Loading
        val code = storefront
        featuredJob?.cancel()
        featuredJob = viewModelScope.launch {
            _featured.value = runCatching { service.featured(code) }
                .fold({ PodcastLoad.Ready(it) }, { PodcastLoad.Failed(networkError()) })
        }
    }

    /** Cambia el país de los destacados (y del buscador); se recuerda para la próxima vez. */
    fun setCountry(code: String) {
        val c = code.lowercase()
        if (c == _country.value) return
        _country.value = c
        settings.country = c
        _featured.value = PodcastLoad.Failed("")
        loadFeatured()
        if (_query.value.isNotBlank()) setQuery(_query.value, immediate = true)
    }

    fun download(episode: PodcastEpisode) {
        val podcast = _selected.value ?: player.state.value.podcast ?: return
        downloadsStore.download(podcast, episode)
    }

    fun download(podcast: Podcast, episode: PodcastEpisode) = downloadsStore.download(podcast, episode)

    /** Cancela o borra la descarga; si es lo que suena, sigue sonando desde internet. */
    fun deleteDownload(audioUrl: String) {
        player.releaseLocal(audioUrl)
        downloadsStore.delete(audioUrl)
    }

    fun setWifiOnly(value: Boolean) = downloadsStore.setWifiOnly(value)
    fun downloadsBytes(): Long = downloadsStore.totalBytes()

    /** Pone un episodio descargado desde la lista de descargas (con su pódcast, aunque no esté abierto). */
    fun playDownloaded(item: EpisodeDownload) = player.play(item.podcast, item.episode)

    fun retryFeatured() {
        _featured.value = PodcastLoad.Failed("")
        loadFeatured()
    }

    /** Busca mientras se escribe (con una pausa breve, para no buscar letra a letra). */
    fun setQuery(text: String, immediate: Boolean = false) {
        _query.value = text
        searchJob?.cancel()
        if (text.isBlank()) {
            _results.value = null
            return
        }
        _results.value = PodcastLoad.Loading
        searchJob = viewModelScope.launch {
            if (!immediate) delay(450)
            _results.value = runCatching { service.search(text, storefront) }
                .fold({ PodcastLoad.Ready(it) }, { PodcastLoad.Failed(networkError()) })
        }
    }

    fun open(podcast: Podcast) {
        _selected.value = podcast
        _episodes.value = PodcastLoad.Loading
        viewModelScope.launch {
            _episodes.value = runCatching { service.episodes(podcast.feedUrl) }
                .fold({ PodcastLoad.Ready(it) }, {
                    PodcastLoad.Failed(
                        tr(
                            "No he podido leer los episodios de este pódcast.",
                            "I couldn't load this podcast's episodes.",
                            "Je n’ai pas pu charger les épisodes de ce podcast.",
                            "Die Folgen dieses Podcasts konnten nicht geladen werden.",
                            "Non è stato possibile caricare gli episodi di questo podcast.",
                            "このポッドキャストのエピソードを読み込めませんでした。",
                        ),
                    )
                })
        }
    }

    fun close() {
        _selected.value = null
    }

    fun play(episode: PodcastEpisode) {
        val podcast = _selected.value ?: player.state.value.podcast ?: return
        player.play(podcast, episode)
    }

    fun togglePlay() = player.togglePlay()
    fun seekBy(ms: Long) = player.seekBy(ms)
    fun seekTo(ms: Long) = player.seekTo(ms)
    fun stop() = player.stop()
    fun savedPositionMs(episode: PodcastEpisode): Long = player.savedPositionMs(episode)

    fun isFavorite(podcast: Podcast): Boolean = favoritesStore.isFavorite(podcast)
    fun toggleFavorite(podcast: Podcast) = favoritesStore.toggle(podcast)

    private fun networkError() = tr(
        "No he podido conectar con el directorio de pódcasts. Revisa la conexión e inténtalo otra vez.",
        "I couldn't reach the podcast directory. Check your connection and try again.",
        "Impossible de joindre l’annuaire de podcasts. Vérifie ta connexion et réessaie.",
        "Das Podcast-Verzeichnis ist nicht erreichbar. Prüfe die Verbindung und versuch es noch einmal.",
        "Impossibile raggiungere l’elenco dei podcast. Controlla la connessione e riprova.",
        "ポッドキャストの一覧に接続できませんでした。接続を確認してもう一度お試しください。",
    )
}

/**
 * Pódcasts: buscador libre (cualquier programa del catálogo de Apple Podcasts), «Mis pódcasts» (los de la estrella) y
 * los destacados del idioma de la app. Al tocar uno salen sus episodios; al tocar un episodio suena dentro de la app y
 * arriba aparece el reproductor (pausa, −15 s, +30 s, barra y parar). Sigue sonando con el móvil bloqueado.
 *
 * [modifier] debe limitar la altura (en una pestaña, `weight(1f)`; en una ventana, `heightIn(max = …)`): la lista se
 * desplaza dentro. [initialQuery]: búsqueda pedida por voz («pon el pódcast de historia»).
 */
@Composable
fun PodcastContent(
    modifier: Modifier = Modifier,
    initialQuery: String? = null,
    viewModel: PodcastViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val featured by viewModel.featured.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val episodes by viewModel.episodes.collectAsStateWithLifecycle()
    val playing by viewModel.playing.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val country by viewModel.country.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val wifiOnly by viewModel.wifiOnly.collectAsStateWithLifecycle()
    var showCountries by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<EpisodeDownload?>(null) }
    if (showCountries) {
        CountryPickerDialog(
            selected = country,
            onPick = {
                viewModel.setCountry(it)
                showCountries = false
            },
            onDismiss = { showCountries = false },
        )
    }
    confirmDelete?.let { item ->
        DeleteDownloadDialog(
            item = item,
            onConfirm = {
                viewModel.deleteDownload(item.episode.audioUrl)
                confirmDelete = null
            },
            onDismiss = { confirmDelete = null },
        )
    }
    /** Toque en el botón de descarga de un episodio: descargar, cancelar, reintentar o (si ya está) preguntar si se borra. */
    val onDownloadTap: (Podcast?, PodcastEpisode) -> Unit = { pod, ep ->
        val d = downloads[ep.audioUrl]
        when {
            d == null -> if (pod != null) viewModel.download(pod, ep) else viewModel.download(ep)
            d.status == DownloadStatus.Done -> confirmDelete = d
            d.status == DownloadStatus.Failed -> viewModel.download(d.podcast, d.episode)
            else -> viewModel.deleteDownload(ep.audioUrl)
        }
    }
    LaunchedEffect(initialQuery) {
        if (!initialQuery.isNullOrBlank()) {
            viewModel.close()
            viewModel.setQuery(initialQuery, immediate = true)
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (playing.episode != null) {
            NowPlaying(
                state = playing,
                onToggle = viewModel::togglePlay,
                onBack = { viewModel.seekBy(-com.wakeagenda.app.podcast.PodcastPlayer.SEEK_BACK_MS) },
                onForward = { viewModel.seekBy(com.wakeagenda.app.podcast.PodcastPlayer.SEEK_FORWARD_MS) },
                onSeek = viewModel::seekTo,
                onStop = viewModel::stop,
                onOpen = { playing.podcast?.let(viewModel::open) },
            )
        }
        val podcast = selected
        if (podcast != null) {
            EpisodesView(
                podcast = podcast,
                load = episodes,
                playing = playing,
                isFavorite = favorites.any { it.feedUrl == podcast.feedUrl },
                onToggleFavorite = { viewModel.toggleFavorite(podcast) },
                savedPosition = viewModel::savedPositionMs,
                downloads = downloads,
                onDownload = { onDownloadTap(podcast, it) },
                onPlay = viewModel::play,
                onBack = viewModel::close,
                onRetry = { viewModel.open(podcast) },
            )
        } else {
            SearchField(
                value = query,
                onValueChange = { viewModel.setQuery(it) },
                placeholder = tr("Buscar pódcasts…", "Search podcasts…", "Rechercher des podcasts…", "Podcasts suchen …", "Cerca podcast…", "ポッドキャストを検索…"),
            )
            CountryRow(
                home = viewModel.homeStorefront,
                selected = country,
                onPick = viewModel::setCountry,
                onMore = { showCountries = true },
            )
            val listState = rememberLazyListState()
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                if (query.isNotBlank()) {
                    when (val r = results) {
                        null, PodcastLoad.Loading -> item { Loading() }
                        is PodcastLoad.Failed -> item { Failed(r.message) { viewModel.setQuery(query, immediate = true) } }
                        is PodcastLoad.Ready -> {
                            if (r.value.isEmpty()) {
                                item {
                                    Hint(tr(
                                        "No he encontrado pódcasts con «$query».",
                                        "No podcasts found for “$query”.",
                                        "Aucun podcast trouvé pour « $query ».",
                                        "Keine Podcasts für „$query“ gefunden.",
                                        "Nessun podcast trovato per «$query».",
                                        "「$query」のポッドキャストは見つかりませんでした。",
                                    ))
                                }
                            }
                            items(r.value, key = { "r" + it.feedUrl }) { p ->
                                PodcastRow(p, favorites.any { it.feedUrl == p.feedUrl }, { viewModel.open(p) }, { viewModel.toggleFavorite(p) })
                            }
                        }
                    }
                } else {
                    if (downloads.isNotEmpty()) {
                        item(key = "dl-head") {
                            DownloadsHeader(
                                count = downloads.values.count { it.status == DownloadStatus.Done },
                                bytes = remember(downloads) { viewModel.downloadsBytes() },
                                wifiOnly = wifiOnly,
                                onWifiOnly = viewModel::setWifiOnly,
                            )
                        }
                        items(downloads.values.toList(), key = { "dl" + it.episode.audioUrl }) { d ->
                            DownloadRow(
                                item = d,
                                playingNow = playing.episode?.audioUrl == d.episode.audioUrl && (playing.status == PodcastStatus.Playing || playing.status == PodcastStatus.Loading),
                                startedMs = viewModel.savedPositionMs(d.episode),
                                onPlay = {
                                    if (playing.episode?.audioUrl == d.episode.audioUrl) viewModel.togglePlay() else viewModel.playDownloaded(d)
                                },
                                onAction = { onDownloadTap(d.podcast, d.episode) },
                            )
                        }
                    }
                    if (favorites.isNotEmpty()) {
                        item { SectionLabel(tr("Mis pódcasts", "My podcasts", "Mes podcasts", "Meine Podcasts", "I miei podcast", "マイポッドキャスト")) }
                        items(favorites, key = { "f" + it.feedUrl }) { p ->
                            PodcastRow(p, true, { viewModel.open(p) }, { viewModel.toggleFavorite(p) })
                        }
                    }
                    item { SectionLabel(featuredTitle(country)) }
                    when (val f = featured) {
                        PodcastLoad.Loading -> item { Loading() }
                        is PodcastLoad.Failed -> item { Failed(f.message, viewModel::retryFeatured) }
                        is PodcastLoad.Ready -> items(f.value.filter { p -> favorites.none { it.feedUrl == p.feedUrl } }, key = { "d" + it.feedUrl }) { p ->
                            PodcastRow(p, false, { viewModel.open(p) }, { viewModel.toggleFavorite(p) })
                        }
                    }
                    item {
                        Text(
                            tr(
                                "Lista y buscador: Apple Podcasts. Los episodios suenan desde el servidor de cada pódcast.",
                                "List and search: Apple Podcasts. Episodes play from each podcast’s own server.",
                                "Liste et recherche : Apple Podcasts. Les épisodes sont lus depuis le serveur de chaque podcast.",
                                "Liste und Suche: Apple Podcasts. Die Folgen kommen vom Server des jeweiligen Podcasts.",
                                "Elenco e ricerca: Apple Podcasts. Gli episodi arrivano dal server di ogni podcast.",
                                "一覧と検索：Apple Podcasts。エピソードは各番組のサーバーから再生します。",
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/** «Lo más escuchado en España» (o el país de la tienda elegida). */
private fun featuredTitle(storefront: String): String {
    val country = PodcastCountries.flag(storefront) + " " + PodcastCountries.name(storefront, appLocale())
    return tr(
        "Lo más escuchado en $country",
        "Top podcasts in $country",
        "Les plus écoutés en $country",
        "Am meisten gehört in $country",
        "I più ascoltati in $country",
        "$country で人気",
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = PodcastPurple) }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
}

@Composable
private fun Failed(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Surface(onClick = onRetry, shape = RoundedCornerShape(20.dp), color = PodcastPurple.copy(alpha = 0.14f), contentColor = PodcastPurple) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(tr("Reintentar", "Try again", "Réessayer", "Erneut versuchen", "Riprova", "再試行"), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun PodcastRow(podcast: Podcast, isFavorite: Boolean, onClick: () -> Unit, onToggleFavorite: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RemoteImage(
            url = podcast.artworkUrl,
            size = 56.dp,
            shape = RoundedCornerShape(12.dp),
            background = PodcastPurple.copy(alpha = 0.14f),
            placeholder = Icons.Rounded.Podcasts,
            placeholderTint = PodcastPurple,
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                podcast.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(podcast.author.takeIf { it.isNotBlank() }, podcast.genre).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FavoriteStar(isFavorite, podcast.title, onToggleFavorite)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.EpisodesView(
    podcast: Podcast,
    load: PodcastLoad<List<PodcastEpisode>>,
    playing: PodcastState,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    savedPosition: (PodcastEpisode) -> Long,
    downloads: Map<String, EpisodeDownload>,
    onDownload: (PodcastEpisode) -> Unit,
    onPlay: (PodcastEpisode) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
) {
    androidx.activity.compose.BackHandler(onBack = onBack)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = tr("Volver a la lista", "Back to the list", "Retour à la liste", "Zurück zur Liste", "Torna all’elenco", "一覧に戻る"),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            RemoteImage(
                url = podcast.artworkUrl,
                size = 64.dp,
                shape = RoundedCornerShape(14.dp),
                background = PodcastPurple.copy(alpha = 0.14f),
                placeholder = Icons.Rounded.Podcasts,
                placeholderTint = PodcastPurple,
            )
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(podcast.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (podcast.author.isNotBlank()) {
                    Text(podcast.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            FavoriteStar(isFavorite, podcast.title, onToggleFavorite)
        }
    }
    when (load) {
        PodcastLoad.Loading -> Loading()
        is PodcastLoad.Failed -> Failed(load.message, onRetry)
        is PodcastLoad.Ready -> {
            if (load.value.isEmpty()) {
                Hint(tr("Este pódcast no tiene episodios de audio.", "This podcast has no audio episodes.", "Ce podcast n’a pas d’épisodes audio.", "Dieser Podcast hat keine Audiofolgen.", "Questo podcast non ha episodi audio.", "このポッドキャストには音声エピソードがありません。"))
            }
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 8.dp),
            ) {
                items(load.value, key = { it.audioUrl }) { ep ->
                    EpisodeRow(
                        episode = ep,
                        current = playing.episode?.audioUrl == ep.audioUrl,
                        playingNow = playing.episode?.audioUrl == ep.audioUrl && (playing.status == PodcastStatus.Playing || playing.status == PodcastStatus.Loading),
                        startedMs = savedPosition(ep),
                        download = downloads[ep.audioUrl],
                        onDownload = { onDownload(ep) },
                        onPlay = { onPlay(ep) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: PodcastEpisode,
    current: Boolean,
    playingNow: Boolean,
    startedMs: Long,
    download: EpisodeDownload?,
    onDownload: () -> Unit,
    onPlay: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (current) PodcastPurple.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onPlay)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                episode.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (current) PodcastPurple else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                episode.publishedMillis?.let { dateText(it) },
                episode.durationSeconds?.let { durationText(it * 1000L) },
                startedMs.takeIf { it > 0 && !current }?.let {
                    tr("a medias (${durationText(it)})", "in progress (${durationText(it)})", "en cours (${durationText(it)})", "angefangen (${durationText(it)})", "in corso (${durationText(it)})", "途中（${durationText(it)}）")
                },
            ).joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            if (download != null) {
                Text(
                    downloadStatusText(download),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (download.status == DownloadStatus.Failed) MaterialTheme.colorScheme.error else PodcastPurple,
                    maxLines = 1,
                )
            }
            if (episode.description.isNotBlank()) {
                Text(
                    episode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        DownloadButton(download, onDownload)
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(PodcastPurple, PodcastPurpleDeep))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (playingNow) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playingNow) tr("Pausar", "Pause", "Pause", "Pause", "Pausa", "一時停止") else tr("Escuchar", "Play", "Écouter", "Abspielen", "Ascolta", "再生"),
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

/** Reproductor de arriba: carátula, episodio, −15 s, ▶/❚❚, +30 s, barra de progreso y ✕ para quitarlo. */
@Composable
private fun NowPlaying(
    state: PodcastState,
    onToggle: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onSeek: (Long) -> Unit,
    onStop: () -> Unit,
    onOpen: () -> Unit,
) {
    val episode = state.episode ?: return
    Surface(shape = RoundedCornerShape(20.dp), color = PodcastPurple.copy(alpha = 0.12f)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RemoteImage(
                    url = episode.imageUrl ?: state.podcast?.artworkUrl,
                    size = 48.dp,
                    shape = RoundedCornerShape(10.dp),
                    background = PodcastPurple.copy(alpha = 0.18f),
                    placeholder = Icons.Rounded.Headphones,
                    placeholderTint = PodcastPurple,
                    modifier = Modifier.clickable(onClick = onOpen),
                )
                Column(Modifier.weight(1f).padding(horizontal = 10.dp).clickable(onClick = onOpen)) {
                    Text(episode.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        state.message ?: state.podcast?.title.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.status == PodcastStatus.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onStop, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = tr("Quitar el pódcast", "Close the podcast", "Fermer le podcast", "Podcast schließen", "Chiudi il podcast", "ポッドキャストを閉じる"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val duration = state.durationMs
            var dragging by remember { mutableStateOf<Float?>(null) }
            if (duration > 0) {
                Slider(
                    value = dragging ?: (state.positionMs.toFloat() / duration).coerceIn(0f, 1f),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { onSeek((it * duration).toLong()) }
                        dragging = null
                    },
                    colors = SliderDefaults.colors(thumbColor = PodcastPurple, activeTrackColor = PodcastPurple),
                    modifier = Modifier.height(32.dp),
                )
                Row(Modifier.fillMaxWidth()) {
                    val shownPos = dragging?.let { (it * duration).toLong() } ?: state.positionMs
                    Text(durationText(shownPos), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text("−" + durationText((duration - shownPos).coerceAtLeast(0L)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Rounded.Replay, contentDescription = tr("Atrás 15 segundos", "Back 15 seconds", "Reculer de 15 secondes", "15 Sekunden zurück", "Indietro di 15 secondi", "15秒戻る"), tint = PodcastPurple, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.width(18.dp))
                Box(
                    Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(PodcastPurple, PodcastPurpleDeep)))
                        .clickable(onClick = onToggle),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.status == PodcastStatus.Loading) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
                    } else {
                        val isPlaying = state.status == PodcastStatus.Playing
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) tr("Pausar", "Pause", "Pause", "Pause", "Pausa", "一時停止") else tr("Seguir escuchando", "Resume", "Reprendre", "Weiterhören", "Riprendi", "再開"),
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                Spacer(Modifier.width(18.dp))
                IconButton(onClick = onForward, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Rounded.Forward30, contentDescription = tr("Adelante 30 segundos", "Forward 30 seconds", "Avancer de 30 secondes", "30 Sekunden vor", "Avanti di 30 secondi", "30秒進む"), tint = PodcastPurple, modifier = Modifier.size(30.dp))
                }
            }
        }
    }
}

/** «1 h 05 min», «12:34» para posiciones. */
internal fun durationText(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private fun dateText(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(appLocale()))

/** Ventana de pódcasts (desde Noticias, el widget o la voz): la misma vista que en Ocio, con «Cerrar». */
@Composable
fun PodcastDialog(onDismiss: () -> Unit, initialQuery: String? = null) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        com.wakeagenda.app.ui.components.SoftCard {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tr("Pódcasts", "Podcasts", "Podcasts", "Podcasts", "Podcast", "ポッドキャスト"),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                PodcastContent(Modifier.heightIn(max = 540.dp), initialQuery = initialQuery)
                com.wakeagenda.app.ui.components.BigButton(
                    tr("Cerrar", "Close", "Fermer", "Schließen", "Chiudi", "閉じる"),
                    onDismiss,
                    Modifier.fillMaxWidth(),
                    com.wakeagenda.app.ui.components.ButtonStyle.Orange,
                    Icons.Rounded.Close,
                    compact = true,
                )
            }
        }
    }
}
