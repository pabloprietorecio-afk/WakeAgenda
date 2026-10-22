package com.wakeagenda.app.morning

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** Stopped: la emisora se paró a mano y se puede reiniciar. */
enum class RadioStatus { Idle, Loading, Playing, Error, Stopped }

/** [station] es la emisora elegida (por su nombre en la lista); [message] explica un error. */
data class RadioState(val station: String? = null, val status: RadioStatus = RadioStatus.Idle, val message: String? = null)

/**
 * Reproduce emisoras de radio por internet dentro de la app. Las direcciones de emisión se buscan en el
 * directorio comunitario Radio Browser (radio-browser.info) porque cambian con el tiempo y no se fijan en el código.
 */
@Singleton
class RadioPlayer @Inject constructor(@ApplicationContext private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(RadioState())
    val state: StateFlow<RadioState> = _state
    private var player: ExoPlayer? = null
    private var job: Job? = null
    private val cache = HashMap<String, String>()

    private fun exo(): ExoPlayer = player ?: ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
        .also { p ->
            p.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    val name = _state.value.station ?: return
                    when (playbackState) {
                        Player.STATE_BUFFERING -> _state.value = RadioState(name, RadioStatus.Loading)
                        Player.STATE_READY -> if (p.playWhenReady) _state.value = RadioState(name, RadioStatus.Playing)
                        else -> Unit
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    val name = _state.value.station
                    p.stop()
                    _state.value = RadioState(name, RadioStatus.Error, "No he podido reproducir esta emisora ahora mismo.")
                }
            })
            player = p
        }

    private var last: RadioStation? = null

    fun play(station: RadioStation) {
        last = station
        job?.cancel()
        player?.stop()
        _state.value = RadioState(station.name, RadioStatus.Loading)
        job = scope.launch {
            val url = cache[station.search] ?: withContext(Dispatchers.IO) { findStream(station.search) }
            if (url == null) {
                _state.value = RadioState(station.name, RadioStatus.Error, "No he encontrado la emisión de esta emisora. Prueba con su web.")
                return@launch
            }
            cache[station.search] = url
            try {
                val p = exo()
                p.setMediaItem(MediaItem.fromUri(Uri.parse(url)))
                p.playWhenReady = true
                p.prepare()
            } catch (e: Exception) {
                _state.value = RadioState(station.name, RadioStatus.Error, "No he podido reproducir esta emisora ahora mismo.")
            }
        }
    }

    /** Para la emisión pero recuerda la emisora para poder reiniciarla. */
    fun stop() {
        job?.cancel()
        player?.stop()
        val name = last?.name
        _state.value = if (name == null) RadioState() else RadioState(name, RadioStatus.Stopped)
    }

    /** Vuelve a sintonizar la última emisora. */
    fun restart() {
        last?.let { play(it) }
    }

    fun release() {
        job?.cancel()
        player?.release()
        player = null
    }

    /** Mejor emisión https que funciona para [query] en España, según el directorio; null si no hay. */
    private fun findStream(query: String): String? {
        // Si no sale con tildes (p. ej. «Clásica»), se prueba también sin ellas.
        val plain = java.text.Normalizer.normalize(query, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
        for (candidate in listOf(query, plain).distinct()) findStreamFor(candidate, query)?.let { return it }
        return null
    }

    private fun findStreamFor(query: String, wanted: String): String? {
        val q = URLEncoder.encode(query, "UTF-8")
        val path = "/json/stations/search?countrycode=ES&name=$q&hidebroken=true&order=clickcount&reverse=true&limit=15"
        for (server in SERVERS) {
            try {
                val conn = URL(server + path).openConnection() as HttpURLConnection
                conn.connectTimeout = 8_000
                conn.readTimeout = 8_000
                conn.setRequestProperty("User-Agent", "WakeAgenda/1.0")
                if (conn.responseCode != 200) continue
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val url = o.optString("url_resolved").ifBlank { o.optString("url") }
                    if (o.optInt("lastcheckok", 0) == 1 && url.startsWith("https://") &&
                        o.optString("name").contains(query, ignoreCase = true) || o.optString("name").contains(wanted, ignoreCase = true)
                    ) return url
                }
                return null
            } catch (_: Exception) {
                // se prueba el siguiente servidor
            }
        }
        return null
    }

    private companion object {
        val SERVERS = listOf(
            "https://de1.api.radio-browser.info",
            "https://nl1.api.radio-browser.info",
            "https://at1.api.radio-browser.info",
        )
    }
}
