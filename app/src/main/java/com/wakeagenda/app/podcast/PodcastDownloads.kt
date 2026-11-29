package com.wakeagenda.app.podcast

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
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
import org.json.JSONArray
import org.json.JSONObject

/** Ajustes de los pódcasts que se guardan en el móvil: país de los destacados y descargar solo con Wi-Fi. */
@Singleton
class PodcastSettings @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("wakeagenda_podcasts", Context.MODE_PRIVATE)

    /** País elegido para los destacados (código de dos letras), o null si no se ha elegido (= el de la app). */
    var country: String?
        get() = prefs.getString("country", null)?.takeIf { PodcastCountries.isKnown(it) }
        set(value) = prefs.edit().putString("country", value).apply()

    private val _wifiOnly = MutableStateFlow(prefs.getBoolean("wifi_only", true))
    val wifiOnly: StateFlow<Boolean> = _wifiOnly

    fun setWifiOnly(value: Boolean) {
        _wifiOnly.value = value
        prefs.edit().putBoolean("wifi_only", value).apply()
    }
}

enum class DownloadStatus { Queued, WaitingWifi, Running, Done, Failed }

/** Un episodio descargado (o descargándose): lo que hace falta para ponerlo sin conexión desde la lista. */
data class EpisodeDownload(
    val podcast: Podcast,
    val episode: PodcastEpisode,
    val downloadId: Long,
    val fileName: String,
    val addedAt: Long,
    val status: DownloadStatus = DownloadStatus.Queued,
    val bytesDone: Long = 0L,
    val bytesTotal: Long = 0L,
    /** Motivo del fallo (DownloadManager.ERROR_…), para explicarlo. */
    val error: Int = 0,
) {
    val progress: Float? get() = if (bytesTotal > 0) (bytesDone.toFloat() / bytesTotal).coerceIn(0f, 1f) else null
    val inProgress: Boolean get() = status == DownloadStatus.Queued || status == DownloadStatus.WaitingWifi || status == DownloadStatus.Running
}

/**
 * Descarga de episodios al móvil, a elección del usuario, para escucharlos sin conexión. Usa el gestor de descargas
 * de Android (sigue aunque se cierre la app, reintenta solo y enseña el progreso en el panel de avisos) y guarda los
 * archivos en la carpeta privada de la app (Android/data/…/files/Podcasts): no hace falta ningún permiso y se borran
 * al desinstalar. Por defecto solo descarga con Wi-Fi.
 */
@Singleton
class PodcastDownloads @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: PodcastSettings,
) {
    private val dm = context.getSystemService(DownloadManager::class.java)
    private val prefs = context.getSharedPreferences("wakeagenda_podcast_downloads", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var poller: Job? = null

    /** Descargas por dirección del audio del episodio, de la más reciente a la más antigua. */
    private val _items = MutableStateFlow<Map<String, EpisodeDownload>>(linkedMapOf())
    val items: StateFlow<Map<String, EpisodeDownload>> = _items

    init {
        _items.value = read()
        scope.launch {
            sync()
            if (_items.value.values.any { it.inProgress }) startPolling()
        }
    }

    private fun dir(): File? = context.getExternalFilesDir(Environment.DIRECTORY_PODCASTS)

    /** Archivo ya descargado de [audioUrl], o null si no está (o aún no ha terminado). */
    fun localFile(audioUrl: String): File? {
        val item = _items.value[audioUrl] ?: return null
        if (item.status != DownloadStatus.Done) return null
        return dir()?.let { File(it, item.fileName) }?.takeIf { it.isFile && it.length() > 0 }
    }

    fun download(podcast: Podcast, episode: PodcastEpisode) {
        val existing = _items.value[episode.audioUrl]
        if (existing != null && existing.status != DownloadStatus.Failed) return
        existing?.let { runCatching { dm.remove(it.downloadId) } }
        val fileName = PodcastFiles.fileName(episode.audioUrl)
        val id = enqueue(podcast, episode, fileName) ?: return
        val item = EpisodeDownload(podcast, episode, id, fileName, System.currentTimeMillis())
        update { linkedMapOf(episode.audioUrl to item).apply { putAll(it - episode.audioUrl) } }
        startPolling()
    }

    private fun enqueue(podcast: Podcast, episode: PodcastEpisode, fileName: String): Long? = runCatching {
        dir()?.let { File(it, fileName).delete() }
        val req = DownloadManager.Request(Uri.parse(PodcastUrls.secure(episode.audioUrl)))
            .setTitle(episode.title)
            .setDescription(podcast.title)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_PODCASTS, fileName)
            .setAllowedOverMetered(!settings.wifiOnly.value)
            .setAllowedOverRoaming(false)
            .addRequestHeader("User-Agent", "WakeAgenda/1.0 (Android; podcasts)")
        dm.enqueue(req)
    }.getOrNull()

    /** Cancela una descarga a medias o borra el archivo ya descargado. */
    fun delete(audioUrl: String) {
        val item = _items.value[audioUrl] ?: return
        runCatching { dm.remove(item.downloadId) }
        dir()?.let { File(it, item.fileName).delete() }
        update { it - audioUrl }
    }

    /** Al cambiar «solo con Wi-Fi», las que esperaban (aún sin empezar) se vuelven a pedir con el ajuste nuevo. */
    fun setWifiOnly(value: Boolean) {
        settings.setWifiOnly(value)
        val waiting = _items.value.values.filter { it.status == DownloadStatus.Queued || it.status == DownloadStatus.WaitingWifi }
        if (waiting.isEmpty()) return
        val replaced = waiting.mapNotNull { item ->
            runCatching { dm.remove(item.downloadId) }
            enqueue(item.podcast, item.episode, item.fileName)?.let { item.episode.audioUrl to item.copy(downloadId = it, status = DownloadStatus.Queued) }
        }.toMap()
        update { current -> LinkedHashMap(current).apply { replaced.forEach { (k, v) -> if (containsKey(k)) put(k, v) } } }
        startPolling()
    }

    /** Espacio que ocupan los episodios descargados. */
    fun totalBytes(): Long = _items.value.values.filter { it.status == DownloadStatus.Done }.sumOf { item ->
        dir()?.let { File(it, item.fileName).length() } ?: 0L
    }

    private fun startPolling() {
        if (poller?.isActive == true) return
        poller = scope.launch {
            while (isActive) {
                sync()
                if (_items.value.values.none { it.inProgress }) break
                delay(1_000)
            }
        }
    }

    /** Lee del gestor de descargas cómo va cada una. */
    private fun sync() {
        val current = _items.value
        if (current.isEmpty()) return
        val pending = current.values.filter { it.inProgress }
        val byId = HashMap<Long, Triple<Int, Int, Pair<Long, Long>>>()
        if (pending.isNotEmpty()) {
            val ok = runCatching {
                dm.query(DownloadManager.Query().setFilterById(*pending.map { it.downloadId }.toLongArray()))?.use { c ->
                    val iId = c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
                    val iStatus = c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                    val iReason = c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)
                    val iDone = c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val iTotal = c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    while (c.moveToNext()) {
                        byId[c.getLong(iId)] = Triple(c.getInt(iStatus), c.getInt(iReason), c.getLong(iDone) to c.getLong(iTotal))
                    }
                } ?: error("query")
            }.isSuccess
            // Si no se ha podido preguntar al sistema, no se toca nada (no hay que dar por canceladas las que siguen).
            if (!ok) return
        }
        val next = LinkedHashMap<String, EpisodeDownload>()
        for ((url, item) in current) {
            if (!item.inProgress) {
                // Terminada, pero el archivo ya no está (se borraron los datos de la app): fuera de la lista.
                if (item.status == DownloadStatus.Done && dir()?.let { File(it, item.fileName).isFile } == false) continue
                next[url] = item
                continue
            }
            val row = byId[item.downloadId]
            if (row == null) {
                // El sistema ya no la tiene (cancelada desde el panel de avisos): fuera.
                continue
            }
            val (status, reason, bytes) = row
            next[url] = when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> item.copy(status = DownloadStatus.Done, bytesDone = bytes.second.coerceAtLeast(bytes.first), bytesTotal = bytes.second.coerceAtLeast(bytes.first))
                DownloadManager.STATUS_FAILED -> item.copy(status = DownloadStatus.Failed, error = reason)
                DownloadManager.STATUS_RUNNING -> item.copy(status = DownloadStatus.Running, bytesDone = bytes.first, bytesTotal = bytes.second)
                DownloadManager.STATUS_PAUSED -> item.copy(
                    status = if (reason == DownloadManager.PAUSED_QUEUED_FOR_WIFI || reason == DownloadManager.PAUSED_WAITING_FOR_NETWORK) DownloadStatus.WaitingWifi else DownloadStatus.Running,
                    bytesDone = bytes.first,
                    bytesTotal = bytes.second,
                )
                else -> item.copy(status = DownloadStatus.Queued)
            }
        }
        if (next != current) update { _ -> next }
    }

    @Synchronized
    private fun update(change: (Map<String, EpisodeDownload>) -> Map<String, EpisodeDownload>) {
        val next = change(_items.value)
        _items.value = next
        write(next)
    }

    private fun read(): Map<String, EpisodeDownload> = runCatching {
        val arr = JSONArray(prefs.getString(KEY, "[]"))
        val out = LinkedHashMap<String, EpisodeDownload>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val p = o.optJSONObject("podcast") ?: continue
            val e = o.optJSONObject("episode") ?: continue
            val audio = e.optString("audio").takeIf { it.isNotBlank() } ?: continue
            out[audio] = EpisodeDownload(
                podcast = Podcast(
                    id = p.optLong("id"),
                    title = p.optString("title"),
                    author = p.optString("author"),
                    artworkUrl = p.optString("art").takeIf { it.isNotBlank() },
                    feedUrl = p.optString("feed"),
                    genre = p.optString("genre").takeIf { it.isNotBlank() },
                ),
                episode = PodcastEpisode(
                    guid = e.optString("guid"),
                    title = e.optString("title"),
                    audioUrl = audio,
                    publishedMillis = e.optLong("published", 0L).takeIf { it > 0 },
                    durationSeconds = e.optInt("duration", 0).takeIf { it > 0 },
                    description = e.optString("description"),
                    imageUrl = e.optString("image").takeIf { it.isNotBlank() },
                ),
                downloadId = o.optLong("id"),
                fileName = o.optString("file"),
                addedAt = o.optLong("added"),
                status = runCatching { DownloadStatus.valueOf(o.optString("status")) }.getOrDefault(DownloadStatus.Queued),
                bytesDone = o.optLong("done"),
                bytesTotal = o.optLong("total"),
                error = o.optInt("error"),
            )
        }
        out
    }.getOrDefault(linkedMapOf())

    private fun write(items: Map<String, EpisodeDownload>) {
        val arr = JSONArray()
        items.values.forEach { d ->
            arr.put(
                JSONObject()
                    .put("id", d.downloadId)
                    .put("file", d.fileName)
                    .put("added", d.addedAt)
                    .put("status", d.status.name)
                    .put("done", d.bytesDone)
                    .put("total", d.bytesTotal)
                    .put("error", d.error)
                    .put(
                        "podcast",
                        JSONObject()
                            .put("id", d.podcast.id)
                            .put("title", d.podcast.title)
                            .put("author", d.podcast.author)
                            .put("art", d.podcast.artworkUrl.orEmpty())
                            .put("feed", d.podcast.feedUrl)
                            .put("genre", d.podcast.genre.orEmpty()),
                    )
                    .put(
                        "episode",
                        JSONObject()
                            .put("guid", d.episode.guid)
                            .put("title", d.episode.title)
                            .put("audio", d.episode.audioUrl)
                            .put("published", d.episode.publishedMillis ?: 0L)
                            .put("duration", d.episode.durationSeconds ?: 0)
                            // La descripción solo se enseña en dos líneas: no hace falta guardarla entera.
                            .put("description", d.episode.description.take(400))
                            .put("image", d.episode.imageUrl.orEmpty()),
                    ),
            )
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    private companion object {
        const val KEY = "items"
    }
}

/** Nombres de archivo de las descargas (lógica pura). */
object PodcastFiles {
    private val AUDIO_EXT = setOf("mp3", "m4a", "aac", "mp4", "ogg", "opus", "wav")

    /** «ep_1a2b3c4d.mp3»: único por episodio y con la extensión del audio (mp3 si no se sabe). */
    fun fileName(audioUrl: String): String {
        val path = audioUrl.substringBefore('?').substringBefore('#').substringAfterLast('/')
        val ext = path.substringAfterLast('.', "").lowercase().takeIf { it in AUDIO_EXT } ?: "mp3"
        val hash = Integer.toHexString(audioUrl.hashCode())
        return "ep_$hash.$ext"
    }

    /** «48 MB», «1,2 GB». */
    fun sizeText(bytes: Long, decimalComma: Boolean): String {
        val mb = bytes / 1_048_576.0
        val text = when {
            mb >= 1024 -> String.format(java.util.Locale.ROOT, "%.1f GB", mb / 1024)
            mb >= 10 -> String.format(java.util.Locale.ROOT, "%.0f MB", mb)
            else -> String.format(java.util.Locale.ROOT, "%.1f MB", mb)
        }
        return if (decimalComma) text.replace('.', ',') else text
    }
}
