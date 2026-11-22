package com.wakeagenda.app.podcast

import com.wakeagenda.app.i18n.AppLanguage
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Un pódcast del directorio: [feedUrl] es su RSS público, de donde salen los episodios. */
data class Podcast(
    val id: Long,
    val title: String,
    val author: String,
    val artworkUrl: String?,
    val feedUrl: String,
    val genre: String? = null,
)

/** Un episodio: [audioUrl] es el archivo de audio del RSS (mp3/m4a). */
data class PodcastEpisode(
    val guid: String,
    val title: String,
    val audioUrl: String,
    val publishedMillis: Long?,
    val durationSeconds: Int?,
    val description: String,
    val imageUrl: String?,
)

sealed interface PodcastLoad<out T> {
    data object Loading : PodcastLoad<Nothing>
    data class Ready<T>(val value: T) : PodcastLoad<T>
    data class Failed(val message: String) : PodcastLoad<Nothing>
}

/**
 * Directorio de pódcasts: el buscador y los destacados salen del catálogo público de Apple Podcasts (sin clave ni
 * registro), que es el más completo y da el RSS de cada programa. Los episodios se leen del propio RSS del pódcast,
 * así que se reproducen desde su servidor original, como en cualquier app de pódcasts.
 *
 * - Buscar: iTunes Search API (`itunes.apple.com/search?media=podcast`).
 * - Destacados: la lista de los más escuchados de Apple Podcasts en la tienda del idioma de la app
 *   (`rss.marketingtools.apple.com/api/v2/<país>/podcasts/top/…`) + `itunes.apple.com/lookup` para su RSS.
 */
@Singleton
class PodcastService @Inject constructor() {

    private val featuredCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<Podcast>>>()
    private val feedCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<PodcastEpisode>>>()

    /** Pódcasts que coinciden con [term] en la tienda [storefront]. */
    suspend fun search(term: String, storefront: String): List<Podcast> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(term.trim(), "UTF-8")
        val json = JSONObject(get("https://itunes.apple.com/search?media=podcast&entity=podcast&limit=40&country=$storefront&term=$q"))
        parseDirectory(json.optJSONArray("results"))
    }

    /** Los más escuchados en la tienda [storefront] (hasta 30). Se guardan 6 h: la lista cambia poco a lo largo del día. */
    suspend fun featured(storefront: String): List<Podcast> = withContext(Dispatchers.IO) {
        featuredCache[storefront]?.let { (at, list) -> if (System.currentTimeMillis() - at < 6 * 3_600_000L && list.isNotEmpty()) return@withContext list }
        var ids: List<String> = emptyList()
        for (host in CHART_HOSTS) {
            ids = runCatching {
                val feed = JSONObject(get("https://$host/api/v2/$storefront/podcasts/top/30/podcasts.json")).getJSONObject("feed")
                val results = feed.optJSONArray("results") ?: JSONArray()
                (0 until results.length()).mapNotNull { results.optJSONObject(it)?.optString("id")?.takeIf { id -> id.isNotBlank() } }
            }.getOrDefault(emptyList())
            if (ids.isNotEmpty()) break
        }
        if (ids.isEmpty()) error("charts")
        // El ranking no trae el RSS: se pide con «lookup» (admite varios identificadores a la vez).
        val looked = JSONObject(get("https://itunes.apple.com/lookup?entity=podcast&country=$storefront&id=" + ids.joinToString(",")))
        val byId = parseDirectory(looked.optJSONArray("results")).associateBy { it.id }
        val list = ids.mapNotNull { it.toLongOrNull()?.let(byId::get) }
        featuredCache[storefront] = System.currentTimeMillis() to list
        list
    }

    /** Episodios del RSS [feedUrl], del más nuevo al más antiguo (hasta 150). Se guardan 30 min. */
    suspend fun episodes(feedUrl: String): List<PodcastEpisode> = withContext(Dispatchers.IO) {
        feedCache[feedUrl]?.let { (at, list) -> if (System.currentTimeMillis() - at < 30 * 60_000L) return@withContext list }
        val xml = get(feedUrl, accept = "application/rss+xml, application/xml, text/xml, */*")
        val list = PodcastFeedParser.parse(xml).take(150)
        feedCache[feedUrl] = System.currentTimeMillis() to list
        list
    }

    private fun parseDirectory(results: JSONArray?): List<Podcast> {
        if (results == null) return emptyList()
        val out = ArrayList<Podcast>()
        for (i in 0 until results.length()) {
            val o = results.optJSONObject(i) ?: continue
            val feed = o.optString("feedUrl").takeIf { it.startsWith("http") } ?: continue
            val title = o.optString("collectionName").ifBlank { o.optString("trackName") }.takeIf { it.isNotBlank() } ?: continue
            out += Podcast(
                id = o.optLong("collectionId", o.optLong("trackId", feed.hashCode().toLong())),
                title = title,
                author = o.optString("artistName"),
                artworkUrl = (o.optString("artworkUrl600").ifBlank { o.optString("artworkUrl100") }).takeIf { it.startsWith("http") },
                feedUrl = feed,
                genre = o.optString("primaryGenreName").takeIf { it.isNotBlank() && it != "Podcasts" },
            )
        }
        return out.distinctBy { it.feedUrl }
    }

    /**
     * GET con redirecciones (también de http a https, que HttpURLConnection no sigue sola). Las direcciones http se
     * piden primero por https: Android no deja usar http sin cifrar.
     */
    private fun get(url: String, accept: String = "application/json"): String {
        var current = PodcastUrls.secure(url)
        repeat(6) {
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "WakeAgenda/1.0 (Android; podcasts)")
            conn.setRequestProperty("Accept", accept)
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val next = conn.getHeaderField("Location") ?: error("redirect")
                    current = PodcastUrls.secure(URL(URL(current), next).toString())
                    return@repeat
                }
                if (code != 200) error("HTTP $code")
                return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
        error("too many redirects")
    }

    companion object {
        private val CHART_HOSTS = listOf("rss.marketingtools.apple.com", "rss.applemarketingtools.com")

        private val SPANISH = setOf("es", "mx", "ar", "co", "cl", "pe", "ve", "ec", "gt", "cu", "bo", "do", "hn", "py", "sv", "ni", "cr", "pa", "uy")
        private val ENGLISH = setOf("us", "gb", "ie", "ca", "au", "nz", "za", "in", "sg")
        private val FRENCH = setOf("fr", "be", "ch", "lu", "ca")
        private val GERMAN = setOf("de", "at", "ch", "lu")
        private val ITALIAN = setOf("it", "ch")

        /**
         * Tienda de Apple Podcasts para los destacados: la del país de casa si allí se habla el idioma de la app
         * (México con la app en español, Austria en alemán…); si no, la principal de ese idioma.
         */
        fun storefront(language: AppLanguage, homeCountry: String?): String {
            val home = homeCountry?.lowercase()
            val (set, default) = when (language) {
                AppLanguage.ES -> SPANISH to "es"
                AppLanguage.EN -> ENGLISH to "gb"
                AppLanguage.FR -> FRENCH to "fr"
                AppLanguage.DE -> GERMAN to "de"
                AppLanguage.IT -> ITALIAN to "it"
                AppLanguage.JA -> setOf("jp") to "jp"
            }
            return if (home != null && home in set) home else default
        }
    }
}

/** Direcciones de pódcasts (lógica pura). */
object PodcastUrls {
    /** http → https: Android no reproduce ni descarga sin cifrar, y casi todos los servidores de pódcasts tienen https. */
    fun secure(url: String): String = if (url.startsWith("http://", ignoreCase = true)) "https://" + url.substring(7) else url
}
