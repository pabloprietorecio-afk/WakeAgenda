package com.wakeagenda.app.morning

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Qué está sonando para el aviso multimedia del sistema: la tele si está puesta; si no, el pódcast o la radio. El
 * [PlaybackService] muestra siempre el de [current] y se cierra solo cuando no hay ninguno.
 */
object PlaybackHub {
    private var radio: Player? = null
    private var tv: Player? = null
    private var podcast: Player? = null
    private val _current = MutableStateFlow<Player?>(null)
    val current: StateFlow<Player?> = _current.asStateFlow()

    /** Lo pone el reproductor de pódcasts: al empezar la radio o la tele, el pódcast se para (no suenan dos a la vez). */
    @Volatile var podcastStopper: (() -> Unit)? = null

    private fun publish() {
        _current.value = tv ?: podcast ?: radio
    }

    fun setRadio(player: Player?) {
        if (player != null && podcast != null) podcastStopper?.invoke()
        radio = player
        publish()
    }

    /** Episodio de pódcast sonando (o null al pararlo). */
    fun setPodcast(player: Player?) {
        podcast = player
        publish()
    }

    /** true mientras hay un canal de TV puesto; [tvName] es su nombre (para el widget «Mi día»). */
    @Volatile var tvOn: Boolean = false
        private set
    @Volatile var tvName: String? = null
        private set

    fun setTv(player: Player?, name: String? = null) {
        if (player != null && podcast != null) podcastStopper?.invoke()
        tv = player
        tvOn = player != null
        tvName = if (player != null) name else null
        publish()
    }
}

/**
 * Lo que ve el sistema de una emisión en directo (radio o TV): reproducir, pausar y parar, sin barra de progreso.
 * Al reanudar tras una pausa vuelve al directo, no a donde se quedó. «Parar» lo resuelve [onStop] (deja de sonar y
 * se quita el aviso). Las flechas anterior/siguiente solo aparecen si [canSkip] (en la radio: hay otra emisora
 * favorita a la que pasar) y las resuelve [onSkip] con -1 o +1.
 *
 * [onSelect] (solo la radio): el coche (Android Auto) elige una emisora poniendo un elemento multimedia sin dirección;
 * en vez de pasárselo al reproductor, se avisa con su identificador y la radio busca la emisión.
 *
 * [onResume] (solo la radio): ▶ con la emisión parada (en el coche, la tarjeta con la última emisora). En vez de
 * preparar la dirección que quedó (puede ser una ya caducada o solo la emisora ofrecida, sin dirección), la radio
 * vuelve a sintonizarla como al elegirla en la lista. Devuelve false si no hay nada que reanudar.
 */
class LivePlayer(
    player: Player,
    private val onStop: () -> Unit,
    private val canSkip: () -> Boolean = { false },
    private val onSkip: (Int) -> Unit = {},
    private val onSelect: ((String) -> Unit)? = null,
    private val onResume: (() -> Boolean)? = null,
) : ForwardingPlayer(player) {
    /** Parada (o sin emisión todavía) y la radio se encarga de volver a sintonizar. */
    private fun resumed(): Boolean = playbackState == Player.STATE_IDLE && onResume?.invoke() == true

    private fun select(items: List<MediaItem>): Boolean {
        val handler = onSelect ?: return false
        items.firstOrNull()?.let { handler(it.mediaId) }
        return true
    }

    override fun setMediaItem(mediaItem: MediaItem) {
        if (!select(listOf(mediaItem))) super.setMediaItem(mediaItem)
    }

    override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
        if (!select(listOf(mediaItem))) super.setMediaItem(mediaItem, startPositionMs)
    }

    override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
        if (!select(listOf(mediaItem))) super.setMediaItem(mediaItem, resetPosition)
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>) {
        if (!select(mediaItems)) super.setMediaItems(mediaItems)
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
        if (!select(mediaItems)) super.setMediaItems(mediaItems, resetPosition)
    }

    override fun setMediaItems(mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) {
        if (!select(mediaItems)) super.setMediaItems(mediaItems, startIndex, startPositionMs)
    }

    override fun getAvailableCommands(): Player.Commands {
        val commands = super.getAvailableCommands().buildUpon()
            .removeAll(
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_BACK,
                Player.COMMAND_SEEK_FORWARD,
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
            )
        // Reproducir/pausar y preparar se ofrecen siempre (también con la emisión parada o la emisora solo ofrecida):
        // de ellos depende que el aviso y el coche dibujen el botón ▶ junto al de parar.
        commands.addAll(Player.COMMAND_PLAY_PAUSE, Player.COMMAND_PREPARE)
        if (canSkip()) {
            commands.addAll(
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            )
        }
        return commands.build()
    }

    override fun seekToNext() = onSkip(1)
    override fun seekToNextMediaItem() = onSkip(1)
    override fun seekToPrevious() = onSkip(-1)
    override fun seekToPreviousMediaItem() = onSkip(-1)

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

    // El sistema (y el coche) llaman a prepare() y después a play() al pulsar ▶ con la emisión parada.
    override fun prepare() {
        if (resumed()) return
        super.prepare()
    }

    override fun play() {
        if (resumed()) return
        if (!playWhenReady && playbackState != Player.STATE_IDLE) seekToDefaultPosition()
        if (playbackState == Player.STATE_IDLE && mediaItemCount > 0) prepare()
        super.play()
    }

    override fun stop() = onStop()
}
