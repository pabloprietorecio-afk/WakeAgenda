package com.wakeagenda.app.podcast

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.morning.PlaybackHub
import com.wakeagenda.app.morning.PlaybackService
import com.wakeagenda.app.morning.RadioPlayer
import com.wakeagenda.app.morning.RadioStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class PodcastStatus { Idle, Loading, Playing, Paused, Error }

/** Lo que suena: el episodio, su pódcast y cómo va. [positionMs]/[durationMs] se actualizan cada medio segundo. */
data class PodcastState(
    val podcast: Podcast? = null,
    val episode: PodcastEpisode? = null,
    val status: PodcastStatus = PodcastStatus.Idle,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val message: String? = null,
)

/**
 * Reproduce episodios de pódcast dentro de la app, también con el móvil bloqueado (la misma sesión multimedia que la
 * radio: aviso con carátula, pausa, ±15/30 s y barra de progreso). Se acuerda de por dónde iba cada episodio, así que
 * al volver a ponerlo sigue donde se dejó. Si se pone la radio o la tele, el pódcast se para (y al revés).
 */
@Singleton
class PodcastPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val radio: RadioPlayer,
    private val downloads: PodcastDownloads,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PodcastState())
    val state: StateFlow<PodcastState> = _state
    private var player: ExoPlayer? = null
    private var session: Player? = null
    private var ticker: Job? = null
    private val prefs by lazy { context.getSharedPreferences("wakeagenda_podcasts", Context.MODE_PRIVATE) }

    init {
        // Si empieza la radio o la tele, se para el pódcast.
        PlaybackHub.podcastStopper = { stop() }
    }

    private fun exo(): ExoPlayer = player ?: ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setSeekBackIncrementMs(SEEK_BACK_MS)
        .setSeekForwardIncrementMs(SEEK_FORWARD_MS)
        .build()
        .also { p ->
            p.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        _state.value.episode?.let { forget(it) }
                    }
                    refresh()
                }

                override fun onPlayerError(error: PlaybackException) {
                    savePosition()
                    _state.value = _state.value.copy(
                        status = PodcastStatus.Error,
                        message = tr(
                            "No he podido reproducir este episodio. (${error.errorCodeName})",
                            "I couldn't play this episode. (${error.errorCodeName})",
                            "Je n’ai pas pu lire cet épisode. (${error.errorCodeName})",
                            "Diese Folge konnte nicht abgespielt werden. (${error.errorCodeName})",
                            "Non è stato possibile riprodurre questo episodio. (${error.errorCodeName})",
                            "このエピソードを再生できませんでした。（${error.errorCodeName}）",
                        ),
                    )
                    PlaybackHub.setPodcast(null)
                }
            })
            player = p
            // Lo que ve el sistema: «parar» quita el pódcast (y el aviso); el resto, como un reproductor normal.
            session = object : ForwardingPlayer(p) {
                override fun stop() = this@PodcastPlayer.stop()
            }
        }

    private fun refresh() {
        val p = player ?: return
        val s = _state.value
        if (s.episode == null || s.status == PodcastStatus.Error) return
        val status = when {
            p.isPlaying -> PodcastStatus.Playing
            p.playbackState == Player.STATE_BUFFERING && p.playWhenReady -> PodcastStatus.Loading
            p.playbackState == Player.STATE_IDLE && !p.playWhenReady -> PodcastStatus.Paused
            p.playWhenReady && p.playbackState != Player.STATE_ENDED -> PodcastStatus.Loading
            else -> PodcastStatus.Paused
        }
        _state.value = s.copy(
            status = status,
            positionMs = p.currentPosition.coerceAtLeast(0L),
            durationMs = p.duration.takeIf { it > 0 } ?: (s.episode.durationSeconds?.times(1000L) ?: 0L),
        )
    }

    /** Pone [episode] de [podcast] desde donde se dejó (si se había empezado). */
    fun play(podcast: Podcast, episode: PodcastEpisode) {
        val current = _state.value
        if (current.episode?.audioUrl == episode.audioUrl && player != null && current.status != PodcastStatus.Error) {
            resume()
            return
        }
        savePosition()
        // La radio se para: no suenan dos cosas a la vez.
        val rs = radio.state.value.status
        if (rs == RadioStatus.Playing || rs == RadioStatus.Loading) radio.stop()
        val p = exo()
        val item = mediaItem(podcast, episode, useLocal = true)
        val start = prefs.getLong(key(episode), 0L)
        _state.value = PodcastState(podcast, episode, PodcastStatus.Loading, start, episode.durationSeconds?.times(1000L) ?: 0L)
        p.setMediaItem(item, start)
        p.playWhenReady = true
        p.prepare()
        PlaybackHub.setPodcast(session)
        PlaybackService.start(context)
        startTicker()
    }

    /** Si está descargado, suena el archivo del móvil (sin conexión ni gasto de datos); si no, desde su servidor. */
    private fun mediaItem(podcast: Podcast, episode: PodcastEpisode, useLocal: Boolean): MediaItem {
        val local = if (useLocal) downloads.localFile(episode.audioUrl) else null
        return MediaItem.Builder()
            .setMediaId(episode.audioUrl)
            .setUri(local?.let(Uri::fromFile) ?: Uri.parse(PodcastUrls.secure(episode.audioUrl)))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(episode.title)
                    .setArtist(podcast.title)
                    .setAlbumTitle(podcast.title)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                    .apply { (episode.imageUrl ?: podcast.artworkUrl)?.let { setArtworkUri(Uri.parse(PodcastUrls.secure(it))) } }
                    .build(),
            )
            .build()
    }

    /**
     * Se va a borrar la descarga de [audioUrl]: si es lo que suena, sigue por el mismo punto pero desde internet, para
     * que el archivo se pueda borrar sin cortar el episodio.
     */
    fun releaseLocal(audioUrl: String) {
        val s = _state.value
        val p = player ?: return
        val podcast = s.podcast ?: return
        val episode = s.episode ?: return
        if (episode.audioUrl != audioUrl || p.mediaItemCount == 0) return
        val pos = p.currentPosition
        val wasPlaying = p.playWhenReady
        p.setMediaItem(mediaItem(podcast, episode, useLocal = false), pos)
        p.playWhenReady = wasPlaying
        p.prepare()
    }

    fun pause() {
        player?.pause()
        savePosition()
        refresh()
    }

    fun resume() {
        val p = player ?: return
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
        if (p.playbackState == Player.STATE_ENDED) p.seekTo(0L)
        PlaybackHub.setPodcast(session)
        PlaybackService.start(context)
        p.play()
        startTicker()
        refresh()
    }

    fun togglePlay() {
        if (_state.value.status == PodcastStatus.Playing || _state.value.status == PodcastStatus.Loading) pause() else resume()
    }

    fun seekBy(deltaMs: Long) {
        val p = player ?: return
        val target = (p.currentPosition + deltaMs).coerceAtLeast(0L)
        p.seekTo(if (p.duration > 0) target.coerceAtMost(p.duration - 1_000L) else target)
        refresh()
    }

    fun seekTo(positionMs: Long) {
        player?.seekTo(positionMs.coerceAtLeast(0L))
        refresh()
    }

    /** Para y quita el pódcast (y su aviso); se guarda por dónde iba. */
    fun stop() {
        savePosition()
        ticker?.cancel()
        player?.stop()
        player?.clearMediaItems()
        PlaybackHub.setPodcast(null)
        _state.value = PodcastState()
    }

    /** Minutos ya escuchados de [episode] (para marcar «a medias» en la lista); 0 si no se empezó. */
    fun savedPositionMs(episode: PodcastEpisode): Long = prefs.getLong(key(episode), 0L)

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            var n = 0
            while (isActive) {
                refresh()
                // Cada 15 s se guarda por dónde va, por si el sistema cierra la app.
                if (++n % 30 == 0) savePosition()
                delay(500)
            }
        }
    }

    private fun savePosition() {
        val p = player ?: return
        val episode = _state.value.episode ?: return
        val pos = p.currentPosition
        val dur = p.duration
        // Casi terminado: la próxima vez empieza desde el principio.
        if (dur > 0 && pos > dur - 30_000L) forget(episode)
        else if (pos > 5_000L) prefs.edit().putLong(key(episode), pos).apply()
    }

    private fun forget(episode: PodcastEpisode) {
        prefs.edit().remove(key(episode)).apply()
    }

    private fun key(episode: PodcastEpisode) = "pos:" + episode.audioUrl.hashCode()

    companion object {
        const val SEEK_BACK_MS = 15_000L
        const val SEEK_FORWARD_MS = 30_000L
    }
}
