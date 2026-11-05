package com.wakeagenda.app.morning

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Qué está sonando para el aviso multimedia del sistema: la tele si está puesta y, si no, la radio. El
 * [PlaybackService] muestra siempre el de [current] y se cierra solo cuando no hay ninguno.
 */
object PlaybackHub {
    private var radio: Player? = null
    private var tv: Player? = null
    private val _current = MutableStateFlow<Player?>(null)
    val current: StateFlow<Player?> = _current.asStateFlow()

    fun setRadio(player: Player?) {
        radio = player
        _current.value = tv ?: radio
    }

    fun setTv(player: Player?) {
        tv = player
        _current.value = tv ?: radio
    }
}

/**
 * Lo que ve el sistema de una emisión en directo (radio o TV): solo reproducir, pausar y parar; sin saltos ni barra
 * de progreso. Al reanudar tras una pausa vuelve al directo, no a donde se quedó. «Parar» lo resuelve [onStop]
 * (deja de sonar y se quita el aviso).
 */
class LivePlayer(player: Player, private val onStop: () -> Unit) : ForwardingPlayer(player) {
    override fun getAvailableCommands(): Player.Commands =
        super.getAvailableCommands().buildUpon()
            .removeAll(
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_BACK,
                Player.COMMAND_SEEK_FORWARD,
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
            )
            .build()

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)

    override fun play() {
        if (!playWhenReady && playbackState != Player.STATE_IDLE) seekToDefaultPosition()
        if (playbackState == Player.STATE_IDLE) prepare()
        super.play()
    }

    override fun stop() = onStop()
}
