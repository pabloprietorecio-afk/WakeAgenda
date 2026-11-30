package com.wakeagenda.app.morning

import kotlinx.coroutines.Dispatchers
import com.wakeagenda.app.i18n.tr
import kotlinx.coroutines.withContext
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Un titular con su origen y la dirección de la noticia (null si el RSS no la trae). Las noticias del lote diario con IA
 * traen además un resumen y su tema (para aprender los gustos al abrirlas).
 */
data class NewsItem(
    val text: String,
    val url: String?,
    val summary: String? = null,
    val topic: com.wakeagenda.app.daily.NewsTopic? = null,
) {
    /** Lo que se lee en voz alta: el titular y, si lo hay, el resumen. */
    val spoken: String get() = if (summary.isNullOrBlank()) text else "$text. $summary"
}

data class NewsFeed(val source: String, val url: String)

sealed interface NewsResult {
    data class Headlines(val items: List<NewsItem>) : NewsResult
    data class Unavailable(val message: String) : NewsResult
}

/**
 * Titulares del día. Si hay lote diario con IA (daily/), salen de él: resumidos y ordenados según los gustos del
 * usuario ([com.wakeagenda.app.daily.InterestProfile]). Si no, de las portadas RSS como siempre. En español solo hay
 * fuentes de España; las demás zonas muestran un aviso claro.
 */
@Singleton
class NewsService @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val context: android.content.Context,
    private val daily: com.wakeagenda.app.daily.DailyRepository,
) {

    suspend fun headlines(countryCode: String?, maxItems: Int = 6): NewsResult = withContext(Dispatchers.IO) {
        if (!countryCode.isNullOrBlank() && feedsFor(countryCode) != null) {
            fromDaily(maxItems)?.let { return@withContext it }
        }
        if (countryCode.isNullOrBlank()) {
            return@withContext NewsResult.Unavailable(tr(
                "Elige tu ciudad en «Más» para oír las noticias de tu zona.",
                "Choose your city in “More” to hear the news for your area.",
                "Choisis ta ville dans «\u00A0Plus\u00A0» pour écouter les actualités de ta région.",
                "Wähle unter „Mehr“ deine Stadt, um die Nachrichten aus deiner Region zu hören.",
                "Scegli la tua città in «Altro» per ascoltare le notizie della tua zona.",
                "地域のニュースを聞くには「その他」で都市を選んでください。",
            ))
        }
        val feeds = feedsFor(countryCode)
            ?: return@withContext NewsResult.Unavailable(tr(
                "Por ahora solo tengo noticias de España.",
                "For now I only have news from Spain.",
                "Pour l’instant, je n’ai que des actualités d’Espagne.",
                "Im Moment habe ich nur Nachrichten aus Spanien.",
                "Per ora ho solo notizie dalla Spagna.",
                "今のところ、スペインのニュースしかありません。",
            ))
        val collected = mutableListOf<NewsItem>()
        for (feed in feeds) {
            val items = runCatching { parseItems(download(feed.url), PER_FEED) }.getOrDefault(emptyList())
            items.forEach { collected += NewsItem("${feed.source}: ${it.text}", it.url) }
            if (collected.size >= maxItems) break
        }
        if (collected.isEmpty()) NewsResult.Unavailable(tr(
            "No he podido cargar las noticias. Revisa tu conexión.",
            "I couldn't load the news. Check your connection.",
            "Je n’ai pas pu charger les actualités. Vérifie ta connexion.",
            "Ich konnte die Nachrichten nicht laden. Prüfe deine Verbindung.",
            "Impossibile caricare le notizie. Controlla la connessione.",
            "ニュースを読み込めませんでした。接続を確認してください。",
        ))
        else NewsResult.Headlines(collected.take(maxItems))
    }

    /** Noticias del lote diario, personalizadas; null si no hay lote reciente (se usan las portadas RSS). */
    private suspend fun fromDaily(maxItems: Int): NewsResult? {
        if (!daily.isAvailable) return null
        val batch = daily.current() ?: run { daily.refresh(); daily.current() } ?: return null
        val ranked = com.wakeagenda.app.daily.InterestProfile.rank(context, batch.news, maxItems)
        if (ranked.isEmpty()) return null
        return NewsResult.Headlines(ranked.map { NewsItem("${it.source}: ${it.title}", it.url, it.summary.ifBlank { null }, it.topic) })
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
        private const val PER_FEED = 6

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

        /** Titulares en inglés para la interfaz en inglés: portada general, sin depender del país. */
        private val english = listOf(
            NewsFeed("BBC News", "https://feeds.bbci.co.uk/news/rss.xml"),
            NewsFeed("NPR", "https://feeds.npr.org/1001/rss.xml"),
            NewsFeed("The Guardian", "https://www.theguardian.com/world/rss"),
        )

        /** Titulares en francés: portada de franceinfo (dirección tomada de listados públicos de feeds). */
        private val french = listOf(
            NewsFeed("franceinfo", "https://www.franceinfo.fr/titres.rss"),
        )

        /** Titulares en alemán: portada de la Tagesschau (ARD). */
        private val german = listOf(
            NewsFeed("Tagesschau", "https://www.tagesschau.de/index~rss2.xml"),
        )

        /** Titulares en italiano: «Primo piano» de ANSA (comprobada al escribir esto). */
        private val italian = listOf(
            NewsFeed("ANSA", "https://www.ansa.it/sito/ansait_rss.xml"),
        )

        /** Titulares en japonés: noticias principales de NHK y portada de Yahoo! Japan (feeds públicos). */
        private val japanese = listOf(
            NewsFeed("NHK", "https://www.nhk.or.jp/rss/news/cat0.xml"),
            NewsFeed("Yahoo!ニュース", "https://news.yahoo.co.jp/rss/topics/top-picks.xml"),
        )

        /**
         * Idioma en que están los titulares: el de la interfaz salvo en inglés, que se lee con voz británica.
         * Con la interfaz en francés, alemán o italiano los titulares son de una fuente en ese idioma, así que la
         * voz que los lee debe usar ese mismo idioma.
         */
        fun headlinesLocale(): java.util.Locale =
            if (com.wakeagenda.app.i18n.LanguageManager.currentOrDefault() == com.wakeagenda.app.i18n.AppLanguage.EN) {
                java.util.Locale.UK
            } else {
                com.wakeagenda.app.i18n.appLocale()
            }

        /** Fuentes según el idioma. Solo en español dependen del país (únicamente hay lista de España). */
        fun feedsFor(countryCode: String): List<NewsFeed>? = when (com.wakeagenda.app.i18n.LanguageManager.currentOrDefault()) {
            com.wakeagenda.app.i18n.AppLanguage.EN -> english
            com.wakeagenda.app.i18n.AppLanguage.FR -> french
            com.wakeagenda.app.i18n.AppLanguage.DE -> german
            com.wakeagenda.app.i18n.AppLanguage.IT -> italian
            com.wakeagenda.app.i18n.AppLanguage.JA -> japanese
            com.wakeagenda.app.i18n.AppLanguage.ES -> if (countryCode.equals("ES", ignoreCase = true)) spain else null
        }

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
