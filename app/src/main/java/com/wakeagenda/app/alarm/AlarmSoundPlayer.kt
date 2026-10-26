package com.wakeagenda.app.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Reproduce el sonido de una alarma en bucle, con subida progresiva de volumen opcional.
 * Lo usan el servicio de la alarma real y el botón «Prueba ahora» del editor.
 */
class AlarmSoundPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private var player: MediaPlayer? = null
    private var rampJob: Job? = null
    private var startJob: Job? = null
    private var targetVolume = 0.8f

    val isPlaying: Boolean get() = player != null || startJob?.isActive == true

    /**
     * @param uri sonido elegido; null o ilegible = tono de alarma del sistema.
     * @param rampMillis duración de la subida de volumen; 0 = volumen final desde el primer segundo.
     */
    fun start(uri: Uri?, volume: Float, rampMillis: Long) {
        stop()
        targetVolume = volume.coerceIn(MIN_VOLUME, 1f)
        startJob = scope.launch {
            val mp = withContext(Dispatchers.IO) { prepare(uri) } ?: return@launch
            player = mp
            val first = rampVolume(0L, rampMillis, targetVolume)
            mp.setVolume(first, first)
            mp.start()
            if (rampMillis > 0) {
                rampJob = launch {
                    var elapsed = 0L
                    while (isActive && elapsed < rampMillis) {
                        delay(RAMP_STEP_MILLIS)
                        elapsed += RAMP_STEP_MILLIS
                        val v = rampVolume(elapsed, rampMillis, targetVolume)
                        runCatching { mp.setVolume(v, v) }
                    }
                }
            }
        }
    }

    /** Cambia el volumen final (por ejemplo al mover el control deslizante durante la prueba). */
    fun setTargetVolume(volume: Float) {
        targetVolume = volume.coerceIn(MIN_VOLUME, 1f)
        if (rampJob?.isActive != true) {
            runCatching { player?.setVolume(targetVolume, targetVolume) }
        }
    }

    /** Sube o baja el volumen de la alarma que suena (botones físicos de volumen); sigue valiendo para la subida progresiva. */
    fun adjustVolume(delta: Float) = setTargetVolume(targetVolume + delta)

    fun stop() {
        startJob?.cancel()
        startJob = null
        rampJob?.cancel()
        rampJob = null
        player?.let { mp ->
            runCatching { mp.stop() }
            mp.release()
        }
        player = null
    }

    private fun prepare(uri: Uri?): MediaPlayer? {
        val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        // Si el sonido elegido ya no existe, suena el tono por defecto en vez de quedarse en silencio.
        return listOfNotNull(uri, fallback).firstNotNullOfOrNull { candidate ->
            runCatching {
                val mp = MediaPlayer()
                try {
                    mp.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    mp.setDataSource(context, candidate)
                    mp.isLooping = true
                    mp.prepare()
                    mp
                } catch (e: Exception) {
                    mp.release()
                    throw e
                }
            }.getOrNull()
        }
    }

    companion object {
        /** Subida de volumen de la alarma real: de casi nada al volumen elegido en 30 segundos. */
        const val ALARM_RAMP_MILLIS = 30_000L
        const val PREVIEW_RAMP_MILLIS = 4_000L
        const val MIN_VOLUME = 0.05f
        private const val RAMP_STEP_MILLIS = 400L
        private const val START_FRACTION = 0.15f

        /** Volumen en [elapsedMillis]: sube en línea recta desde el 15 % del final hasta el final. */
        fun rampVolume(elapsedMillis: Long, rampMillis: Long, target: Float): Float {
            if (rampMillis <= 0L || elapsedMillis >= rampMillis) return target
            val fraction = elapsedMillis.coerceAtLeast(0L).toFloat() / rampMillis
            return target * (START_FRACTION + (1f - START_FRACTION) * fraction)
        }
    }
}
