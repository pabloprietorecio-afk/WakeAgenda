package com.wakeagenda.app.morning

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import javax.xml.parsers.DocumentBuilderFactory

/** Un titular con su origen y la dirección de la noticia (null si el RSS no la trae). */
data class NewsItem(val text: String, val url: String?)

data class NewsFeed(val source: String, val url: String)

sealed interface NewsResult {
    data class Headlines(val items: List<NewsItem>) : NewsResult
    data class Unavailable(val message: String) : NewsResult
}

/** Titulares de portada vía RSS. Solo hay fuentes de España; las demás zonas muestran un aviso claro. */
@Singleton
class NewsService @Inject constructor() {

    suspend fun headlines(countryCode: String?, maxItems: Int = 6): NewsResult = withContext(Dispatchers.IO) {
        if (countryCode.isNullOrBlank()) {
            return@withContext NewsResult.Unavailable("Elige tu ciudad en «Más» para oír las noticias de tu zona.")
        }
        val feeds = feedsFor(countryCode)
            ?: return@withContext NewsResult.Unavailable("Por ahora solo tengo noticias de España.")
        val collected = mutableListOf<NewsItem>()
        for (feed in feeds) {
            val items = runCatching { parseItems(download(feed.url), PER_FEED) }.getOrDefault(emptyList())
            items.forEach { collected += NewsItem("${feed.source}: ${it.text}", it.url) }
            if (collected.size >= maxItems) break
        }
        if (collected.isEmpty()) NewsResult.Unavailable("No he podido cargar las noticias. Revisa tu conexión.")
        else NewsResult.Headlines(collected.take(maxItems))
    }

    private fun download(url: String): ByteArray {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 6_000
            setRequestProperty("User-Agent", "WakeAgenda/1.0")
        }
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            return c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        private const val PER_FEED = 2

        /**
         * Solo el RSS de El Mundo está comprobado. Los demás se intentan por orden y, si alguno no
         * responde o cambió de dirección, se salta sin romper nada.
         */
        private val spain = listOf(
            NewsFeed("El Mundo", "https://e00-elmundo.uecdn.es/elmundo/rss/portada.xml"),
            NewsFeed("El País", "https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/portada"),
            NewsFeed("20minutos", "https://www.20minutos.es/rss/"),
            NewsFeed("RTVE", "https://www.rtve.es/api/noticias.rss"),
        )

        fun feedsFor(countryCode: String): List<NewsFeed>? =
            if (countryCode.equals("ES", ignoreCase = true)) spain else null

        /** Extrae los títulos de los `<item>` de un RSS (ignora el título del canal). */
        fun parseHeadlines(xml: ByteArray, max: Int): List<String> = parseItems(xml, max).map { it.text }

        /** Título y enlace de cada `<item>`; el enlace solo se acepta si es http(s). */
        fun parseItems(xml: ByteArray, max: Int): List<NewsItem> {
            val factory = DocumentBuilderFactory.newInstance().apply {
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                isNamespaceAware = false
            }
            val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml))
            val items = doc.getElementsByTagName("item")
            val result = mutableListOf<NewsItem>()
            for (i in 0 until items.length) {
                val item = items.item(i) as? Element ?: continue
                val title = item.getElementsByTagName("title").item(0)?.textContent?.trim().orEmpty()
                val link = item.getElementsByTagName("link").item(0)?.textContent?.trim()
                    ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                if (title.isNotEmpty()) result += NewsItem(title, link)
                if (result.size >= max) break
            }
            return result
        }
    }
}
