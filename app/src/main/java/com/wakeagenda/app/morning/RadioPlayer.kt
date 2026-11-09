package com.wakeagenda.app.morning

import com.wakeagenda.app.i18n.tr
import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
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

/** Opciones y textos del apagado automático de la radio (lógica pura). */
object SleepTimer {
    /** Bajada de volumen al final, en milisegundos. */
    const val FADE_MILLIS = 30_000L

    /** Duraciones rápidas, en minutos. */
    val PRESETS = listOf(15, 30, 45, 60, 90, 120)

    /** Elegible en el selector propio: de 5 minutos a 8 horas. */
    val RANGE = 5..480

    /** «15 min», «1 h», «1 h 30 min». */
    fun label(minutes: Int): String {
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h == 0 -> "$m min"
            m == 0 -> "$h h"
            else -> "$h h $m min"
        }
    }

    /** Minutos que faltan (redondeando hacia arriba) hasta [sleepAt]; 0 si no hay temporizador. */
    fun minutesLeft(sleepAt: Long, now: Long): Int =
        if (sleepAt <= 0L || sleepAt <= now) 0 else ((sleepAt - now + 59_999) / 60_000).toInt()
}

/** [station] es la emisora elegida (por su nombre en la lista); [message] explica un error. */
data class RadioState(val station: String? = null, val status: RadioStatus = RadioStatus.Idle, val message: String? = null)

/**
 * Reproduce emisoras de radio por internet dentro de la app. Las direcciones de emisión se buscan en el
 * directorio comunitario Radio Browser (radio-browser.info) porque cambian con el tiempo y no se fijan en el código.
 */
@Singleton
class RadioPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val artwork: MediaArtwork,
    private val prefs: com.wakeagenda.app.data.prefs.UserPrefs,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(RadioState())
    val state: StateFlow<RadioState> = _state
    private var player: ExoPlayer? = null
    /** Lo que ve el aviso multimedia del sistema (reproducir, pausar y parar). */
    private var sessionPlayer: LivePlayer? = null
    /** Carátula del aviso (paisaje de WakeAgenda con el icono de la radio), en PNG. */
    private var artworkPng: ByteArray? = null
    private var job: Job? = null
    private val cache = HashMap<String, List<String>>()
    private var queue: ArrayDeque<String> = ArrayDeque()

    private fun exo(): ExoPlayer = player ?: ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        // Con la pantalla apagada, mantiene despiertos la CPU y la red mientras suena (usa WAKE_LOCK).
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()
        .also { p ->
            p.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    val name = _state.value.station ?: return
                    when (playbackState) {
                        Player.STATE_BUFFERING -> if (p.playWhenReady) _state.value = RadioState(name, RadioStatus.Loading)
                        Player.STATE_READY -> if (p.playWhenReady) _state.value = RadioState(name, RadioStatus.Playing)
                        else -> Unit
                    }
                }

                // Pausa desde el aviso, los auriculares u otra app que se queda el sonido: en la lista se ve parada
                // (con su botón para volver a sonar) y el aviso sigue ahí, con «reproducir».
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    val name = _state.value.station ?: return
                    val live = p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_BUFFERING
                    if (!live) return
                    _state.value = when {
                        !playWhenReady -> RadioState(name, RadioStatus.Stopped)
                        p.playbackState == Player.STATE_READY -> RadioState(name, RadioStatus.Playing)
                        else -> RadioState(name, RadioStatus.Loading)
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    val name = _state.value.station
                    // Si hay otra emisión alternativa de la misma emisora, se prueba antes de dar error.
                    if (tryNext()) return
                    p.stop()
                    PlaybackHub.setRadio(null)
                    _state.value = RadioState(name, RadioStatus.Error, tr(
                        "No he podido reproducir esta emisora ahora mismo. (${error.errorCodeName})",
                        "I couldn't play this station right now. (${error.errorCodeName})",
                        "Je n’ai pas pu lire cette station pour le moment. (${error.errorCodeName})",
                        "Ich konnte diesen Sender gerade nicht abspielen. (${error.errorCodeName})",
                        "Al momento non è stato possibile riprodurre questa emittente. (${error.errorCodeName})",
                        "今はこの放送局を再生できません。（${error.errorCodeName}）",
                    ))
                }
            })
            player = p
            sessionPlayer = LivePlayer(
                p,
                onStop = { stop() },
                canSkip = ::canSkip,
                onSkip = ::skip,
                onSelect = ::playFromCar,
                onResume = ::resumeFromCar,
            )
        }

    private var last: RadioStation? = null

    /**
     * Emisora ofrecida sin sonar (ver [idleSessionPlayer]): la del coche al conectarlo, con la app recién abierta. No
     * es [last], que es la que ha sonado de verdad y la que la app vuelve a poner con su botón de reiniciar.
     */
    private var cued: RadioStation? = null

    // --- Apagado automático (temporizador para dormir) ---
    private val _sleepAt = MutableStateFlow(0L)
    /** Hora (epoch ms) a la que se apagará la radio sola; 0 = sin temporizador. */
    val sleepAt: StateFlow<Long> = _sleepAt
    private var sleepJob: Job? = null

    /**
     * Apaga la radio dentro de [minutes] minutos (0 = quitar el temporizador). Los últimos segundos baja el volumen
     * poco a poco, para no despertar a quien se ha dormido escuchándola. Sigue contando con el móvil bloqueado: la
     * radio va en un servicio en primer plano que mantiene la CPU despierta mientras suena.
     */
    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        player?.volume = 1f
        if (minutes <= 0) {
            _sleepAt.value = 0L
            refreshMetadata()
            return
        }
        val deadline = android.os.SystemClock.elapsedRealtime() + minutes * 60_000L
        _sleepAt.value = System.currentTimeMillis() + minutes * 60_000L
        refreshMetadata()
        sleepJob = scope.launch {
            // Se mira el reloj cada pocos segundos (no un único retardo largo), por si el sistema retrasa la espera.
            while (true) {
                val left = deadline - android.os.SystemClock.elapsedRealtime()
                if (left <= SleepTimer.FADE_MILLIS) break
                kotlinx.coroutines.delay(minOf(left - SleepTimer.FADE_MILLIS, 5_000L))
            }
            val steps = 30
            for (i in steps downTo 1) {
                player?.volume = i / steps.toFloat()
                kotlinx.coroutines.delay(SleepTimer.FADE_MILLIS / steps)
            }
            stop()
        }
    }

    /** Nombre con el que sonó la última (con su edición local, si la tenía). */
    private var lastName: String? = null

    // --- Flechas del aviso: emisora favorita anterior o siguiente ---
    /** Emisoras que han sonado (incluidas las del directorio de otros países), para poder volver a ellas por nombre. */
    private val known = LinkedHashMap<String, RadioStation>()

    private var queueKey: Any? = null
    private var queueCache: List<RadioStation> = emptyList()

    /**
     * Favoritas que se pueden poner, en el mismo orden que la sección «Favoritas» de la lista. Se recalcula solo si
     * cambian las favoritas, el país o las emisoras conocidas (el sistema lo consulta a menudo).
     */
    private fun favoriteQueue(): List<RadioStation> {
        val favorites = prefs.favoriteRadio.value
        val country = prefs.homePlace.value?.countryCode
        val key = Triple(favorites, country, known.size)
        if (key == queueKey) return queueCache
        val queue = if (favorites.isEmpty()) {
            emptyList()
        } else {
            val catalog = RadioStations.forCountry(country).orEmpty() + RadioStations.everywhere() + known.values
            catalog.filter { it.name in favorites }.distinctBy { it.name }
        }
        queueKey = key
        queueCache = queue
        return queue
    }

    /** Emisoras de todas las listas propias y las que han sonado, para encontrar una por su nombre. */
    private fun catalog(): List<RadioStation> {
        val country = prefs.homePlace.value?.countryCode
        return favoriteQueue() + RadioStations.forCountry(country).orEmpty() + RadioStations.everywhere() + known.values
    }

    /** La emisora llamada [name] entre las conocidas, o null. */
    fun findStation(name: String): RadioStation? = catalog().firstOrNull { it.name == name }

    /** Favoritas que se pueden poner, en el orden de la lista (también las ve el coche). */
    fun favoriteStations(): List<RadioStation> = favoriteQueue()

    /** La última emisora que sonó (también tras cerrar la app, si se encuentra por su nombre), o null. */
    fun lastStation(): RadioStation? = last ?: prefs.lastRadio?.let(::findStation)

    /**
     * El reproductor que ve el sistema aunque no suene nada: el coche (Android Auto) necesita una sesión para explorar
     * las emisoras antes de poner ninguna. Sin emisión, el sistema no muestra aviso.
     *
     * Si no tiene ninguna emisión (ni siquiera una parada), deja [offer] puesta sin sonar: así la tarjeta del coche
     * muestra su nombre y la carátula en vez de unas barras grises, y ▶ la pone (ver [resumeFromCar]).
     */
    fun idleSessionPlayer(offer: RadioStation? = null): Player {
        val p = exo()
        if (offer != null && p.mediaItemCount == 0 && job?.isActive != true) cue(p, offer)
        return checkNotNull(sessionPlayer)
    }

    private fun cue(p: ExoPlayer, station: RadioStation) {
        cued = station
        p.setMediaItem(cueItem(station))
        if (artworkPng != null) return
        scope.launch {
            artworkPng = runCatching { withContext(Dispatchers.Default) { artwork.png(tv = false) } }.getOrNull()
            // Solo si sigue ofrecida (nadie ha puesto otra entretanto): se cambian los datos, no se sintoniza nada.
            val item = p.currentMediaItem
            if (artworkPng != null && cued === station && item != null && isCue(item)) {
                runCatching { p.replaceMediaItem(p.currentMediaItemIndex, cueItem(station)) }
            }
        }
    }

    /**
     * Elemento de una emisora ofrecida: nombre (con su edición local) y carátula, y una dirección propia que nunca se
     * llega a cargar (▶ la sintoniza de verdad; ver [LivePlayer]). ExoPlayer exige una dirección para aceptarlo.
     */
    private fun cueItem(station: RadioStation): MediaItem {
        val name = RadioEditions.resolve(station, RadioEditions.chosen(context, station)).name
        return MediaItem.Builder()
            .setMediaId(RadioLibrary.stationId(station))
            .setUri(Uri.parse("$CUE_SCHEME:" + Uri.encode(station.name)))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(name)
                    .setArtist("Radio · WakeAgenda")
                    .apply { artworkPng?.let { setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) } }
                    .build(),
            )
            .build()
    }

    private fun isCue(item: MediaItem): Boolean = item.localConfiguration?.uri?.scheme == CUE_SCHEME

    /**
     * ▶ con la radio parada (desde el coche, el aviso o unos auriculares): vuelve a sintonizar la última emisora, o la
     * ofrecida. Si ya se está buscando una emisión, no se empieza otra (el sistema pide «preparar» y «reproducir»
     * seguidos). false si no hay ninguna que poner.
     */
    private fun resumeFromCar(): Boolean {
        if (job?.isActive == true) return true
        val station = last ?: cued ?: return false
        play(station)
        return true
    }

    /** Elección de una emisora desde el coche: [mediaId] es el de [RadioLibrary.stationId]. */
    private fun playFromCar(mediaId: String) {
        val name = RadioLibrary.stationName(mediaId) ?: return
        // El sistema puede repetir la elección mientras se busca la emisión: no se vuelve a empezar.
        if (job?.isActive == true && last?.name == name) return
        findStation(name)?.let { play(it) }
    }

    private fun canSkip(): Boolean = RadioQueue.canStep(favoriteQueue().map { it.name }, (last ?: cued)?.name)

    /** Pasa a la favorita anterior (-1) o siguiente (+1). */
    private fun skip(step: Int) {
        val queue = favoriteQueue()
        val name = RadioQueue.step(queue.map { it.name }, (last ?: cued)?.name, step) ?: return
        queue.firstOrNull { it.name == name }?.let { play(it) }
    }

    fun play(base: RadioStation) {
        // Si para esta emisora se eligió una edición local (SER Córdoba, COPE Sevilla…), suena esa.
        val station = RadioEditions.resolve(base, RadioEditions.chosen(context, base))
        last = base
        cued = null
        known[base.name] = base
        prefs.setLastRadio(base.name)
        lastName = station.name
        job?.cancel()
        player?.stop()
        // Sin la emisora anterior: si el sistema o el coche piden «preparar» antes de que llegue la nueva, no suena la vieja.
        player?.clearMediaItems()
        _state.value = RadioState(station.name, RadioStatus.Loading)
        // Sesión multimedia: la radio sigue con el móvil bloqueado o en otra app, con su aviso y sus botones.
        exo()
        PlaybackHub.setRadio(sessionPlayer)
        PlaybackService.start(context)
        job = scope.launch {
            artworkPng = runCatching { withContext(Dispatchers.Default) { artwork.png(tv = false) } }.getOrNull()
            // Primero las emisiones oficiales conocidas; después, como respaldo, las del directorio.
            val urls = cache["${station.country}:${station.search}"]
                ?: (station.streams + if (station.directory) withContext(Dispatchers.IO) { findStreams(station.search, station.country) } else emptyList()).distinct()
            if (urls.isEmpty()) {
                PlaybackHub.setRadio(null)
                _state.value = RadioState(station.name, RadioStatus.Error, tr(
                    "No he encontrado la emisión de esta emisora.",
                    "I couldn't find this station's stream.",
                    "Je n’ai pas trouvé le flux de cette station.",
                    "Ich konnte den Stream dieses Senders nicht finden.",
                    "Non ho trovato lo stream di questa emittente.",
                    "この放送局の配信が見つかりませんでした。",
                ))
                return@launch
            }
            cache["${station.country}:${station.search}"] = urls
            queue = ArrayDeque(urls)
            if (!tryNext()) {
                PlaybackHub.setRadio(null)
                _state.value = RadioState(station.name, RadioStatus.Error, tr(
                    "No he podido reproducir esta emisora ahora mismo.",
                    "I couldn't play this station right now.",
                    "Je n’ai pas pu lire cette station pour le moment.",
                    "Ich konnte diesen Sender gerade nicht abspielen.",
                    "Al momento non è stato possibile riprodurre questa emittente.",
                    "今はこの放送局を再生できません。",
                ))
            }
        }
    }

    /** Sintoniza la siguiente emisión de la lista; false si no queda ninguna. */
    private fun tryNext(): Boolean {
        val url = queue.removeFirstOrNull() ?: return false
        return try {
            val p = exo()
            p.setMediaItem(MediaItem.Builder().setUri(Uri.parse(url)).setMediaMetadata(metadata()).build())
            p.playWhenReady = true
            p.prepare()
            true
        } catch (e: Exception) {
            tryNext()
        }
    }

    /** Título, línea de debajo y carátula del aviso multimedia. */
    private fun metadata(): MediaMetadata = MediaMetadata.Builder()
        .setTitle(lastName ?: "Radio")
        .setArtist(sleepText() ?: "Radio · WakeAgenda")
        .apply { artworkPng?.let { setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) } }
        .build()

    /** «Se apaga a las 23:45» si hay temporizador para dormir. */
    private fun sleepText(): String? {
        val at = _sleepAt.value
        if (at <= 0L) return null
        val time = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
        val hm = "%02d:%02d".format(time.hour, time.minute)
        return tr("Se apaga a las $hm", "Turns off at $hm", "S’éteint à $hm", "Schaltet sich um $hm aus", "Si spegne alle $hm", "${hm} に停止")
    }

    /** Actualiza el aviso (p. ej. al poner el temporizador) sin cortar la emisión: solo cambian los datos. */
    private fun refreshMetadata() {
        val p = player ?: return
        val item = p.currentMediaItem ?: return
        if (isCue(item)) return
        runCatching { p.replaceMediaItem(p.currentMediaItemIndex, item.buildUpon().setMediaMetadata(metadata()).build()) }
    }

    /** Para la emisión pero recuerda la emisora para poder reiniciarla. */
    fun stop() {
        job?.cancel()
        player?.stop()
        PlaybackHub.setRadio(null)
        // Al parar (a mano o por el temporizador) se quita el temporizador y el volumen vuelve a su sitio.
        sleepJob?.cancel()
        sleepJob = null
        _sleepAt.value = 0L
        player?.volume = 1f
        val name = lastName
        _state.value = if (name == null) RadioState() else RadioState(name, RadioStatus.Stopped)
    }

    /** Para y olvida la emisora (papelera del widget): ya no queda nada que reanudar. */
    fun dismiss() {
        stop()
        lastName = null
        _state.value = RadioState()
    }

    /** Vuelve a sintonizar la última emisora. */
    fun restart() {
        last?.let { play(it) }
    }

    fun release() {
        job?.cancel()
        PlaybackHub.setRadio(null)
        player?.release()
        player = null
        sessionPlayer = null
    }

    /** Emisiones https que funcionan para [query] en el país [country], de más a menos populares (hasta 6). */
    private fun findStreams(query: String, country: String): List<String> {
        // Si no sale con tildes (p. ej. «Clásica»), se prueba también sin ellas.
        val plain = java.text.Normalizer.normalize(query, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")
        val found = LinkedHashSet<String>()
        for (candidate in listOf(query, plain).distinct()) {
            found += findStreamsFor(candidate, query, country)
            if (found.size >= 6) break
        }
        return found.take(6)
    }

    private fun findStreamsFor(query: String, wanted: String, country: String): List<String> {
        val q = URLEncoder.encode(query, "UTF-8")
        val path = "/json/stations/search?countrycode=${URLEncoder.encode(country, "UTF-8")}&name=$q&hidebroken=true&order=clickcount&reverse=true&limit=30"
        for (server in SERVERS) {
            try {
                val conn = URL(server + path).openConnection() as HttpURLConnection
                conn.connectTimeout = 8_000
                conn.readTimeout = 8_000
                conn.setRequestProperty("User-Agent", "WakeAgenda/1.0")
                if (conn.responseCode != 200) continue
                val arr = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                val exact = ArrayList<String>()
                val partial = ArrayList<String>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val url = o.optString("url_resolved").ifBlank { o.optString("url") }
                    val name = o.optString("name")
                    val nameMatches = name.contains(query, ignoreCase = true) || name.contains(wanted, ignoreCase = true)
                    if (o.optInt("lastcheckok", 0) != 1 || !url.startsWith("https://") || !nameMatches) continue
                    if (sameStationName(name, wanted)) exact += url else partial += url
                }
                // Si hay emisoras con el nombre exacto, solo esas: «LOS40» no debe sonar como «LOS40 Classic».
                return exact.ifEmpty { partial }
            } catch (_: Exception) {
                // se prueba el siguiente servidor
            }
        }
        return emptyList()
    }

    private companion object {
        /** Dirección de una emisora ofrecida en el coche, que no se carga nunca (ver [cueItem]). */
        const val CUE_SCHEME = "wakeagenda-cue"

        val SERVERS = listOf(
            "https://de1.api.radio-browser.info",
            "https://nl1.api.radio-browser.info",
            "https://at1.api.radio-browser.info",
        )
    }
}
